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
import ru.kovalenko.client.data.TranscriptionDto
import ru.kovalenko.client.data.exportTextFile
import ru.kovalenko.client.di.AppGraph

data class TranscriptionDetailState(
    val transcription: TranscriptionDto? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val editing: Boolean = false,
    val editText: String = "",
    val saving: Boolean = false,
    val retrying: Boolean = false,
    val exporting: Boolean = false,
    val message: String? = null,
    val deleted: Boolean = false,
)

class TranscriptionDetailViewModel(
    private val transcriptionId: String,
    private val api: ApiClient,
) : ViewModel() {
    var state by mutableStateOf(TranscriptionDetailState())
        private set

    init {
        load()
    }

    fun load() {
        state = state.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val t = api.getTranscription(transcriptionId)
                state = state.copy(transcription = t, loading = false)
                if (t.status == JobStatus.QUEUED || t.status == JobStatus.PROCESSING) {
                    poll()
                }
            } catch (e: ApiError) {
                state = state.copy(loading = false, error = e.message ?: "Ошибка загрузки")
            } catch (e: Exception) {
                state = state.copy(loading = false, error = "Неизвестная ошибка")
            }
        }
    }

    private fun poll() {
        viewModelScope.launch {
            try {
                while (true) {
                    delay(2000)
                    val t = api.getTranscription(transcriptionId)
                    state = state.copy(transcription = t)
                    if (t.status == JobStatus.DONE || t.status == JobStatus.FAILED) break
                }
            } catch (e: Exception) {
                println("[ApiClient] poll interrupted: ${e::class.simpleName}: ${e.message}")
            }
        }
    }

    fun startEdit() {
        val text = state.transcription?.fullText.orEmpty()
        state = state.copy(editing = true, editText = text)
    }

    fun cancelEdit() {
        state = state.copy(editing = false, editText = "")
    }

    fun onEditTextChange(value: String) {
        state = state.copy(editText = value)
    }

    fun saveEdit() {
        if (state.saving) return
        state = state.copy(saving = true)
        viewModelScope.launch {
            try {
                val updated = api.editTranscription(transcriptionId, state.editText)
                state = state.copy(transcription = updated, editing = false, saving = false, message = "Текст сохранён")
            } catch (e: ApiError) {
                state = state.copy(saving = false, message = e.message ?: "Не удалось сохранить")
            } catch (e: Exception) {
                state = state.copy(saving = false, message = "Не удалось сохранить")
            }
        }
    }

    fun retry() {
        if (state.retrying) return
        val engine = AppGraph.settingsStore.load().transcribeEngine
        if (!engine.isComplete()) {
            state = state.copy(message = "Укажите движок в «Настройках»")
            return
        }
        state = state.copy(retrying = true)
        viewModelScope.launch {
            try {
                val t = api.retryTranscription(transcriptionId, engine)
                state = state.copy(transcription = t, retrying = false, message = "Повторный запуск")
                poll()
            } catch (e: ApiError) {
                state = state.copy(retrying = false, message = e.message ?: "Не удалось повторить")
            } catch (e: Exception) {
                state = state.copy(retrying = false, message = "Не удалось повторить")
            }
        }
    }

    fun export() {
        if (state.exporting) return
        state = state.copy(exporting = true)
        viewModelScope.launch {
            try {
                val text = api.exportTranscriptionText(transcriptionId)
                exportTextFile("transcription_${transcriptionId.take(8)}.txt", text) { ok ->
                    state =
                        state.copy(
                            exporting = false,
                            message = if (ok) "Файл сохранён" else null,
                        )
                }
            } catch (e: ApiError) {
                state = state.copy(exporting = false, message = e.message ?: "Не удалось экспортировать")
            } catch (e: Exception) {
                state = state.copy(exporting = false, message = "Не удалось экспортировать")
            }
        }
    }

    fun delete() {
        viewModelScope.launch {
            try {
                api.deleteTranscription(transcriptionId)
                state = state.copy(deleted = true)
            } catch (e: ApiError) {
                state = state.copy(message = e.message ?: "Не удалось удалить")
            } catch (e: Exception) {
                state = state.copy(message = "Не удалось удалить")
            }
        }
    }

    fun clearMessage() {
        state = state.copy(message = null)
    }
}
