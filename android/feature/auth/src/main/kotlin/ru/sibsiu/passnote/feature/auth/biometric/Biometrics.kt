package ru.sibsiu.passnote.feature.auth.biometric

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.crypto.Cipher
import javax.inject.Inject

/** Есть ли на устройстве надёжная биометрия и настроена ли она. */
fun interface BiometricAvailability {
    fun isAvailable(): Boolean
}

class SystemBiometricAvailability
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : BiometricAvailability {
        override fun isAvailable(): Boolean =
            BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class BiometricModule {
    @Binds
    abstract fun bindBiometricAvailability(availability: SystemBiometricAvailability): BiometricAvailability
}

/**
 * Показывает системное окно биометрии и привязывает его к шифру из Android Keystore.
 *
 * Шифр начинает работать только после успешного подтверждения: без отпечатка или лица
 * расшифровать DEK нельзя, даже если обойти само окно.
 */
fun showBiometricPrompt(
    activity: FragmentActivity,
    title: String,
    negativeButton: String,
    cipher: Cipher,
    onSuccess: (Cipher) -> Unit,
    onCancel: () -> Unit,
) {
    val callback =
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val authorizedCipher = result.cryptoObject?.cipher
                if (authorizedCipher == null) onCancel() else onSuccess(authorizedCipher)
            }

            override fun onAuthenticationError(
                errorCode: Int,
                errString: CharSequence,
            ) {
                onCancel()
            }
        }
    val promptInfo =
        BiometricPrompt.PromptInfo
            .Builder()
            .setTitle(title)
            .setNegativeButtonText(negativeButton)
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .build()
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        .authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
}

fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}
