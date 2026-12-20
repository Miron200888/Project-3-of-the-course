package ru.sibsiu.passnote.security

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.sibsiu.passnote.core.database.vault.VaultClock
import ru.sibsiu.passnote.core.database.vault.VaultManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Автоблокировка по бездействию.
 *
 * Каждое касание экрана перезапускает таймер. Если за [timeoutMillis] пользователь
 * ничего не сделал, хранилище блокируется — в том числе когда приложение свёрнуто.
 * При возврате в приложение время бездействия проверяется ещё раз: система могла
 * «заморозить» процесс в фоне, и таймер в это время не шёл.
 */
@Singleton
class AutoLockManager(
    private val lockVault: suspend () -> Unit,
    private val clock: VaultClock,
    private val scope: CoroutineScope,
    private val timeoutMillis: Long,
) {
    @Inject
    constructor(vaultManager: VaultManager, clock: VaultClock) : this(
        lockVault = vaultManager::lock,
        clock = clock,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        timeoutMillis = DEFAULT_TIMEOUT_MILLIS,
    )

    private var lastInteractionMillis = clock.nowMillis()
    private var timer: Job? = null

    fun onUserInteraction() {
        lastInteractionMillis = clock.nowMillis()
        restartTimer(timeoutMillis)
    }

    fun onForeground() {
        val idleMillis = clock.nowMillis() - lastInteractionMillis
        if (idleMillis >= timeoutMillis) {
            timer?.cancel()
            scope.launch { lockVault() }
        } else {
            restartTimer(timeoutMillis - idleMillis)
        }
    }

    private fun restartTimer(delayMillis: Long) {
        timer?.cancel()
        timer =
            scope.launch {
                delay(delayMillis)
                lockVault()
            }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 60_000L
    }
}
