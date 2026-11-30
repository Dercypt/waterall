package com.waterall.domain.model

/**
 * Represents an authenticated BWD HydroTrack user.
 */
data class AuthUser(
    val uid: String,
    val fullName: String,
    val email: String
)

/**
 * Outcome of an authentication attempt (sign-in or registration).
 */
sealed class AuthResult {
    data class Success(val user: AuthUser) : AuthResult()
    data class Error(val message: String) : AuthResult()
}
