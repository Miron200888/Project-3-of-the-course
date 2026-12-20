package ru.sibsiu.passnote.core.crypto

import javax.inject.Inject

/**
 * Иерархия ключей PassNote: какой ключ из какого получается.
 *
 * ```
 * BIP39 seed (64 байта) --BLAKE2b--> RootKey
 *   RootKey --"PNauthv1"--> пара Ed25519 (аккаунт на сервере)
 *   RootKey --"PNwrapv1"--> SeedKEK (шифрует DEK для восстановления по сид-фразе)
 *
 * DEK (случайный, 32 байта)
 *   DEK --"PNdb__v1"--> ключ базы SQLCipher
 *   DEK --"PNitemv1"--> ключ шифрования записей для синхронизации
 * ```
 *
 * Строки в кавычках — контексты `crypto_kdf`. Разные контексты дают независимые ключи:
 * зная один подключ, нельзя вычислить другой или исходный ключ.
 */
class KeyHierarchy
    @Inject
    constructor(
        private val engine: CryptoEngine,
    ) {
        /** Новый случайный DEK. Генерируется на устройстве и не покидает его в открытом виде. */
        fun newDek(): ByteArray = engine.randomBytes(CryptoEngine.KEY_BYTES)

        /** Сжимает 64-байтный BIP39 seed до 32 байт, которые принимает `crypto_kdf`. */
        fun rootKey(bip39Seed: ByteArray): ByteArray = engine.blake2b256(bip39Seed)

        /** Ключ аккаунта: открытая часть — идентификатор на сервере, секретная подписывает вход. */
        fun authKeyPair(rootKey: ByteArray): Ed25519KeyPair {
            val seed = engine.deriveSubkey(rootKey, CONTEXT_AUTH)
            try {
                return engine.ed25519KeyPairFromSeed(seed)
            } finally {
                seed.wipe()
            }
        }

        fun seedKek(rootKey: ByteArray): ByteArray = engine.deriveSubkey(rootKey, CONTEXT_SEED_WRAP)

        fun databaseKey(dek: ByteArray): ByteArray = engine.deriveSubkey(dek, CONTEXT_DATABASE)

        fun itemKey(dek: ByteArray): ByteArray = engine.deriveSubkey(dek, CONTEXT_ITEM)

        private companion object {
            const val CONTEXT_AUTH = "PNauthv1"
            const val CONTEXT_SEED_WRAP = "PNwrapv1"
            const val CONTEXT_DATABASE = "PNdb__v1"
            const val CONTEXT_ITEM = "PNitemv1"
        }
    }
