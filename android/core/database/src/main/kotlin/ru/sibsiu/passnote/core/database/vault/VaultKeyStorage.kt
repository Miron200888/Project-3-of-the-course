package ru.sibsiu.passnote.core.database.vault

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Режим хранилища: только на этом устройстве либо с аккаунтом (сид-фразой). */
enum class VaultMode {
    LOCAL,
    ACCOUNT,
}

/**
 * Всё, что лежит на диске рядом с базой и нужно ещё до её открытия.
 *
 * Здесь нет ни одного секрета в открытом виде: обёртки DEK — это шифротекст,
 * остальное — служебные счётчики.
 *
 * @property mode `null`, пока хранилище не создано
 * @property seedWrap обёртка DEK под сид-фразу; есть только в режиме [VaultMode.ACCOUNT]
 * @property biometricWrap обёртка DEK под биометрию; есть, только если биометрия включена
 */
class VaultKeys(
    val mode: VaultMode? = null,
    val passwordWrap: ByteArray? = null,
    val seedWrap: ByteArray? = null,
    val biometricWrap: ByteArray? = null,
    val failedAttempts: Int = 0,
    val lockedUntilMillis: Long = 0,
)

interface VaultKeyStorage {
    suspend fun read(): VaultKeys

    suspend fun write(keys: VaultKeys)

    suspend fun clear()
}

/**
 * Хранит [VaultKeys] в отдельном файле DataStore вне базы:
 * база открывается ключом из DEK, поэтому обёртки DEK не могут лежать внутри неё.
 */
@Singleton
class DataStoreVaultKeyStorage
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : VaultKeyStorage {
        private val dataStore: DataStore<Preferences> =
            PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("vault_keys") }

        override suspend fun read(): VaultKeys {
            val preferences = dataStore.data.first()
            return VaultKeys(
                mode = VaultMode.entries.firstOrNull { it.name == preferences[MODE] },
                passwordWrap = preferences[PASSWORD_WRAP]?.decodeBase64(),
                seedWrap = preferences[SEED_WRAP]?.decodeBase64(),
                biometricWrap = preferences[BIOMETRIC_WRAP]?.decodeBase64(),
                failedAttempts = preferences[FAILED_ATTEMPTS] ?: 0,
                lockedUntilMillis = preferences[LOCKED_UNTIL] ?: 0,
            )
        }

        override suspend fun write(keys: VaultKeys) {
            dataStore.edit { preferences ->
                preferences.clear()
                keys.mode?.let { preferences[MODE] = it.name }
                keys.passwordWrap?.let { preferences[PASSWORD_WRAP] = it.encodeBase64() }
                keys.seedWrap?.let { preferences[SEED_WRAP] = it.encodeBase64() }
                keys.biometricWrap?.let { preferences[BIOMETRIC_WRAP] = it.encodeBase64() }
                preferences[FAILED_ATTEMPTS] = keys.failedAttempts
                preferences[LOCKED_UNTIL] = keys.lockedUntilMillis
            }
        }

        override suspend fun clear() {
            dataStore.edit { it.clear() }
        }

        private fun ByteArray.encodeBase64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

        private fun String.decodeBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)

        private companion object {
            val MODE = stringPreferencesKey("mode")
            val PASSWORD_WRAP = stringPreferencesKey("password_wrap")
            val SEED_WRAP = stringPreferencesKey("seed_wrap")
            val BIOMETRIC_WRAP = stringPreferencesKey("biometric_wrap")
            val FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
            val LOCKED_UNTIL = longPreferencesKey("locked_until")
        }
    }
