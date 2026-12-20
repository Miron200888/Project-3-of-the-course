package ru.sibsiu.passnote.core.database.vault

import android.security.keystore.KeyPermanentlyInvalidatedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.sibsiu.passnote.core.crypto.Argon2Params
import ru.sibsiu.passnote.core.crypto.BiometricKeyStore
import ru.sibsiu.passnote.core.crypto.Bip39
import ru.sibsiu.passnote.core.crypto.CryptoEngine
import ru.sibsiu.passnote.core.crypto.CryptoException
import ru.sibsiu.passnote.core.crypto.DecryptionFailedException
import ru.sibsiu.passnote.core.crypto.DekWrapper
import ru.sibsiu.passnote.core.crypto.KeyHierarchy
import ru.sibsiu.passnote.core.crypto.PasswordWrappedDek
import ru.sibsiu.passnote.core.crypto.wipe
import javax.crypto.Cipher
import javax.inject.Inject
import javax.inject.Singleton

sealed interface VaultState {
    data object Loading : VaultState

    data object NotCreated : VaultState

    data class Locked(
        val mode: VaultMode,
        val isBiometricEnabled: Boolean,
        val lockedUntilMillis: Long,
    ) : VaultState

    data class Unlocked(
        val mode: VaultMode,
        val isBiometricEnabled: Boolean,
    ) : VaultState
}

sealed interface UnlockResult {
    data object Success : UnlockResult

    /** Пароль неверный. [lockedUntilMillis] больше нуля, если включилась задержка. */
    data class WrongPassword(
        val lockedUntilMillis: Long,
    ) : UnlockResult

    /** Попытка отклонена без проверки пароля: задержка ещё не истекла. */
    data class Throttled(
        val lockedUntilMillis: Long,
    ) : UnlockResult
}

fun interface VaultClock {
    fun nowMillis(): Long
}

/**
 * Жизненный цикл хранилища: создание, разблокировка, блокировка, восстановление.
 *
 * Это единственный класс, который держит DEK в памяти, и только пока хранилище открыто.
 * При блокировке DEK затирается нулями, база закрывается.
 *
 * Что где лежит:
 * - обёртки DEK (шифротекст) — в [VaultKeyStorage];
 * - записи и сид аккаунта — в зашифрованной [VaultDatabase];
 * - DEK в открытом виде — только в поле [dek] этого класса.
 */
