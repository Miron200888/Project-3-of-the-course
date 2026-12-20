package ru.sibsiu.passnote.core.crypto

import java.nio.ByteBuffer
import java.util.UUID
import javax.inject.Inject

/**
 * Шифрование одной записи для отправки на сервер.
 *
 * Формат блоба: `версия (1) | nonce (24) | шифротекст + тег`.
 * В associated data входят id записи и версия формата. Поэтому сервер не может
 * незаметно подменить одну запись другой: блоб расшифруется только под своим id.
 */
class ItemCipher
    @Inject
    constructor(
        private val engine: CryptoEngine,
    ) {
        fun encrypt(
            itemKey: ByteArray,
            itemId: UUID,
            plaintext: ByteArray,
        ): ByteArray = byteArrayOf(FORMAT_VERSION) + engine.aeadEncrypt(plaintext, associatedData(itemId), itemKey)

        /** @throws DecryptionFailedException если ключ или id не те либо блоб изменён */
        fun decrypt(
            itemKey: ByteArray,
            itemId: UUID,
            blob: ByteArray,
        ): ByteArray {
            if (blob.isEmpty() || blob[0] != FORMAT_VERSION) throw CryptoException("Unsupported item blob version")
            return engine.aeadDecrypt(blob.copyOfRange(1, blob.size), associatedData(itemId), itemKey)
        }

        private fun associatedData(itemId: UUID): ByteArray =
            ByteBuffer
                .allocate(UUID_BYTES + 1)
                .putLong(itemId.mostSignificantBits)
                .putLong(itemId.leastSignificantBits)
                .put(FORMAT_VERSION)
                .array()

        private companion object {
            const val FORMAT_VERSION: Byte = 1
            const val UUID_BYTES = 16
        }
    }
