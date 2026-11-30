package com.waterall.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.waterall.domain.auth.AuthValidator
import com.waterall.domain.model.AuthResult
import com.waterall.domain.model.AuthUser
import com.waterall.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Firebase Authentication implementation of [AuthRepository].
 * Safely handles unavailable Firebase instances in pure JVM unit tests.
 */
class FirebaseAuthRepository(
    private val authProvider: () -> FirebaseAuth? = {
        runCatching { FirebaseAuth.getInstance() }.getOrNull()
    }
) : AuthRepository {

    private val _currentUser = MutableStateFlow(authProvider()?.currentUser?.toAuthUser())
    override val currentUser: StateFlow<AuthUser?> = _currentUser.asStateFlow()

    override fun signIn(email: String, password: String, onResult: (AuthResult) -> Unit) {
        val validationError = AuthValidator.validateLogin(email, password)
        if (validationError != null) {
            onResult(AuthResult.Error(validationError))
            return
        }
        val auth = authProvider()
        if (auth == null) {
            onResult(AuthResult.Error("Authentication service unavailable."))
            return
        }
        auth.signInWithEmailAndPassword(email.trim(), password)
            .addOnSuccessListener { result ->
                val user = result.user?.toAuthUser()
                if (user != null) {
                    _currentUser.value = user
                    onResult(AuthResult.Success(user))
                } else {
                    onResult(AuthResult.Error("Sign in failed. Please try again."))
                }
            }
            .addOnFailureListener { e ->
                onResult(AuthResult.Error(e.localizedMessage ?: "Sign in failed."))
            }
    }

    override fun register(
        fullName: String,
        email: String,
        password: String,
        onResult: (AuthResult) -> Unit
    ) {
        val validationError = AuthValidator.validateRegistration(fullName, email, password)
        if (validationError != null) {
            onResult(AuthResult.Error(validationError))
            return
        }
        val auth = authProvider()
        if (auth == null) {
            onResult(AuthResult.Error("Authentication service unavailable."))
            return
        }
        val trimmedName = fullName.trim()
        auth.createUserWithEmailAndPassword(email.trim(), password)
            .addOnSuccessListener { result ->
                val firebaseUser = result.user
                if (firebaseUser == null) {
                    onResult(AuthResult.Error("Registration failed. Please try again."))
                    return@addOnSuccessListener
                }
                val profileUpdate = UserProfileChangeRequest.Builder()
                    .setDisplayName(trimmedName)
                    .build()
                firebaseUser.updateProfile(profileUpdate).addOnCompleteListener {
                    val user = AuthUser(
                        uid = firebaseUser.uid,
                        fullName = trimmedName,
                        email = firebaseUser.email ?: email.trim()
                    )
                    _currentUser.value = user
                    onResult(AuthResult.Success(user))
                }
            }
            .addOnFailureListener { e ->
                onResult(AuthResult.Error(e.localizedMessage ?: "Registration failed."))
            }
    }

    override fun signOut() {
        authProvider()?.signOut()
        _currentUser.value = null
    }

    private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(
        uid = uid,
        fullName = displayName.orEmpty(),
        email = email.orEmpty()
    )
}
