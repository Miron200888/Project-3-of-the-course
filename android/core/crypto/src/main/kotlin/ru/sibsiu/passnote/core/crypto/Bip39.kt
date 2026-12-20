package ru.sibsiu.passnote.core.crypto

import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Сид-фраза не прошла проверку: неизвестное слово, неверная длина или контрольная сумма. */
class InvalidMnemonicException(
    message: String,
) : CryptoException(message)

/**
 * Сид-фразы по стандарту BIP39.
 *
 * Это кодирование, а не шифр: случайные байты (энтропия) плюс контрольная сумма
 * SHA-256 режутся на группы по 11 бит, каждая группа — номер слова в словаре из 2048 слов.
 * Для 12 слов: 128 бит энтропии + 4 бита контрольной суммы = 132 бита = 12 × 11.
 *
 * SHA-256 и PBKDF2 берутся из стандартной библиотеки. Реализация проверяется
 * официальными тестовыми векторами (см. `Bip39Test`).
 */
class Bip39(
    private val wordlist: List<String>,
) {
    init {
        require(wordlist.size == WORDLIST_SIZE) { "BIP39 wordlist must contain $WORDLIST_SIZE words" }
    }

    private val wordIndex: Map<String, Int> = wordlist.withIndex().associate { it.value to it.index }

    /** Превращает энтропию (16, 20, 24, 28 или 32 байта) в сид-фразу. */
    fun entropyToMnemonic(entropy: ByteArray): List<String> {
        require(entropy.size in ENTROPY_SIZES) { "Entropy must be one of $ENTROPY_SIZES bytes" }
        val entropyBits = entropy.size * BITS_IN_BYTE
        val checksumBits = entropyBits / CHECKSUM_DIVISOR
        val hash = sha256(entropy)

        val bits = BooleanArray(entropyBits + checksumBits)
        for (i in 0 until entropyBits) bits[i] = entropy.bitAt(i)
        for (i in 0 until checksumBits) bits[entropyBits + i] = hash.bitAt(i)

        return List(bits.size / BITS_PER_WORD) { wordNumber ->
            var index = 0
            for (bit in 0 until BITS_PER_WORD) {
                index = (index shl 1) or (if (bits[wordNumber * BITS_PER_WORD + bit]) 1 else 0)
            }
            wordlist[index]
        }
    }

    /**
     * Проверяет сид-фразу и возвращает её энтропию.
     *
     * @throws InvalidMnemonicException если фраза неверна
     */
    fun mnemonicToEntropy(words: List<String>): ByteArray {
        if (words.size !in WORD_COUNTS) throw InvalidMnemonicException("Wrong number of words")

        val bits = BooleanArray(words.size * BITS_PER_WORD)
        words.forEachIndexed { wordNumber, word ->
            val index = wordIndex[word] ?: throw InvalidMnemonicException("Unknown word")
            for (bit in 0 until BITS_PER_WORD) {
                bits[wordNumber * BITS_PER_WORD + bit] = (index shr (BITS_PER_WORD - 1 - bit)) and 1 == 1
            }
        }

        val checksumBits = bits.size / (CHECKSUM_DIVISOR + 1)
        val entropyBits = bits.size - checksumBits
        val entropy = ByteArray(entropyBits / BITS_IN_BYTE)
        for (i in 0 until entropyBits) {
            if (bits[i]) {
                entropy[i / BITS_IN_BYTE] =
                    (entropy[i / BITS_IN_BYTE].toInt() or (1 shl (BITS_IN_BYTE - 1 - i % BITS_IN_BYTE))).toByte()
            }
        }

        val hash = sha256(entropy)
        for (i in 0 until checksumBits) {
            if (bits[entropyBits + i] != hash.bitAt(i)) {
                entropy.wipe()
                throw InvalidMnemonicException("Checksum mismatch")
            }
        }
        return entropy
    }

    fun isValid(words: List<String>): Boolean =
        try {
            mnemonicToEntropy(words).wipe()
            true
        } catch (_: InvalidMnemonicException) {
            false
        }

    /**
     * Получает из сид-фразы 64-байтный seed: PBKDF2-HMAC-SHA512, 2048 итераций,
     * соль — строка "mnemonic" плюс необязательная парольная фраза.
     * PassNote парольную фразу не использует, она нужна только тестовым векторам.
     */
    fun toSeed(
        words: List<String>,
        passphrase: String = "",
    ): ByteArray {
        val mnemonic = words.joinToString(" ").toCharArray()
        val spec =
            PBEKeySpec(mnemonic, (SALT_PREFIX + passphrase).toByteArray(Charsets.UTF_8), PBKDF2_ROUNDS, SEED_BITS)
        try {
            return SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            mnemonic.wipe()
        }
    }

    fun contains(word: String): Boolean = word in wordIndex

    /** Слова словаря, начинающиеся с [prefix]. Используется для подсказок при вводе фразы. */
    fun suggestions(
        prefix: String,
        limit: Int = 4,
    ): List<String> {
        if (prefix.isEmpty()) return emptyList()
        return wordlist
            .asSequence()
            .filter { it.startsWith(prefix) }
            .take(limit)
            .toList()
    }

    private fun sha256(input: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(input)

    private fun ByteArray.bitAt(position: Int): Boolean =
        (this[position / BITS_IN_BYTE].toInt() shr (BITS_IN_BYTE - 1 - position % BITS_IN_BYTE)) and 1 == 1

    companion object {
        /** Длина энтропии для фразы из 12 слов. */
        const val ENTROPY_BYTES_12_WORDS = 16
        const val WORDS_IN_PHRASE = 12

        private const val WORDLIST_SIZE = 2048
        private const val BITS_PER_WORD = 11
        private const val BITS_IN_BYTE = 8
        private const val CHECKSUM_DIVISOR = 32
        private const val PBKDF2_ROUNDS = 2048
        private const val SEED_BITS = 512
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA512"
        private const val SALT_PREFIX = "mnemonic"
        private const val WORDLIST_RESOURCE = "/bip39/english.txt"
        private val ENTROPY_SIZES = listOf(16, 20, 24, 28, 32)
        private val WORD_COUNTS = listOf(12, 15, 18, 21, 24)

        /** Загружает официальный английский словарь BIP39 из ресурсов модуля. */
        fun english(): Bip39 {
            val stream =
                checkNotNull(Bip39::class.java.getResourceAsStream(WORDLIST_RESOURCE)) { "BIP39 wordlist is missing" }
            val words =
                stream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.readLines().filter { it.isNotBlank() }
                }
            return Bip39(words)
        }
    }
}
