package ru.sibsiu.passnote.core.crypto

import com.goterl.lazysodium.LazySodium
import com.goterl.lazysodium.interfaces.PwHash
import com.sun.jna.NativeLong
import javax.inject.Inject

/** Ошибка криптографической операции. Текст не содержит секретов. */
open class CryptoException(
    message: String,
) : Exception(message)

/** Расшифровка не удалась: неверный ключ либо данные изменены или повреждены. */
class DecryptionFailedException : CryptoException("Decryption failed: wrong key or corrupted data")

/** Пара ключей Ed25519. Секретный ключ — 64 байта в формате libsodium. */
class Ed25519KeyPair(
    val publicKey: ByteArray,
    val secretKey: ByteArray,
)

/**
 * Единственное место в приложении, которое вызывает libsodium.
 *
 * Класс ничего не знает о сид-фразах, DEK и записях: он только даёт
 * готовые примитивы в удобном для Kotlin виде. Своих алгоритмов здесь нет.
 */
class CryptoEngine
    @Inject
    constructor(
        private val sodium: LazySodium,
    ) {
        /** Криптографически стойкие случайные байты из libsodium. */
        fun randomBytes(size: Int): ByteArray = sodium.randomBytesBuf(size)

        /** BLAKE2b с выходом 32 байта. */
        fun blake2b256(input: ByteArray): ByteArray {
            val output = ByteArray(KEY_BYTES)
            check(sodium.cryptoGenericHash(output, output.size, input, input.size.toLong())) { "BLAKE2b failed" }
            return output
        }

        /**
         * Выводит подключ из главного ключа функцией `crypto_kdf` (BLAKE2b).
         *
         * @param masterKey главный ключ, ровно 32 байта
         * @param context назначение подключа, ровно 8 символов ASCII
         */
        fun deriveSubkey(
            masterKey: ByteArray,
            context: String,
            subkeyId: Long = 1,
        ): ByteArray {
            require(masterKey.size == KEY_BYTES) { "Master key must be $KEY_BYTES bytes" }
            require(context.length == KDF_CONTEXT_BYTES) { "Context must be $KDF_CONTEXT_BYTES characters" }
            val subkey = ByteArray(KEY_BYTES)
            val result =
                sodium.cryptoKdfDeriveFromKey(
                    subkey,
                    subkey.size,
                    subkeyId,
                    context.toByteArray(Charsets.US_ASCII),
                    masterKey,
                )
            check(result == 0) { "Key derivation failed" }
            return subkey
        }

        /** Детерминированно получает пару ключей Ed25519 из 32 байт. */
        fun ed25519KeyPairFromSeed(seed: ByteArray): Ed25519KeyPair {
            require(seed.size == KEY_BYTES) { "Seed must be $KEY_BYTES bytes" }
            val publicKey = ByteArray(ED25519_PUBLIC_KEY_BYTES)
            val secretKey = ByteArray(ED25519_SECRET_KEY_BYTES)
            check(sodium.cryptoSignSeedKeypair(publicKey, secretKey, seed)) { "Ed25519 key generation failed" }
            return Ed25519KeyPair(publicKey, secretKey)
        }

        /** Подпись Ed25519, 64 байта. */
        fun sign(
            message: ByteArray,
            secretKey: ByteArray,
        ): ByteArray {
            val signature = ByteArray(ED25519_SIGNATURE_BYTES)
            check(sodium.cryptoSignDetached(signature, message, message.size.toLong(), secretKey)) { "Signing failed" }
            return signature
        }

        fun verify(
            signature: ByteArray,
            message: ByteArray,
            publicKey: ByteArray,
        ): Boolean = sodium.cryptoSignVerifyDetached(signature, message, message.size, publicKey)

        /**
         * Шифрует XChaCha20-Poly1305 со случайным nonce.
         *
         * @return `nonce (24 байта) | шифротекст | тег (16 байт)`
         */
        fun aeadEncrypt(
            plaintext: ByteArray,
            associatedData: ByteArray,
            key: ByteArray,
        ): ByteArray {
            require(key.size == KEY_BYTES) { "Key must be $KEY_BYTES bytes" }
            val nonce = randomBytes(AEAD_NONCE_BYTES)
            val ciphertext = ByteArray(plaintext.size + AEAD_TAG_BYTES)
            val ok =
                sodium.cryptoAeadXChaCha20Poly1305IetfEncrypt(
                    ciphertext,
                    null,
                    plaintext,
                    plaintext.size.toLong(),
                    associatedData,
                    associatedData.size.toLong(),
                    null,
                    nonce,
                    key,
                )
            check(ok) { "Encryption failed" }
            return nonce + ciphertext
        }

        /**
         * Расшифровывает результат [aeadEncrypt].
         *
         * @throws DecryptionFailedException если ключ неверный либо изменены шифротекст,
         * nonce или associated data
         */
        fun aeadDecrypt(
            blob: ByteArray,
            associatedData: ByteArray,
            key: ByteArray,
        ): ByteArray {
            require(key.size == KEY_BYTES) { "Key must be $KEY_BYTES bytes" }
            if (blob.size < AEAD_NONCE_BYTES + AEAD_TAG_BYTES) throw DecryptionFailedException()
            val nonce = blob.copyOfRange(0, AEAD_NONCE_BYTES)
            val ciphertext = blob.copyOfRange(AEAD_NONCE_BYTES, blob.size)
            val plaintext = ByteArray(ciphertext.size - AEAD_TAG_BYTES)
            val ok =
                sodium.cryptoAeadXChaCha20Poly1305IetfDecrypt(
                    plaintext,
                    null,
                    null,
                    ciphertext,
                    ciphertext.size.toLong(),
                    associatedData,
                    associatedData.size.toLong(),
                    nonce,
                    key,
                )
            if (!ok) {
                plaintext.wipe()
                throw DecryptionFailedException()
            }
            return plaintext
        }

        /** Выводит 32-байтный ключ из пароля алгоритмом Argon2id. */
        fun argon2id(
            password: ByteArray,
            salt: ByteArray,
            params: Argon2Params,
        ): ByteArray {
            require(salt.size == ARGON2_SALT_BYTES) { "Salt must be $ARGON2_SALT_BYTES bytes" }
            val key = ByteArray(KEY_BYTES)
            val ok =
                sodium.cryptoPwHash(
                    key,
                    key.size,
                    password,
                    password.size,
                    salt,
                    params.opsLimit.toLong(),
                    NativeLong(params.memLimitKiB.toLong() * BYTES_IN_KIB),
                    PwHash.Alg.PWHASH_ALG_ARGON2ID13,
                )
            check(ok) { "Argon2id failed" }
            return key
        }

        companion object {
            const val KEY_BYTES = 32
            const val KDF_CONTEXT_BYTES = 8
            const val AEAD_NONCE_BYTES = 24
            const val AEAD_TAG_BYTES = 16
            const val ARGON2_SALT_BYTES = 16
            const val ED25519_PUBLIC_KEY_BYTES = 32
            const val ED25519_SECRET_KEY_BYTES = 64
            const val ED25519_SIGNATURE_BYTES = 64
            private const val BYTES_IN_KIB = 1024L
        }
    }

/**
 * Параметры Argon2id. Хранятся рядом с солью, чтобы их можно было усилить
 * в будущих версиях, не ломая уже созданные хранилища.
 */
data class Argon2Params(
    val opsLimit: Int,
    val memLimitKiB: Int,
) {
    companion object {
        /** Стартовые значения: 3 прохода, 64 МБ. Требуют калибровки на реальном устройстве. */
        val DEFAULT = Argon2Params(opsLimit = 3, memLimitKiB = 64 * 1024)
    }
}

/** Затирает секрет нулями. Вызывается сразу после использования. */
fun ByteArray.wipe() = fill(0)

/** Затирает секрет нулями. Вызывается сразу после использования. */
fun CharArray.wipe() = fill('\u0000')
