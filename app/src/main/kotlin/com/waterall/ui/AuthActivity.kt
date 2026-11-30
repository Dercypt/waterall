package com.waterall.ui

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.waterall.R
import com.waterall.data.FirebaseAuthRepository
import com.waterall.databinding.ActivityAuthBinding
import com.waterall.domain.model.AuthResult
import com.waterall.domain.repository.AuthRepository

/**
 * Authentication screen handling Firebase Email/Password sign-in and registration.
 */
class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding
    private val authRepository: AuthRepository by lazy { FirebaseAuthRepository() }
    private var isRegisterMode = false
    private var isPasswordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = UserPreferences(this)
        AppCompatDelegate.setDefaultNightMode(
            if (prefs.isDarkMode) AppCompatDelegate.MODE_NIGHT_YES
            else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)

        if (authRepository.currentUser.value != null) {
            navigateToMain()
            return
        }

        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupModeSwitcher()
        setupPasswordToggle()
        setupSubmit()
        binding.tvBrandTag.bindDarkModeToggle(prefs)
        applyModeUi()
    }

    private fun setupModeSwitcher() {
        binding.btnModeSignIn.setOnClickListener {
            if (isRegisterMode) {
                isRegisterMode = false
                clearError()
                applyModeUi()
            }
        }
        binding.btnModeRegister.setOnClickListener {
            if (!isRegisterMode) {
                isRegisterMode = true
                clearError()
                applyModeUi()
            }
        }
    }

    private fun setupPasswordToggle() {
        binding.btnTogglePassword.setOnClickListener {
            isPasswordVisible = !isPasswordVisible
            val selection = binding.etPassword.selectionEnd
            binding.etPassword.transformationMethod = if (isPasswordVisible) {
                HideReturnsTransformationMethod.getInstance()
            } else {
                PasswordTransformationMethod.getInstance()
            }
            if (selection >= 0) {
                binding.etPassword.setSelection(selection)
            }
            binding.btnTogglePassword.setImageResource(
                if (isPasswordVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility
            )
            binding.btnTogglePassword.contentDescription = getString(
                if (isPasswordVisible) R.string.auth_hide_password else R.string.auth_show_password
            )
        }
    }

    private fun setupSubmit() {
        binding.btnAuthSubmit.setOnClickListener { submitAuth() }
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitAuth()
                true
            } else {
                false
            }
        }
    }

    private fun applyModeUi() {
        val activeText = getColor(R.color.auth_tab_active_text)
        val inactiveText = getColor(R.color.ink_soft)

        listOf(
            binding.btnModeSignIn to !isRegisterMode,
            binding.btnModeRegister to isRegisterMode
        ).forEach { (button, selected) ->
            button.backgroundTintList = null
            button.setBackgroundResource(
                if (selected) R.drawable.bg_auth_tab_active else R.drawable.bg_pill_inactive
            )
            button.setTextColor(if (selected) activeText else inactiveText)
            button.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }

        binding.groupFullName.visibility = if (isRegisterMode) View.VISIBLE else View.GONE
    }

    private fun submitAuth() {
        clearError()
        val email = binding.etEmail.text?.toString().orEmpty()
        val password = binding.etPassword.text?.toString().orEmpty()
        setLoading(true)

        val callback: (AuthResult) -> Unit = { result ->
            setLoading(false)
            when (result) {
                is AuthResult.Success -> navigateToMain()
                is AuthResult.Error -> showError(result.message)
            }
        }

        if (isRegisterMode) {
            val fullName = binding.etFullName.text?.toString().orEmpty()
            authRepository.register(fullName, email, password, callback)
        } else {
            authRepository.signIn(email, password, callback)
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.btnAuthSubmit.isEnabled = !loading
        binding.btnModeSignIn.isEnabled = !loading
        binding.btnModeRegister.isEnabled = !loading
        if (loading) {
            binding.btnAuthSubmit.setText(R.string.auth_loading)
        } else {
            binding.btnAuthSubmit.setText(R.string.auth_submit)
        }
    }

    private fun showError(message: String) {
        binding.tvAuthError.text = message
        binding.tvAuthError.visibility = View.VISIBLE
    }

    private fun clearError() {
        binding.tvAuthError.text = ""
        binding.tvAuthError.visibility = View.GONE
    }

    private fun navigateToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
