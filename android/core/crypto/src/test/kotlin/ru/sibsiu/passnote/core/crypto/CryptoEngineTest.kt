package ru.sibsiu.passnote.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sibsiu.passnote.core.crypto.TestCrypto.toHex

class CryptoEngineTest {
    private val engine = TestCrypto.engine
    private val key = ByteArray(32) { it.toByte() }
    private val otherKey = ByteArray(32) { (it + 1).toByte() }
    private val plaintext = "секретная запись".toByteArray()
    private val associatedData = "context".toByteArray()

    @Test
    fun `encryption round trip returns the plaintext`() {
        val blob = engine.aeadEncrypt(plaintext, associatedData, key)

        assertArrayEquals(plaintext, engine.aeadDecrypt(blob, associatedData, key))
    }

    @Test
    fun `ciphertext does not contain the plaintext and has nonce and tag`() {
        val blob = engine.aeadEncrypt(plaintext, associatedData, key)

        assertEquals(plaintext.size + CryptoEngine.AEAD_NONCE_BYTES + CryptoEngine.AEAD_TAG_BYTES, blob.size)
        assertFalse(blob.toHex().contains(plaintext.toHex()))
    }

    @Test
    fun `same plaintext encrypts differently every time`() {
        val first = engine.aeadEncrypt(plaintext, associatedData, key)
        val second = engine.aeadEncrypt(plaintext, associatedData, key)

        assertFalse(first.contentEquals(second))
    }

    @Test
    fun `wrong key is rejected`() {
        val blob = engine.aeadEncrypt(plaintext, associatedData, key)

        assertThrows(DecryptionFailedException::class.java) { engine.aeadDecrypt(blob, associatedData, otherKey) }
    }

    @Test
    fun `any flipped bit in the blob is rejected`() {
        val blob = engine.aeadEncrypt(plaintext, associatedData, key)

        for (position in blob.indices) {
            val tampered = blob.copyOf().also { it[position] = (it[position].toInt() xor 1).toByte() }

            assertThrows("byte $position", DecryptionFailedException::class.java) {
                engine.aeadDecrypt(tampered, associatedData, key)
            }
        }
    }

    @Test
    fun `changed associated data is rejected`() {
        val blob = engine.aeadEncrypt(plaintext, associatedData, key)

        assertThrows(DecryptionFailedException::class.java) { engine.aeadDecrypt(blob, "other".toByteArray(), key) }
    }

    @Test
    fun `truncated blob is rejected`() {
        assertThrows(DecryptionFailedException::class.java) { engine.aeadDecrypt(ByteArray(10), associatedData, key) }
    }

    @Test
    fun `subkeys are deterministic and differ by context`() {
        val first = engine.deriveSubkey(key, "PNtest01")
        val again = engine.deriveSubkey(key, "PNtest01")
        val other = engine.deriveSubkey(key, "PNtest02")

        assertArrayEquals(first, again)
        assertFalse(first.contentEquals(other))
        assertFalse(first.contentEquals(key))
    }

    @Test
    fun `argon2id is deterministic and depends on the password`() {
        val derived =
            engine.argon2id(
                password = "password".toByteArray(),
                salt = "somesaltsomesalt".toByteArray(),
                params = Argon2Params(opsLimit = 2, memLimitKiB = 64 * 1024),
            )

        assertEquals(32, derived.size)
        assertArrayEquals(
            derived,
            engine.argon2id("password".toByteArray(), "somesaltsomesalt".toByteArray(), Argon2Params(2, 64 * 1024)),
        )
        assertFalse(
            derived.contentEquals(
                engine.argon2id("passw0rd".toByteArray(), "somesaltsomesalt".toByteArray(), Argon2Params(2, 64 * 1024)),
            ),
        )
    }

    @Test
    fun `ed25519 signature verifies and detects tampering`() {
        val keyPair = engine.ed25519KeyPairFromSeed(key)
        val message = "PassNote-auth-v1nonce".toByteArray()

        val signature = engine.sign(message, keyPair.secretKey)

        assertTrue(engine.verify(signature, message, keyPair.publicKey))
        assertFalse(engine.verify(signature, "other".toByteArray(), keyPair.publicKey))
    }

    @Test
    fun `ed25519 matches RFC 8032 test vector 1`() {
        val seed = TestCrypto.hex("9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60")

        val keyPair = engine.ed25519KeyPairFromSeed(seed)
        val signature = engine.sign(ByteArray(0), keyPair.secretKey)

        assertEquals("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a", keyPair.publicKey.toHex())
        assertEquals(
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155" +
                "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b",
            signature.toHex(),
        )
    }

    @Test
    fun `random bytes are not repeated`() {
        assertFalse(engine.randomBytes(32).contentEquals(engine.randomBytes(32)))
    }
}
