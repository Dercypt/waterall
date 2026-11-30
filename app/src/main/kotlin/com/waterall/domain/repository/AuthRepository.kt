package com.waterall.domain.repository

import com.waterall.domain.model.AuthResult
import com.waterall.domain.model.AuthUser
import kotlinx.coroutines.flow.StateFlow

/**
 * Contract for user authentication and session state management.
 */
interface AuthRepository {
    val currentUser: StateFlow<AuthUser?>
    fun signIn(email: String, password: String, onResult: (AuthResult) -> Unit)
    fun register(fullName: String, email: String, password: String, onResult: (AuthResult) -> Unit)
    fun signOut()
}
