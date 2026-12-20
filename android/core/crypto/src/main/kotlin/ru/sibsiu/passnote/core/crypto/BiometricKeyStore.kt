package ru.sibsiu.passnote.core.crypto

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

/**
 * Обёртка DEK под биометрию.
 *
 * Ключ AES-256-GCM создаётся внутри Android Keystore (в защищённом чипе StrongBox,
 * если он есть, иначе в TEE) и никогда не покидает его. Приложение не может ни прочитать
 * этот ключ, ни воспользоваться им без подтверждения отпечатком или лицом:
 * система разрешает одну операцию шифрования на одно подтверждение (`BiometricPrompt` + `CryptoObject`).
 *
 * Если пользователь добавит новый отпечаток, ключ станет недействительным,
 * и биометрию придётся включить заново, введя мастер-пароль.
 *
 * Формат обёртки: `версия (1) | iv (12) | шифротекст DEK + тег`.
 */
class BiometricKeyStore
    @Inject
    constructor() {
        /** Создаёт новый ключ, удаляя прежний. */
        fun createKey() {
            deleteKey()
            try {
                generateKey(strongBox = true)
            } catch (_: StrongBoxUnavailableException) {
                generateKey(strongBox = false)
            }
        }

        fun deleteKey() {
            keyStore().deleteEntry(KEY_ALIAS)
        }

        /** Шифр для включения биометрии. Его нужно передать в `BiometricPrompt`. */
        fun encryptCipher(): Cipher =
            Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }

        /**
         * Шифр для разблокировки. Его нужно передать в `BiometricPrompt`.
         *
         * @throws android.security.keystore.KeyPermanentlyInvalidatedException если набор отпечатков изменился
         */
        fun decryptCipher(wrapped: ByteArray): Cipher {
            if (wrapped.size <= 1 + IV_BYTES || wrapped[0] != FORMAT_VERSION) {
                throw CryptoException("Unsupported biometric wrap version")
            }
            val iv = wrapped.copyOfRange(1, 1 + IV_BYTES)
            return Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
            }
        }

        /** Шифрует DEK шифром, который пользователь подтвердил биометрией. */
        fun wrap(
            authorizedCipher: Cipher,
            dek: ByteArray,
        ): ByteArray = byteArrayOf(FORMAT_VERSION) + authorizedCipher.iv + authorizedCipher.doFinal(dek)

        /** Расшифровывает DEK шифром, который пользователь подтвердил биометрией. */
        fun unwrap(
            authorizedCipher: Cipher,
            wrapped: ByteArray,
        ): ByteArray =
            try {
                authorizedCipher.doFinal(wrapped, 1 + IV_BYTES, wrapped.size - 1 - IV_BYTES)
            } catch (_: javax.crypto.AEADBadTagException) {
                throw DecryptionFailedException()
            }

        private fun generateKey(strongBox: Boolean) {
            val builder =
                KeyGenParameterSpec
                    .Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .setUserAuthenticationRequired(true)
                    .setInvalidatedByBiometricEnrollment(true)
                    .setIsStrongBoxBacked(strongBox)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            }
            KeyGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                .apply { init(builder.build()) }
                .generateKey()
        }

        private fun secretKey(): SecretKey =
            keyStore().getKey(KEY_ALIAS, null) as? SecretKey ?: throw CryptoException("Biometric key is missing")

        private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

        private companion object {
            const val ANDROID_KEYSTORE = "AndroidKeyStore"
            const val KEY_ALIAS = "passnote_biometric_dek_wrap"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val FORMAT_VERSION: Byte = 1
            const val KEY_BITS = 256
            const val IV_BYTES = 12
            const val TAG_BITS = 128
        }
    }
