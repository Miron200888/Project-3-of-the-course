package ru.sibsiu.passnote.core.crypto

import com.goterl.lazysodium.LazySodiumJava
import com.goterl.lazysodium.SodiumJava

internal object TestCrypto {
    val engine: CryptoEngine by lazy { CryptoEngine(LazySodiumJava(SodiumJava())) }

    val fastArgon2 = Argon2Params(opsLimit = 1, memLimitKiB = 8 * 1024)

    fun hex(value: String): ByteArray = value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
