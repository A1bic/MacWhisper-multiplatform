package ru.kovalenko.client.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.ApiClient
import ru.kovalenko.client.data.ApiError
import ru.kovalenko.client.data.AppSettings
import ru.kovalenko.client.data.SettingsStore
import ru.kovalenko.client.data.TokenStore
import ru.kovalenko.client.data.UserDto
import ru.kovalenko.client.di.AppGraph

data class SettingsState(
    val settings: AppSettings = AppSettings(),
    val profile: UserDto? = null,
    val loadingProfile: Boolean = false,
    val message: String? = null,
)

class SettingsViewModel(
    private val api: ApiClient,
    private val settingsStore: SettingsStore,
    private val tokenStore: TokenStore,
) : ViewModel() {
    var state by mutableStateOf(SettingsState(settings = settingsStore.load()))
        private set

    init {
        loadProfile()
    }

    private fun loadProfile() {
        state = state.copy(loadingProfile = true)
        viewModelScope.launch {
            try {
                state = state.copy(profile = api.me(), loadingProfile = false)
            } catch (e: ApiError) {
                state = state.copy(loadingProfile = false)
            } catch (e: Exception) {
                state = state.copy(loadingProfile = false)
            }
        }
    }

    fun onServerUrlChange(value: String) {
        state = state.copy(settings = state.settings.copy(serverUrl = value))
    }

    fun onTranscribeBaseUrlChange(value: String) {
        state = state.copy(settings = state.settings.copy(transcribeEngine = state.settings.transcribeEngine.copy(baseUrl = value)))
    }

    fun onTranscribeApiKeyChange(value: String) {
        state = state.copy(settings = state.settings.copy(transcribeEngine = state.settings.transcribeEngine.copy(apiKey = value)))
    }

    fun onTranscribeModelChange(value: String) {
        state = state.copy(settings = state.settings.copy(transcribeEngine = state.settings.transcribeEngine.copy(model = value)))
    }

    fun onChatBaseUrlChange(value: String) {
        state = state.copy(settings = state.settings.copy(chatEngine = state.settings.chatEngine.copy(baseUrl = value)))
    }

    fun onChatApiKeyChange(value: String) {
        state = state.copy(settings = state.settings.copy(chatEngine = state.settings.chatEngine.copy(apiKey = value)))
    }

    fun onChatModelChange(value: String) {
        state = state.copy(settings = state.settings.copy(chatEngine = state.settings.chatEngine.copy(model = value)))
    }

    fun save() {
        settingsStore.save(state.settings)
        state = state.copy(message = "Настройки сохранены")
    }

    fun logout() {
        viewModelScope.launch {
            runCatching { api.logout() }
            tokenStore.clear()
            AppGraph.onLoggedOut()
        }
    }

    fun clearMessage() {
        state = state.copy(message = null)
    }
}
