package ru.sibsiu.passnote.security

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoLockManagerTest {
    private var lockCount = 0

    private fun TestScope.newManager() =
        AutoLockManager(
            lockVault = { lockCount++ },
            clock = { currentTime },
            scope = backgroundScope,
            timeoutMillis = 60_000,
        )

    @Test
    fun `vault locks after the timeout without interaction`() =
        runTest {
            val manager = newManager()
            manager.onUserInteraction()

            advanceTimeBy(59_999)
            runCurrent()
            assertEquals(0, lockCount)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(1, lockCount)
        }

    @Test
    fun `every interaction restarts the timer`() =
        runTest {
            val manager = newManager()
            manager.onUserInteraction()
            advanceTimeBy(50_000)
            manager.onUserInteraction()
            advanceTimeBy(50_000)
            runCurrent()

            assertEquals(0, lockCount)
        }

    @Test
    fun `returning to the app after a long pause locks immediately`() =
        runTest {
            var now = 0L
            val manager =
                AutoLockManager(
                    lockVault = { lockCount++ },
                    clock = { now },
                    scope = backgroundScope,
                    timeoutMillis = 60_000,
                )
            now = 120_000

            manager.onForeground()
            runCurrent()

            assertEquals(1, lockCount)
        }

    @Test
    fun `returning quickly keeps the vault open for the rest of the timeout`() =
        runTest {
            val manager = newManager()
            manager.onUserInteraction()
            advanceTimeBy(20_000)

            manager.onForeground()
            advanceTimeBy(39_999)
            runCurrent()
            assertEquals(0, lockCount)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(1, lockCount)
        }
}
