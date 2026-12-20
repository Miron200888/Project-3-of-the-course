package ru.sibsiu.passnote.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.UUID

class KeyHierarchyTest {
    private val engine = TestCrypto.engine
    private val bip39 = Bip39.english()
    private val keys = KeyHierarchy(engine)
    private val wrapper = DekWrapper(engine)
    private val itemCipher = ItemCipher(engine)

    private val mnemonic = "legal winner thank year wave sausage worth useful legal winner thank yellow".split(" ")
    private val otherMnemonic =
        "letter advice cage absurd amount doctor acoustic avoid letter advice cage above".split(
            " ",
        )

    private fun rootKeyOf(words: List<String>): ByteArray = keys.rootKey(bip39.toSeed(words))

    @Test
    fun `same phrase always gives the same account key`() {
        val first = keys.authKeyPair(rootKeyOf(mnemonic))
        val second = keys.authKeyPair(rootKeyOf(mnemonic))

        assertArrayEquals(first.publicKey, second.publicKey)
        assertEquals(CryptoEngine.ED25519_PUBLIC_KEY_BYTES, first.publicKey.size)
    }

    @Test
    fun `different phrases give different account keys`() {
        val first = keys.authKeyPair(rootKeyOf(mnemonic))
        val second = keys.authKeyPair(rootKeyOf(otherMnemonic))

        assertFalse(first.publicKey.contentEquals(second.publicKey))
    }

    @Test
    fun `all derived keys are different from each other`() {
        val rootKey = rootKeyOf(mnemonic)
        val dek = keys.newDek()
        val derived = listOf(rootKey, keys.seedKek(rootKey), dek, keys.databaseKey(dek), keys.itemKey(dek))

        assertEquals(derived.size, derived.map { it.toList() }.toSet().size)
    }

    @Test
    fun `dek generated twice is different`() {
        assertFalse(keys.newDek().contentEquals(keys.newDek()))
    }

    @Test
    fun `dek wrapped with the seed phrase is restored by the same phrase`() {
        val dek = keys.newDek()
        val wrapped = wrapper.wrapWithSeedKek(dek, keys.seedKek(rootKeyOf(mnemonic)))

        val restored = wrapper.unwrapWithSeedKek(wrapped, keys.seedKek(rootKeyOf(mnemonic)))

        assertArrayEquals(dek, restored)
    }

    @Test
    fun `another seed phrase cannot unwrap the dek`() {
        val wrapped = wrapper.wrapWithSeedKek(keys.newDek(), keys.seedKek(rootKeyOf(mnemonic)))

        assertThrows(DecryptionFailedException::class.java) {
            wrapper.unwrapWithSeedKek(wrapped, keys.seedKek(rootKeyOf(otherMnemonic)))
        }
    }

    @Test
    fun `dek wrapped with the master password is restored after encode and decode`() {
        val dek = keys.newDek()
        val wrapped = wrapper.wrapWithPassword(dek, "Верный-пароль-42".toCharArray(), TestCrypto.fastArgon2)

        val decoded = PasswordWrappedDek.decode(wrapped.encode())
        val restored = wrapper.unwrapWithPassword(decoded, "Верный-пароль-42".toCharArray())

        assertEquals(TestCrypto.fastArgon2, decoded.params)
        assertArrayEquals(dek, restored)
    }

    @Test
    fun `wrong master password is rejected`() {
        val wrapped = wrapper.wrapWithPassword(keys.newDek(), "Верный-пароль-42".toCharArray(), TestCrypto.fastArgon2)

        assertThrows(DecryptionFailedException::class.java) {
            wrapper.unwrapWithPassword(wrapped, "верный-пароль-42".toCharArray())
        }
    }

    @Test
    fun `changing the master password keeps the same dek`() {
        val dek = keys.newDek()
        val oldWrap = wrapper.wrapWithPassword(dek, "old-password".toCharArray(), TestCrypto.fastArgon2)

        val unwrapped = wrapper.unwrapWithPassword(oldWrap, "old-password".toCharArray())
        val newWrap = wrapper.wrapWithPassword(unwrapped, "new-password".toCharArray(), TestCrypto.fastArgon2)

        assertArrayEquals(dek, wrapper.unwrapWithPassword(newWrap, "new-password".toCharArray()))
        assertThrows(DecryptionFailedException::class.java) {
            wrapper.unwrapWithPassword(newWrap, "old-password".toCharArray())
        }
    }

    @Test
    fun `password wrap cannot be used as a seed wrap`() {
        val dek = keys.newDek()
        val kek = keys.seedKek(rootKeyOf(mnemonic))
        val seedWrap = wrapper.wrapWithSeedKek(dek, kek)
        val forged = PasswordWrappedDek(TestCrypto.fastArgon2, ByteArray(CryptoEngine.ARGON2_SALT_BYTES), seedWrap)

        assertThrows(DecryptionFailedException::class.java) {
            wrapper.unwrapWithPassword(forged, "anything".toCharArray())
        }
    }

    @Test
    fun `unknown wrap version is rejected`() {
        val kek = keys.seedKek(rootKeyOf(mnemonic))
        val wrapped = wrapper.wrapWithSeedKek(keys.newDek(), kek).also { it[0] = 2 }

        assertThrows(CryptoException::class.java) { wrapper.unwrapWithSeedKek(wrapped, kek) }
    }

    @Test
    fun `item round trip returns the plaintext`() {
        val itemKey = keys.itemKey(keys.newDek())
        val id = UUID.randomUUID()

        val blob = itemCipher.encrypt(itemKey, id, "{\"title\":\"Почта\"}".toByteArray())

        assertEquals("{\"title\":\"Почта\"}", itemCipher.decrypt(itemKey, id, blob).toString(Charsets.UTF_8))
    }

    @Test
    fun `item blob does not decrypt under another item id`() {
        val itemKey = keys.itemKey(keys.newDek())
        val blob = itemCipher.encrypt(itemKey, UUID.randomUUID(), "secret".toByteArray())

        assertThrows(DecryptionFailedException::class.java) { itemCipher.decrypt(itemKey, UUID.randomUUID(), blob) }
    }

    @Test
    fun `item blob does not decrypt under another dek`() {
        val id = UUID.randomUUID()
        val blob = itemCipher.encrypt(keys.itemKey(keys.newDek()), id, "secret".toByteArray())

        assertThrows(DecryptionFailedException::class.java) {
            itemCipher.decrypt(keys.itemKey(keys.newDek()), id, blob)
        }
    }

    @Test
    fun `wipe fills secrets with zeros`() {
        val secret = keys.newDek()
        val password = "password".toCharArray()

        secret.wipe()
        password.wipe()

        assertArrayEquals(ByteArray(32), secret)
        assertArrayEquals(CharArray(8), password)
    }
}
