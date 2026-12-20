package ru.sibsiu.passnote.core.crypto

import java.nio.ByteBuffer
import java.nio.CharBuffer
import javax.inject.Inject

/**
 * DEK, зашифрованный ключом из мастер-пароля, вместе со всем, что нужно для расшифровки:
 * параметрами Argon2id и солью. Сам пароль и ключ из него сюда не попадают.
 *
 * Формат [encode]: `версия (1) | opsLimit (4) | memLimitKiB (4) | соль (16) | обёртка`.
 */
class PasswordWrappedDek(
    val params: Argon2Params,
    val salt: ByteArray,
    val blob: ByteArray,
) {
    fun encode(): ByteArray =
        ByteBuffer
            .allocate(HEADER_BYTES + blob.size)
            .put(FORMAT_VERSION)
            .putInt(params.opsLimit)
            .putInt(params.memLimitKiB)
            .put(salt)
            .put(blob)
            .array()

    companion object {
        private const val FORMAT_VERSION: Byte = 1
        private const val HEADER_BYTES = 1 + Int.SIZE_BYTES + Int.SIZE_BYTES + CryptoEngine.ARGON2_SALT_BYTES

        fun decode(bytes: ByteArray): PasswordWrappedDek {
            if (bytes.size <= HEADER_BYTES) throw CryptoException("Password wrap is too short")
            val buffer = ByteBuffer.wrap(bytes)
            if (buffer.get() != FORMAT_VERSION) throw CryptoException("Unsupported password wrap version")
            val params = Argon2Params(opsLimit = buffer.getInt(), memLimitKiB = buffer.getInt())
            val salt = ByteArray(CryptoEngine.ARGON2_SALT_BYTES).also { buffer.get(it) }
            val blob = ByteArray(buffer.remaining()).also { buffer.get(it) }
            return PasswordWrappedDek(params, salt, blob)
        }
    }
}

/**
 * «Обёртки» DEK: один и тот же ключ данных хранится зашифрованным под разными ключами.
 *
 * - под ключом из мастер-пароля — для ежедневной разблокировки;
 * - под ключом из сид-фразы (SeedKEK) — для восстановления и для нового устройства.
 *
 * Благодаря этому смена мастер-пароля не требует перешифровки данных:
 * достаточно заново обернуть тот же DEK.
 *
 * Формат обёртки: `версия (1) | nonce (24) | шифротекст DEK + тег (48)`.
 * В associated data записано назначение обёртки, поэтому парольную обёртку
 * нельзя выдать за обёртку под сид-фразу и наоборот.
 */
class DekWrapper
    @Inject
    constructor(
        private val engine: CryptoEngine,
    ) {
        fun wrapWithSeedKek(
            dek: ByteArray,
            seedKek: ByteArray,
        ): ByteArray = wrap(dek, seedKek, AD_SEED)

        /** @throws DecryptionFailedException если сид-фраза не та или обёртка повреждена */
        fun unwrapWithSeedKek(
            wrapped: ByteArray,
            seedKek: ByteArray,
        ): ByteArray = unwrap(wrapped, seedKek, AD_SEED)

        fun wrapWithPassword(
            dek: ByteArray,
            password: CharArray,
            params: Argon2Params = Argon2Params.DEFAULT,
        ): PasswordWrappedDek {
            val salt = engine.randomBytes(CryptoEngine.ARGON2_SALT_BYTES)
            val kek = passwordKek(password, salt, params)
            try {
                return PasswordWrappedDek(params, salt, wrap(dek, kek, AD_PASSWORD))
            } finally {
                kek.wipe()
            }
        }

        /** @throws DecryptionFailedException если мастер-пароль неверный или обёртка повреждена */
        fun unwrapWithPassword(
            wrapped: PasswordWrappedDek,
            password: CharArray,
        ): ByteArray {
            val kek = passwordKek(password, wrapped.salt, wrapped.params)
            try {
                return unwrap(wrapped.blob, kek, AD_PASSWORD)
            } finally {
                kek.wipe()
            }
        }

        private fun passwordKek(
            password: CharArray,
            salt: ByteArray,
            params: Argon2Params,
        ): ByteArray {
            val encoded = Charsets.UTF_8.encode(CharBuffer.wrap(password))
            val passwordBytes = ByteArray(encoded.remaining()).also { encoded.get(it) }
            try {
                return engine.argon2id(passwordBytes, salt, params)
            } finally {
                passwordBytes.wipe()
                if (encoded.hasArray()) encoded.array().wipe()
            }
        }

        private fun wrap(
            dek: ByteArray,
            kek: ByteArray,
            associatedData: ByteArray,
        ): ByteArray = byteArrayOf(FORMAT_VERSION) + engine.aeadEncrypt(dek, associatedData, kek)

        private fun unwrap(
            wrapped: ByteArray,
            kek: ByteArray,
            associatedData: ByteArray,
        ): ByteArray {
            if (wrapped.isEmpty() || wrapped[0] != FORMAT_VERSION) throw CryptoException("Unsupported DEK wrap version")
            return engine.aeadDecrypt(wrapped.copyOfRange(1, wrapped.size), associatedData, kek)
        }

        private companion object {
            const val FORMAT_VERSION: Byte = 1
            val AD_SEED = "PassNote/wrap/seed/v1".toByteArray(Charsets.US_ASCII)
            val AD_PASSWORD = "PassNote/wrap/password/v1".toByteArray(Charsets.US_ASCII)
        }
    }
