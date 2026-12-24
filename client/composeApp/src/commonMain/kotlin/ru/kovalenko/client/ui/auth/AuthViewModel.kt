package ru.kovalenko.client.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.ApiClient
import ru.kovalenko.client.data.ApiError
import ru.kovalenko.client.data.SettingsStore
import ru.kovalenko.client.data.TokenStore
import ru.kovalenko.client.di.AppGraph

class AuthViewModel(
    private val api: ApiClient,
    private val tokenStore: TokenStore,
    private val settingsStore: SettingsStore,
) : ViewModel() {
    var isRegister by mutableStateOf(false)
        private set

    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var displayName by mutableStateOf("")
    var serverUrl by mutableStateOf(settingsStore.load().serverUrl)

    var loading by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    fun toggleMode() {
        isRegister = !isRegister
        error = null
    }

    fun onEmailChange(value: String) {
        email = value
        error = null
    }

    fun onPasswordChange(value: String) {
        password = value
        error = null
    }

    fun onDisplayNameChange(value: String) {
        displayName = value
        error = null
    }

    fun onServerUrlChange(value: String) {
        serverUrl = value
        settingsStore.save(settingsStore.load().copy(serverUrl = value.trim()))
        error = null
    }

    fun submit() {
        val firstError = validateEmail(email) ?: validatePassword(password)
        if (firstError != null) {
            error = firstError
            return
        }
        if (loading) return
        loading = true
        error = null
        viewModelScope.launch {
            try {
                val tokens =
                    if (isRegister) {
                        api.register(email.trim(), password, displayName.trim().ifBlank { null })
                    } else {
                        api.login(email.trim(), password)
                    }
                tokenStore.save(tokens.accessToken, tokens.refreshToken)
                AppGraph.onLoggedIn()
            } catch (e: ApiError) {
                error = e.message ?: "Не удалось войти"
            } catch (e: Exception) {
                error = "Неизвестная ошибка"
            } finally {
                loading = false
            }
        }
    }

    private fun validateEmail(email: String): String? {
        if (email.isBlank()) return "Введите email"
        if (!email.contains("@") || !email.contains(".")) return "Некорректный email"
        return null
    }

    private fun validatePassword(password: String): String? {
        if (password.isBlank()) return "Введите пароль"
        if (isRegister && password.length < 8) return "Пароль должен быть не короче 8 символов"
        return null
    }
}
