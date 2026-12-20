package ru.sibsiu.passnote.core.database.vault

import org.junit.Assert.assertEquals
import org.junit.Test

class UnlockThrottleTest {
    @Test
    fun `first attempts are free`() {
        (0..UnlockThrottle.FREE_ATTEMPTS).forEach { attempts ->
            assertEquals(0L, UnlockThrottle.delayMillis(attempts))
        }
    }

    @Test
    fun `delay doubles with every further failure`() {
        assertEquals(30_000L, UnlockThrottle.delayMillis(5))
        assertEquals(60_000L, UnlockThrottle.delayMillis(6))
        assertEquals(120_000L, UnlockThrottle.delayMillis(7))
    }

    @Test
    fun `delay never exceeds one hour`() {
        assertEquals(3_600_000L, UnlockThrottle.delayMillis(20))
        assertEquals(3_600_000L, UnlockThrottle.delayMillis(10_000))
    }
}
