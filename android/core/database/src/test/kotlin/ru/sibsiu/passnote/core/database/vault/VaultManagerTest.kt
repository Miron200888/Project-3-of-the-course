package ru.sibsiu.passnote.core.database.vault

import com.goterl.lazysodium.LazySodiumJava
import com.goterl.lazysodium.SodiumJava
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sibsiu.passnote.core.crypto.Argon2Params
import ru.sibsiu.passnote.core.crypto.BiometricKeyStore
import ru.sibsiu.passnote.core.crypto.Bip39
import ru.sibsiu.passnote.core.crypto.CryptoEngine
import ru.sibsiu.passnote.core.crypto.DekWrapper
import ru.sibsiu.passnote.core.crypto.KeyHierarchy

class VaultManagerTest {
    private val engine = CryptoEngine(LazySodiumJava(SodiumJava()))
    private val bip39 = Bip39.english()
    private val storage = FakeVaultKeyStorage()
    private val database = FakeVaultDatabase()
    private var now = 1_000_000L

    private fun newManager() =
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

    private val password get() = "Верный-пароль-42".toCharArray()
    private val wrongPassword get() = "неверный".toCharArray()

    @Test
    fun `fresh install starts as not created`() =
        runTest {
            val manager = newManager()

            manager.initialize()

            assertEquals(VaultState.NotCreated, manager.state.value)
        }

    @Test
    fun `local vault is created unlocked and stores no seed`() =
        runTest {
            val manager = newManager().also { it.initialize() }

            manager.createLocalVault(password)

            assertEquals(VaultState.Unlocked(VaultMode.LOCAL, isBiometricEnabled = false), manager.state.value)
            assertNotNull(storage.keys.passwordWrap)
            assertNull(storage.keys.seedWrap)
            assertNull(database.account)
            assertTrue(database.isOpen)
        }

    @Test
    fun `account vault stores the seed inside the database and a seed wrap outside`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            val mnemonic = manager.generateMnemonic()

            manager.createAccountVault(mnemonic, password)

