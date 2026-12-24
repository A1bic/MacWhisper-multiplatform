package ru.kovalenko.client.ui.transcriptions

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.ApiClient
import ru.kovalenko.client.data.ApiError
import ru.kovalenko.client.data.TranscriptionShortDto

data class TranscriptionItem(
    val recordingId: String,
    val recordingTitle: String,
    val transcription: TranscriptionShortDto,
)

data class TranscriptionsState(
    val items: List<TranscriptionItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class TranscriptionsViewModel(private val api: ApiClient) : ViewModel() {
    var state by mutableStateOf(TranscriptionsState())
        private set

    fun load() {
        state = state.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val items = mutableListOf<TranscriptionItem>()
                var cursor: String? = null
                do {
                    val page = api.listRecordings(cursor = cursor)
                    for (rec in page.items) {
                        val transcriptions = api.listTranscriptions(rec.id)
                        items += transcriptions.map { TranscriptionItem(rec.id, rec.title, it) }
                    }
                    cursor = page.nextCursor
                } while (cursor != null)
                state = state.copy(items = items, loading = false)
            } catch (e: ApiError) {
                state = state.copy(loading = false, error = e.message ?: "Ошибка загрузки")
            } catch (e: Exception) {
                state = state.copy(loading = false, error = "Неизвестная ошибка")
            }
        }
    }
}
