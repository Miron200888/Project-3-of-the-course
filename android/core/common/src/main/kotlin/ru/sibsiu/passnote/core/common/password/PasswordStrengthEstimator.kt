package ru.sibsiu.passnote.core.common.password

import com.nulabinc.zxcvbn.Zxcvbn
import javax.inject.Inject

enum class PasswordStrength {
    VERY_WEAK,
    WEAK,
    FAIR,
    GOOD,
    STRONG,
}

/**
 * Оценка надёжности пароля библиотекой zxcvbn: она учитывает не только длину и набор
 * символов, но и словарные слова, даты, клавиатурные последовательности и повторы.
 */
class PasswordStrengthEstimator
    @Inject
    constructor() {
        private val zxcvbn = Zxcvbn()

        fun estimate(password: CharSequence): PasswordStrength {
            if (password.isEmpty()) return PasswordStrength.VERY_WEAK
            return PasswordStrength.entries[zxcvbn.measure(password).score]
        }

        /** Подходит ли пароль как мастер-пароль: не короче 8 символов и не слабее [PasswordStrength.FAIR]. */
        fun isAcceptableMasterPassword(password: CharSequence): Boolean =
            password.length >= MIN_MASTER_PASSWORD_LENGTH && estimate(password) >= PasswordStrength.FAIR

        companion object {
            const val MIN_MASTER_PASSWORD_LENGTH = 8
        }
    }
