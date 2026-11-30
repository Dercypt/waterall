package com.waterall.domain.auth

/**
 * Pure Kotlin validation rules for login and registration inputs.
 */
object AuthValidator {

    const val MIN_PASSWORD_LENGTH = 6
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    /**
     * Validates sign-in credentials. Returns an error message, or null when valid.
     */
    fun validateLogin(email: String, password: String): String? {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) return "Email is required."
        if (!EMAIL_REGEX.matches(trimmedEmail)) return "Enter a valid email address."
        if (password.isEmpty()) return "Password is required."
        if (password.length < MIN_PASSWORD_LENGTH) {
            return "Password must be at least $MIN_PASSWORD_LENGTH characters."
        }
        return null
    }

    /**
     * Validates registration inputs (full name, email, and password).
     * Returns an error message, or null when valid.
     */
    fun validateRegistration(fullName: String, email: String, password: String): String? {
        if (fullName.trim().isEmpty()) return "Full name is required."
        return validateLogin(email, password)
    }
}
