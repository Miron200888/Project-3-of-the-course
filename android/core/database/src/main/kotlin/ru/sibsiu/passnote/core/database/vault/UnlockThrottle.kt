package ru.sibsiu.passnote.core.database.vault

/**
 * Нарастающая задержка после неверных вводов мастер-пароля.
 *
 * Первые [FREE_ATTEMPTS] ошибок прощаются. Дальше каждая новая ошибка
 * удваивает паузу: 30 с, 1 мин, 2 мин ... но не больше часа.
 */
object UnlockThrottle {
    const val FREE_ATTEMPTS = 4
    private const val BASE_DELAY_MILLIS = 30_000L
    private const val MAX_DELAY_MILLIS = 60 * 60 * 1000L
    private const val MAX_DOUBLINGS = 16

    fun delayMillis(failedAttempts: Int): Long {
        if (failedAttempts <= FREE_ATTEMPTS) return 0
        val doublings = (failedAttempts - FREE_ATTEMPTS - 1).coerceAtMost(MAX_DOUBLINGS)
        return (BASE_DELAY_MILLIS shl doublings).coerceAtMost(MAX_DELAY_MILLIS)
    }
}
