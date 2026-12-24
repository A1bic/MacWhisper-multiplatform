package ru.kovalenko.client.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.ApiClient
import ru.kovalenko.client.data.ApiError
import ru.kovalenko.client.data.JobStatus
import ru.kovalenko.client.data.RecordingDto
import ru.kovalenko.client.data.TranscriptionShortDto
import ru.kovalenko.client.di.AppGraph

data class RecordingDetailState(
    val recording: RecordingDto? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val transcriptions: List<TranscriptionShortDto> = emptyList(),
    val transcriptionsLoading: Boolean = false,
    val submittingTranscription: Boolean = false,
    val formError: String? = null,
    val message: String? = null,
    val pollingIds: Set<String> = emptySet(),
    val deleted: Boolean = false,
)

class RecordingDetailViewModel(
    private val recordingId: String,
    private val api: ApiClient,
) : ViewModel() {
    var state by mutableStateOf(RecordingDetailState())
        private set

    init {
        load()
    }

    fun load() {
        state = state.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val recording = api.listRecordings().items.firstOrNull { it.id == recordingId }
                state = state.copy(recording = recording, loading = false)
                loadTranscriptions()
            } catch (e: ApiError) {
                state = state.copy(loading = false, error = e.message ?: "Ошибка загрузки")
            } catch (e: Exception) {
                state = state.copy(loading = false, error = "Неизвестная ошибка")
            }
        }
    }

    private fun loadTranscriptions() {
        state = state.copy(transcriptionsLoading = true)
        viewModelScope.launch {
            try {
                val list = api.listTranscriptions(recordingId)
                state = state.copy(transcriptions = list, transcriptionsLoading = false)
            } catch (e: ApiError) {
                state = state.copy(transcriptionsLoading = false)
            } catch (e: Exception) {
                state = state.copy(transcriptionsLoading = false)
            }
        }
    }

    fun createTranscription() {
        val engine = AppGraph.settingsStore.load().transcribeEngine
        if (!engine.isComplete()) {
            state = state.copy(formError = "Сначала укажите движок расшифровки в «Настройках»")
            return
        }
        if (state.submittingTranscription) return
        state = state.copy(submittingTranscription = true, formError = null)
        viewModelScope.launch {
            try {
                val t = api.createTranscription(recordingId, engine, language = null)
                state = state.copy(submittingTranscription = false, message = "Расшифровка запущена")
                loadTranscriptions()
                pollTranscription(t.id)
            } catch (e: ApiError) {
                state = state.copy(submittingTranscription = false, formError = e.message ?: "Не удалось запустить")
            } catch (e: Exception) {
                state = state.copy(submittingTranscription = false, formError = "Не удалось запустить")
            }
        }
    }

    fun deleteRecording() {
        viewModelScope.launch {
            try {
                api.deleteRecording(recordingId)
                state = state.copy(deleted = true)
            } catch (e: ApiError) {
                state = state.copy(message = e.message ?: "Не удалось удалить")
            }
        }
    }

    fun renameRecording(title: String) {
        viewModelScope.launch {
            try {
                val updated = api.renameRecording(recordingId, title)
                state = state.copy(recording = updated, message = "Название обновлено")
            } catch (e: ApiError) {
                state = state.copy(message = e.message ?: "Не удалось переименовать")
            }
        }
    }

    fun clearMessage() {
        state = state.copy(message = null)
    }

    fun clearFormError() {
        state = state.copy(formError = null)
    }

    private fun pollTranscription(id: String) {
        if (id in state.pollingIds) return
        state = state.copy(pollingIds = state.pollingIds + id)
        viewModelScope.launch {
            try {
                while (true) {
                    delay(2000)
                    val t = api.getTranscription(id)
                    if (t.status == JobStatus.DONE || t.status == JobStatus.FAILED) {
                        loadTranscriptions()
                        break
                    }
                }
            } catch (e: Exception) {
                println("[ApiClient] pollTranscription interrupted: ${e::class.simpleName}: ${e.message}")
            } finally {
                state = state.copy(pollingIds = state.pollingIds - id)
            }
        }
    }
}
