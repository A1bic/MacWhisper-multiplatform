package ru.kovalenko.client.ui.chat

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
import ru.kovalenko.client.data.SummaryDto
import ru.kovalenko.client.data.SummaryKind
import ru.kovalenko.client.di.AppGraph

data class ChatState(
    val summaries: List<SummaryDto> = emptyList(),
    val summariesLoading: Boolean = false,
    val loading: Boolean = false,
    val hasDone: Boolean = false,
    val submittingSummary: Boolean = false,
    val formError: String? = null,
    val recordingTitle: String? = null,
)

class ChatViewModel(
    private val recordingId: String,
    private val api: ApiClient,
) : ViewModel() {
    var state by mutableStateOf(ChatState())
        private set

    private var doneTranscriptionId: String? = null

    fun load() {
        state = state.copy(loading = true, formError = null)
        viewModelScope.launch {
            try {
                val title = api.listRecordings().items.firstOrNull { it.id == recordingId }?.title
                val transcriptions = api.listTranscriptions(recordingId)
                val done = transcriptions.firstOrNull { it.status == JobStatus.DONE }
                doneTranscriptionId = done?.id
                state = state.copy(recordingTitle = title, hasDone = done != null, loading = false)
                if (done != null) loadSummaries(done.id)
            } catch (e: ApiError) {
                state = state.copy(loading = false, formError = e.message ?: "Ошибка загрузки")
            } catch (e: Exception) {
                state = state.copy(loading = false, formError = "Неизвестная ошибка")
            }
        }
    }

    private fun loadSummaries(transcriptionId: String) {
        state = state.copy(summariesLoading = true)
        viewModelScope.launch {
            try {
                val list = api.listSummaries(transcriptionId)
                state = state.copy(summaries = list, summariesLoading = false)
            } catch (e: ApiError) {
                state = state.copy(summariesLoading = false)
            } catch (e: Exception) {
                state = state.copy(summariesLoading = false)
            }
        }
    }

    fun createSummary(kind: SummaryKind, prompt: String?) {
        val chatEngine = AppGraph.settingsStore.load().chatEngine
        if (!chatEngine.isComplete()) {
            state = state.copy(formError = "Сначала укажите движок чата в «Настройках»")
            return
        }
        val targetId = doneTranscriptionId
        if (targetId == null) {
            state = state.copy(formError = "Сначала нужна готовая расшифровка")
            return
        }
        if (state.submittingSummary) return
        state = state.copy(submittingSummary = true, formError = null)
        viewModelScope.launch {
            try {
                val s = api.createSummary(targetId, kind, chatEngine, prompt)
                state = state.copy(submittingSummary = false)
                loadSummaries(targetId)
                pollSummary(s.id, targetId)
            } catch (e: ApiError) {
                state = state.copy(submittingSummary = false, formError = e.message ?: "Не удалось создать")
            } catch (e: Exception) {
                state = state.copy(submittingSummary = false, formError = "Не удалось создать")
            }
        }
    }

    private fun pollSummary(summaryId: String, transcriptionId: String) {
        viewModelScope.launch {
            try {
                while (true) {
                    delay(2000)
                    val s = api.getSummary(summaryId)
                    if (s.status == JobStatus.DONE || s.status == JobStatus.FAILED) {
                        loadSummaries(transcriptionId)
                        break
                    }
                }
            } catch (e: Exception) {
                println("[ApiClient] pollSummary interrupted: ${e::class.simpleName}: ${e.message}")
            }
        }
    }

    fun clearFormError() {
        state = state.copy(formError = null)
    }
}
