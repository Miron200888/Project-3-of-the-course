package ru.sibsiu.passnote.core.database.vault

import android.content.Context
import androidx.room.Room
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import ru.sibsiu.passnote.core.crypto.wipe
import ru.sibsiu.passnote.core.database.room.AccountEntity
import ru.sibsiu.passnote.core.database.room.PassNoteDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** Данные аккаунта, которые лежат внутри зашифрованной базы. */
class StoredAccount(
    val seedEntropy: ByteArray,
    val publicKey: ByteArray,
)

/**
 * Зашифрованная база, как её видит [VaultManager]: открыть ключом, закрыть, удалить.
 * Интерфейс нужен, чтобы логику хранилища можно было тестировать без Android.
 */
interface VaultDatabase {
    /** @throws Exception если ключ не подходит к существующему файлу базы */
    fun open(databaseKey: ByteArray)

    fun close()

    fun delete()

    suspend fun saveAccount(account: StoredAccount)

    suspend fun loadAccount(): StoredAccount?
}

/** Даёт доступ к открытой базе. Пока хранилище заблокировано, значение — `null`. */
interface OpenDatabaseProvider {
    val database: StateFlow<PassNoteDatabase?>
}

/**
 * База Room поверх SQLCipher: файл на диске зашифрован целиком (AES-256).
 *
 * Ключ передаётся SQLCipher в «сыром» виде (`x'...'`): он уже получен из DEK
 * и имеет полную стойкость, поэтому медленное растягивание пароля внутри SQLCipher
 * не нужно. Это делает открытие базы быстрым, что важно для разблокировки по биометрии.
 */
@Singleton
class RoomVaultDatabase
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : VaultDatabase,
        OpenDatabaseProvider {
        private val _database = MutableStateFlow<PassNoteDatabase?>(null)

        override val database: StateFlow<PassNoteDatabase?> = _database.asStateFlow()

        private var passphrase: ByteArray? = null

        override fun open(databaseKey: ByteArray) {
            close()
            System.loadLibrary("sqlcipher")
            val rawKey = rawKeyPassphrase(databaseKey)
            val opened =
                Room
                    .databaseBuilder(context, PassNoteDatabase::class.java, PassNoteDatabase.FILE_NAME)
                    .openHelperFactory(SupportOpenHelperFactory(rawKey))
                    .build()
            try {
                opened.openHelper.writableDatabase
            } catch (e: Exception) {
                opened.close()
                rawKey.wipe()
                throw e
            }
            passphrase = rawKey
            _database.value = opened
        }

        override fun close() {
            _database.value?.close()
            _database.value = null
            passphrase?.wipe()
            passphrase = null
        }

        override fun delete() {
            close()
            context.deleteDatabase(PassNoteDatabase.FILE_NAME)
        }

        override suspend fun saveAccount(account: StoredAccount) {
            requireOpen().accountDao().upsert(
                AccountEntity(seedEntropy = account.seedEntropy, publicKey = account.publicKey),
            )
        }

        override suspend fun loadAccount(): StoredAccount? =
            requireOpen().accountDao().get()?.let { StoredAccount(it.seedEntropy, it.publicKey) }

        private fun requireOpen(): PassNoteDatabase = checkNotNull(_database.value) { "Vault database is locked" }

        private fun rawKeyPassphrase(databaseKey: ByteArray): ByteArray {
            val hexDigits = "0123456789abcdef"
            val result = ByteArray(databaseKey.size * 2 + RAW_KEY_WRAPPER_CHARS)
            result[0] = 'x'.code.toByte()
            result[1] = '\''.code.toByte()
            databaseKey.forEachIndexed { index, byte ->
                val value = byte.toInt() and 0xFF
                result[2 + index * 2] = hexDigits[value shr 4].code.toByte()
                result[3 + index * 2] = hexDigits[value and 0x0F].code.toByte()
            }
            result[result.lastIndex] = '\''.code.toByte()
            return result
        }

        private companion object {
            const val RAW_KEY_WRAPPER_CHARS = 3
        }
    }