            assertEquals(VaultState.Unlocked(VaultMode.ACCOUNT, isBiometricEnabled = false), manager.state.value)
            assertNotNull(storage.keys.seedWrap)
            assertEquals(mnemonic, bip39.entropyToMnemonic(checkNotNull(database.account).seedEntropy))
            assertEquals(CryptoEngine.ED25519_PUBLIC_KEY_BYTES, checkNotNull(database.account).publicKey.size)
        }

    @Test
    fun `generated mnemonic is valid and different every time`() {
        val manager = newManager()

        val first = manager.generateMnemonic()
        val second = manager.generateMnemonic()

        assertEquals(Bip39.WORDS_IN_PHRASE, first.size)
        assertTrue(bip39.isValid(first))
        assertFalse(first == second)
    }

    @Test
    fun `lock closes the database and correct password reopens it with the same key`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            manager.createLocalVault(password)
            val keyAtCreation = checkNotNull(database.lastKey)

            manager.lock()
            assertFalse(database.isOpen)
            assertTrue(manager.state.value is VaultState.Locked)

            assertEquals(UnlockResult.Success, manager.unlockWithPassword(password))
            assertTrue(database.isOpen)
            assertArrayEquals(keyAtCreation, database.lastKey)
        }

    @Test
    fun `vault survives an application restart`() =
        runTest {
            newManager().also { it.initialize() }.createLocalVault(password)
            val keyAtCreation = checkNotNull(database.lastKey)
            database.close()

            val restarted = newManager().also { it.initialize() }

            assertTrue(restarted.state.value is VaultState.Locked)
            assertEquals(UnlockResult.Success, restarted.unlockWithPassword(password))
            assertArrayEquals(keyAtCreation, database.lastKey)
        }

    @Test
    fun `wrong password does not open the database`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            manager.createLocalVault(password)
            manager.lock()

            val result = manager.unlockWithPassword(wrongPassword)

            assertEquals(UnlockResult.WrongPassword(lockedUntilMillis = 0), result)
            assertFalse(database.isOpen)
            assertEquals(1, storage.keys.failedAttempts)
        }

    @Test
    fun `repeated wrong passwords start a growing delay`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            manager.createLocalVault(password)
            manager.lock()

            repeat(UnlockThrottle.FREE_ATTEMPTS) { manager.unlockWithPassword(wrongPassword) }
            val fifth = manager.unlockWithPassword(wrongPassword)
            assertEquals(UnlockResult.WrongPassword(lockedUntilMillis = now + 30_000), fifth)

            val duringDelay = manager.unlockWithPassword(password)
            assertEquals(UnlockResult.Throttled(lockedUntilMillis = now + 30_000), duringDelay)
            assertFalse(database.isOpen)

            now += 30_000
            val sixth = manager.unlockWithPassword(wrongPassword)
            assertEquals(UnlockResult.WrongPassword(lockedUntilMillis = now + 60_000), sixth)
        }

    @Test
    fun `successful unlock resets the failed attempts`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            manager.createLocalVault(password)
            manager.lock()
            repeat(3) { manager.unlockWithPassword(wrongPassword) }

            manager.unlockWithPassword(password)

            assertEquals(0, storage.keys.failedAttempts)
        }

    @Test
    fun `forgotten password is reset with the seed phrase and data key stays the same`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            val mnemonic = manager.generateMnemonic()
            manager.createAccountVault(mnemonic, password)
            val keyAtCreation = checkNotNull(database.lastKey)
            manager.lock()

            val recovered = manager.resetPasswordWithMnemonic(mnemonic, "Новый-пароль-43".toCharArray())

            assertTrue(recovered)
            assertArrayEquals(keyAtCreation, database.lastKey)
            manager.lock()
            assertEquals(UnlockResult.WrongPassword(0), manager.unlockWithPassword(password))
            assertEquals(UnlockResult.Success, manager.unlockWithPassword("Новый-пароль-43".toCharArray()))
        }

    @Test
    fun `another seed phrase cannot reset the password`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            manager.createAccountVault(manager.generateMnemonic(), password)
            manager.lock()

            val recovered = manager.resetPasswordWithMnemonic(manager.generateMnemonic(), "x".toCharArray())

            assertFalse(recovered)
            assertFalse(database.isOpen)
            assertEquals(UnlockResult.Success, manager.unlockWithPassword(password))
        }

    @Test
    fun `local vault cannot be recovered with any seed phrase`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            manager.createLocalVault(password)
            manager.lock()

            assertFalse(manager.resetPasswordWithMnemonic(manager.generateMnemonic(), "x".toCharArray()))
        }

    @Test
    fun `nothing on disk contains the password or the database key`() =
        runTest {
            val manager = newManager().also { it.initialize() }
            manager.createAccountVault(manager.generateMnemonic(), password)
            val databaseKey = checkNotNull(database.lastKey)
            val onDisk =
                listOfNotNull(storage.keys.passwordWrap, storage.keys.seedWrap)
                    .joinToString("") { bytes -> bytes.joinToString("") { "%02x".format(it) } }

            assertFalse(onDisk.contains(databaseKey.joinToString("") { "%02x".format(it) }))
            assertFalse(onDisk.contains(String(password).toByteArray().joinToString("") { "%02x".format(it) }))
        }
}

private class FakeVaultKeyStorage : VaultKeyStorage {
    var keys = VaultKeys()

    override suspend fun read(): VaultKeys = keys

    override suspend fun write(keys: VaultKeys) {
        this.keys = keys
    }

    override suspend fun clear() {
        keys = VaultKeys()
    }
}

private class FakeVaultDatabase : VaultDatabase {
    var isOpen = false
    var lastKey: ByteArray? = null
    var account: StoredAccount? = null
    private var fileKey: ByteArray? = null

    override fun open(databaseKey: ByteArray) {
        val existing = fileKey
        check(existing == null || existing.contentEquals(databaseKey)) { "Wrong database key" }
        fileKey = databaseKey.copyOf()
        lastKey = databaseKey.copyOf()
        isOpen = true
    }

    override fun close() {
        isOpen = false
    }

    override fun delete() {
        isOpen = false
        fileKey = null
        account = null
    }

    override suspend fun saveAccount(account: StoredAccount) {
        this.account = StoredAccount(account.seedEntropy.copyOf(), account.publicKey.copyOf())
    }

    override suspend fun loadAccount(): StoredAccount? = account
}