@Singleton
class VaultManager
    @Inject
    constructor(
        private val bip39: Bip39,
        private val engine: CryptoEngine,
        private val keys: KeyHierarchy,
        private val wrapper: DekWrapper,
        private val biometricKeyStore: BiometricKeyStore,
        private val storage: VaultKeyStorage,
        private val database: VaultDatabase,
        private val clock: VaultClock,
        private val argon2Params: Argon2Params,
    ) {
        private val _state = MutableStateFlow<VaultState>(VaultState.Loading)
        val state: StateFlow<VaultState> = _state.asStateFlow()

        private val mutex = Mutex()
        private var dek: ByteArray? = null

        /** Читает с диска, создано ли хранилище. Вызывается один раз при старте приложения. */
        suspend fun initialize() =
            mutex.withLock {
                if (_state.value != VaultState.Loading) return@withLock
                _state.value = lockedStateOf(storage.read())
            }

        /** Новая сид-фраза из 12 слов. Ничего не сохраняет. */
        fun generateMnemonic(): List<String> {
            val entropy = engine.randomBytes(Bip39.ENTROPY_BYTES_12_WORDS)
            try {
                return bip39.entropyToMnemonic(entropy)
            } finally {
                entropy.wipe()
            }
        }

        /** Создаёт хранилище без аккаунта: сид-фразы нет, восстановить забытый пароль нельзя. */
        suspend fun createLocalVault(password: CharArray) =
            mutex.withLock {
                check(_state.value == VaultState.NotCreated) { "Vault already exists" }
                val newDek = keys.newDek()
                val passwordWrap = computeWrap(newDek, password)
                database.delete()
                openDatabase(newDek)
                storage.write(VaultKeys(mode = VaultMode.LOCAL, passwordWrap = passwordWrap.encode()))
                becomeUnlocked(newDek, VaultMode.LOCAL, isBiometricEnabled = false)
            }

        /** Создаёт хранилище с аккаунтом: DEK дополнительно оборачивается ключом из сид-фразы. */
        suspend fun createAccountVault(
            mnemonic: List<String>,
            password: CharArray,
        ) = mutex.withLock {
            check(_state.value == VaultState.NotCreated) { "Vault already exists" }
            val entropy = bip39.mnemonicToEntropy(mnemonic)
            val rootKey = rootKeyOf(mnemonic)
            val seedKek = keys.seedKek(rootKey)
            val authKeyPair = keys.authKeyPair(rootKey)
            val newDek = keys.newDek()
            try {
                val passwordWrap = computeWrap(newDek, password)
                val seedWrap = wrapper.wrapWithSeedKek(newDek, seedKek)
                database.delete()
                openDatabase(newDek)
                database.saveAccount(StoredAccount(entropy.copyOf(), authKeyPair.publicKey))
                storage.write(
                    VaultKeys(mode = VaultMode.ACCOUNT, passwordWrap = passwordWrap.encode(), seedWrap = seedWrap),
                )
                becomeUnlocked(newDek, VaultMode.ACCOUNT, isBiometricEnabled = false)
            } finally {
                entropy.wipe()
                rootKey.wipe()
                seedKek.wipe()
                authKeyPair.secretKey.wipe()
            }
        }

        suspend fun unlockWithPassword(password: CharArray): UnlockResult =
            mutex.withLock {
                val stored = storage.read()
                val mode = checkNotNull(stored.mode) { "Vault is not created" }
                val passwordWrap = PasswordWrappedDek.decode(checkNotNull(stored.passwordWrap))

                if (clock.nowMillis() < stored.lockedUntilMillis) {
                    return@withLock UnlockResult.Throttled(stored.lockedUntilMillis)
                }

                val unwrapped =
                    try {
                        withContext(Dispatchers.Default) { wrapper.unwrapWithPassword(passwordWrap, password) }
                    } catch (_: DecryptionFailedException) {
                        null
                    }

                if (unwrapped == null) {
                    val failedAttempts = stored.failedAttempts + 1
                    val delay = UnlockThrottle.delayMillis(failedAttempts)
                    val lockedUntil = if (delay > 0) clock.nowMillis() + delay else 0
                    val updated = stored.copy(failedAttempts = failedAttempts, lockedUntilMillis = lockedUntil)
                    storage.write(updated)
                    _state.value = lockedStateOf(updated)
                    return@withLock UnlockResult.WrongPassword(lockedUntil)
                }

                openDatabase(unwrapped)
                storage.write(stored.copy(failedAttempts = 0, lockedUntilMillis = 0))
                becomeUnlocked(unwrapped, mode, stored.biometricWrap != null)
                UnlockResult.Success
            }

        /**
         * Сбрасывает забытый мастер-пароль по сид-фразе. Работает без сети.
         *
         * @return `false`, если фраза не подходит к этому хранилищу
         */
        suspend fun resetPasswordWithMnemonic(
            mnemonic: List<String>,
            newPassword: CharArray,
        ): Boolean =
            mutex.withLock {
                val stored = storage.read()
                val seedWrap = stored.seedWrap ?: return@withLock false
                if (!bip39.isValid(mnemonic)) return@withLock false

                val rootKey = rootKeyOf(mnemonic)
                val seedKek = keys.seedKek(rootKey)
                val unwrapped =
                    try {
                        wrapper.unwrapWithSeedKek(seedWrap, seedKek)
                    } catch (_: DecryptionFailedException) {
                        return@withLock false
                    } finally {
                        rootKey.wipe()
                        seedKek.wipe()
                    }

                val passwordWrap = computeWrap(unwrapped, newPassword)
                openDatabase(unwrapped)
                biometricKeyStore.deleteKeyQuietly()
                storage.write(
                    stored.copy(
                        passwordWrap = passwordWrap.encode(),
                        biometricWrap = null,
                        failedAttempts = 0,
                        lockedUntilMillis = 0,
                    ),
                )
                becomeUnlocked(unwrapped, VaultMode.ACCOUNT, isBiometricEnabled = false)
                true
            }

        /** Закрывает хранилище: затирает DEK и закрывает базу. */
        suspend fun lock() =
            mutex.withLock {
                if (_state.value !is VaultState.Unlocked) return@withLock
                dek?.wipe()
                dek = null
                database.close()
                _state.value = lockedStateOf(storage.read())
            }

        /** Шифр для включения биометрии: его нужно подтвердить в `BiometricPrompt`. */
        fun biometricEnrollCipher(): Cipher {
            biometricKeyStore.createKey()
            return biometricKeyStore.encryptCipher()
        }

        /** Сохраняет обёртку DEK под биометрию. Хранилище должно быть открыто. */
        suspend fun enableBiometric(authorizedCipher: Cipher) =
            mutex.withLock {
                val current = _state.value as? VaultState.Unlocked ?: error("Vault is locked")
                val biometricWrap = biometricKeyStore.wrap(authorizedCipher, checkNotNull(dek))
                storage.write(storage.read().copy(biometricWrap = biometricWrap))
                _state.value = current.copy(isBiometricEnabled = true)
            }

        suspend fun disableBiometric() =
            mutex.withLock {
                biometricKeyStore.deleteKeyQuietly()
                storage.write(storage.read().copy(biometricWrap = null))
                _state.value =
                    when (val current = _state.value) {
                        is VaultState.Unlocked -> current.copy(isBiometricEnabled = false)
                        is VaultState.Locked -> current.copy(isBiometricEnabled = false)
                        else -> current
                    }
            }

        /**
         * Шифр для разблокировки по биометрии или `null`, если биометрия недоступна.
         * Если набор отпечатков на устройстве изменился, биометрия выключается.
         */
        suspend fun biometricUnlockCipher(): Cipher? {
            val biometricWrap = storage.read().biometricWrap ?: return null
            return try {
                biometricKeyStore.decryptCipher(biometricWrap)
            } catch (_: KeyPermanentlyInvalidatedException) {
                disableBiometric()
                null
            } catch (_: CryptoException) {
                disableBiometric()
                null
            }
        }

        /** Открывает хранилище шифром, подтверждённым в `BiometricPrompt`. Argon2 здесь не нужен. */
        suspend fun unlockWithBiometric(authorizedCipher: Cipher): Boolean =
            mutex.withLock {
                val stored = storage.read()
                val mode = stored.mode ?: return@withLock false
                val biometricWrap = stored.biometricWrap ?: return@withLock false
                val unwrapped =
                    try {
                        biometricKeyStore.unwrap(authorizedCipher, biometricWrap)
                    } catch (_: DecryptionFailedException) {
                        return@withLock false
                    }
                openDatabase(unwrapped)
                becomeUnlocked(unwrapped, mode, isBiometricEnabled = true)
                true
            }

        private suspend fun computeWrap(
            dekToWrap: ByteArray,
            password: CharArray,
        ): PasswordWrappedDek =
            withContext(Dispatchers.Default) { wrapper.wrapWithPassword(dekToWrap, password, argon2Params) }

        private fun rootKeyOf(mnemonic: List<String>): ByteArray {
            val seed = bip39.toSeed(mnemonic)
            try {
                return keys.rootKey(seed)
            } finally {
                seed.wipe()
            }
        }

        private fun openDatabase(openedDek: ByteArray) {
            val databaseKey = keys.databaseKey(openedDek)
            try {
                database.open(databaseKey)
            } finally {
                databaseKey.wipe()
            }
        }

        private fun becomeUnlocked(
            openedDek: ByteArray,
            mode: VaultMode,
            isBiometricEnabled: Boolean,
        ) {
            dek?.wipe()
            dek = openedDek
            _state.value = VaultState.Unlocked(mode, isBiometricEnabled)
        }

        private fun lockedStateOf(stored: VaultKeys): VaultState {
            val mode = stored.mode ?: return VaultState.NotCreated
            return VaultState.Locked(mode, stored.biometricWrap != null, stored.lockedUntilMillis)
        }

        private fun VaultKeys.copy(
            passwordWrap: ByteArray? = this.passwordWrap,
            biometricWrap: ByteArray? = this.biometricWrap,
            failedAttempts: Int = this.failedAttempts,
            lockedUntilMillis: Long = this.lockedUntilMillis,
        ) = VaultKeys(mode, passwordWrap, seedWrap, biometricWrap, failedAttempts, lockedUntilMillis)

        private fun BiometricKeyStore.deleteKeyQuietly() {
            try {
                deleteKey()
            } catch (_: Exception) {
                return
            }
        }
    }
