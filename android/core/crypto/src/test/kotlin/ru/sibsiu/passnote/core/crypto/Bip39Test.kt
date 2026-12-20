package ru.sibsiu.passnote.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.sibsiu.passnote.core.crypto.TestCrypto.toHex

class Bip39Test {
    private val bip39 = Bip39.english()

    private data class Vector(
        val entropyHex: String,
        val mnemonic: String,
        val seedHex: String,
    )

    private val officialVectors: List<Vector> by lazy {
        val json =
            checkNotNull(javaClass.getResourceAsStream("/bip39/vectors.json"))
                .bufferedReader()
                .use { it.readText() }
        val englishSection = json.substringAfter("\"english\":").substringBefore("\n    ]")
        Regex("\"([^\"]*)\"")
            .findAll(englishSection)
            .map { it.groupValues[1] }
            .chunked(4)
            .map { (entropy, mnemonic, seed, _) -> Vector(entropy, mnemonic, seed) }
            .toList()
    }

    @Test
    fun `official vector file is fully loaded`() {
        assertEquals(24, officialVectors.size)
    }

    @Test
    fun `entropy to mnemonic matches official vectors`() {
        officialVectors.forEach { vector ->
            val words = bip39.entropyToMnemonic(TestCrypto.hex(vector.entropyHex))

            assertEquals(vector.mnemonic, words.joinToString(" "))
        }
    }

    @Test
    fun `mnemonic to entropy matches official vectors`() {
        officialVectors.forEach { vector ->
            val entropy = bip39.mnemonicToEntropy(vector.mnemonic.split(" "))

            assertEquals(vector.entropyHex, entropy.toHex())
        }
    }

    @Test
    fun `seed matches official vectors`() {
        officialVectors.forEach { vector ->
            val seed = bip39.toSeed(vector.mnemonic.split(" "), passphrase = "TREZOR")

            assertEquals(vector.seedHex, seed.toHex())
        }
    }

    @Test
    fun `sixteen bytes of entropy give twelve words`() {
        val words = bip39.entropyToMnemonic(ByteArray(Bip39.ENTROPY_BYTES_12_WORDS) { it.toByte() })

        assertEquals(Bip39.WORDS_IN_PHRASE, words.size)
        assertArrayEquals(ByteArray(Bip39.ENTROPY_BYTES_12_WORDS) { it.toByte() }, bip39.mnemonicToEntropy(words))
    }

    @Test
    fun `wrong checksum is rejected`() {
        val words = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon"

        assertFalse(bip39.isValid(words.split(" ")))
    }

    @Test
    fun `unknown word is rejected`() {
        val words = "abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon пароль"

        assertThrows(InvalidMnemonicException::class.java) { bip39.mnemonicToEntropy(words.split(" ")) }
    }

    @Test
    fun `wrong word count is rejected`() {
        assertFalse(bip39.isValid(listOf("abandon", "about")))
    }

    @Test
    fun `swapping two words breaks the phrase`() {
        val words = bip39.entropyToMnemonic(TestCrypto.hex("7f7f7f7f7f7f7f7f7f7f7f7f7f7f7f7f")).toMutableList()
        val first = words.indexOfFirst { it != words.last() }
        words[first] = words.last().also { words[words.lastIndex] = words[first] }

        assertFalse(bip39.isValid(words))
    }

    @Test
    fun `suggestions start with the prefix and are limited`() {
        val suggestions = bip39.suggestions("ab", limit = 3)

        assertEquals(listOf("abandon", "ability", "able"), suggestions)
        assertTrue(bip39.suggestions("").isEmpty())
    }
}
