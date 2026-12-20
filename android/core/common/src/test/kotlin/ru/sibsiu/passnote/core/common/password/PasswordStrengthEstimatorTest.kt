package ru.sibsiu.passnote.core.common.password

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordStrengthEstimatorTest {
    private val estimator = PasswordStrengthEstimator()

    @Test
    fun `empty and popular passwords are very weak`() {
        assertEquals(PasswordStrength.VERY_WEAK, estimator.estimate(""))
        assertEquals(PasswordStrength.VERY_WEAK, estimator.estimate("password"))
        assertEquals(PasswordStrength.VERY_WEAK, estimator.estimate("12345678"))
    }

    @Test
    fun `long random password is strong`() {
        assertEquals(PasswordStrength.STRONG, estimator.estimate("v9#Lq2!xT7@mZ4pR"))
    }

    @Test
    fun `popular or short passwords are not accepted as master password`() {
        assertFalse(estimator.isAcceptableMasterPassword("qwerty123"))
        assertFalse(estimator.isAcceptableMasterPassword("x9#Lq2"))
    }

    @Test
    fun `reasonable passphrase is accepted as master password`() {
        assertTrue(estimator.isAcceptableMasterPassword("зелёный-чайник-42"))
    }
}
