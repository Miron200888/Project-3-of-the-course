package ru.sibsiu.passnote.feature.auth

import com.goterl.lazysodium.LazySodiumJava
import com.goterl.lazysodium.SodiumJava
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import ru.sibsiu.passnote.core.crypto.Argon2Params
import ru.sibsiu.passnote.core.crypto.BiometricKeyStore
import ru.sibsiu.passnote.core.crypto.Bip39
import ru.sibsiu.passnote.core.crypto.CryptoEngine
import ru.sibsiu.passnote.core.crypto.DekWrapper
import ru.sibsiu.passnote.core.crypto.KeyHierarchy
import ru.sibsiu.passnote.core.database.vault.StoredAccount
import ru.sibsiu.passnote.core.database.vault.VaultDatabase
import ru.sibsiu.passnote.core.database.vault.VaultKeyStorage
import ru.sibsiu.passnote.core.database.vault.VaultKeys
import ru.sibsiu.passnote.core.database.vault.VaultManager

internal const val GOOD_PASSWORD = "зелёный-чайник-42"

@OptIn(ExperimentalCoroutinesApi::class)
internal class MainDispatcherRule : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

internal class VaultFixture {
    val bip39 = Bip39.english()
    val storage = InMemoryKeyStorage()
    val database = InMemoryVaultDatabase()
    var now = 1_000_000L

    private val engine = CryptoEngine(LazySodiumJava(SodiumJava()))

    val manager =
        VaultManager(
            bip39 = bip39,
            engine = engine,
            keys = KeyHierarchy(engine),
            wrapper = DekWrapper(engine),
            biometricKeyStore = BiometricKeyStore(),
            storage = storage,
            database = database,
            clock = { now },
            argon2Params = Argon2Params(opsLimit = 1, memLimitKiB = 8 * 1024),
        )
}

internal suspend fun <T> StateFlow<T>.awaitState(predicate: (T) -> Boolean): T =
    withTimeout(10_000) {
        first(predicate)
    }

internal class InMemoryKeyStorage : VaultKeyStorage {
    var keys = VaultKeys()

    override suspend fun read(): VaultKeys = keys

    override suspend fun write(keys: VaultKeys) {
        this.keys = keys
    }

    override suspend fun clear() {
        keys = VaultKeys()
    }
}

internal class InMemoryVaultDatabase : VaultDatabase {
    var isOpen = false
    var account: StoredAccount? = null

    override fun open(databaseKey: ByteArray) {
        isOpen = true
    }

    override fun close() {
        isOpen = false
    }

    override fun delete() {
        isOpen = false
        account = null
    }

    override suspend fun saveAccount(account: StoredAccount) {
        this.account = account
    }

    override suspend fun loadAccount(): StoredAccount? = account
}
