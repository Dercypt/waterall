package com.waterall.data

import com.waterall.domain.model.AuthResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [FirebaseAuthRepository] validation and offline/unavailable-service fallbacks.
 */
class FirebaseAuthRepositoryTest {

    @Test
    fun testInitialUserIsNullWhenFirebaseUnavailable() {
        val repo = FirebaseAuthRepository(authProvider = { null })
        assertNull(repo.currentUser.value)
    }

    @Test
    fun testSignInRejectsInvalidEmailBeforeCallingFirebase() {
        var callCount = 0
        val repo = FirebaseAuthRepository(authProvider = {
            callCount += 1
            null
        })
        var captured: AuthResult? = null
        repo.signIn("bad-email", "secret123") { captured = it }

        assertTrue(captured is AuthResult.Error)
        assertEquals(1, callCount)
    }

    @Test
    fun testRegisterRejectsBlankNameBeforeCallingFirebase() {
        var callCount = 0
        val repo = FirebaseAuthRepository(authProvider = {
            callCount += 1
            null
        })
        var captured: AuthResult? = null
        repo.register("   ", "juan@waterall.org", "secret123") { captured = it }

        assertTrue(captured is AuthResult.Error)
        assertEquals(1, callCount)
    }

    @Test
    fun testSignInReturnsErrorWhenFirebaseUnavailable() {
        val repo = FirebaseAuthRepository(authProvider = { null })
        var captured: AuthResult? = null
        repo.signIn("juan@waterall.org", "secret123") { captured = it }

        assertEquals(AuthResult.Error("Authentication service unavailable."), captured)
    }

    @Test
    fun testSignOutClearsCurrentUserSafelyWhenFirebaseUnavailable() {
        val repo = FirebaseAuthRepository(authProvider = { null })
        repo.signOut()
        assertNull(repo.currentUser.value)
    }
}
