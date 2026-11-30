package com.waterall.domain.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Pure JVM unit tests for [AuthValidator].
 */
class AuthValidatorTest {

    @Test
    fun testValidLoginReturnsNull() {
        assertNull(AuthValidator.validateLogin("juan@waterall.org", "secret123"))
    }

    @Test
    fun testValidLoginTrimsSurroundingEmailWhitespace() {
        assertNull(AuthValidator.validateLogin("  juan@waterall.org  ", "secret123"))
    }

    @Test
    fun testBlankEmailRejected() {
        assertNotNull(AuthValidator.validateLogin("   ", "secret123"))
    }

    @Test
    fun testMalformedEmailRejected() {
        assertNotNull(AuthValidator.validateLogin("not-an-email", "secret123"))
        assertNotNull(AuthValidator.validateLogin("user@domain", "secret123"))
    }

    @Test
    fun testEmptyOrShortPasswordRejected() {
        assertNotNull(AuthValidator.validateLogin("juan@waterall.org", ""))
        assertNotNull(AuthValidator.validateLogin("juan@waterall.org", "12345"))
    }

    @Test
    fun testValidRegistrationReturnsNull() {
        assertNull(
            AuthValidator.validateRegistration(
                fullName = "Juan Dela Cruz",
                email = "juan@waterall.org",
                password = "password1"
            )
        )
    }

    @Test
    fun testRegistrationRejectsBlankFullName() {
        val error = AuthValidator.validateRegistration(
            fullName = "   ",
            email = "juan@waterall.org",
            password = "password1"
        )
        assertEquals("Full name is required.", error)
    }
}
