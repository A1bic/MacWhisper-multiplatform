package ru.kovalenko.client.ui.chats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.ApiClient
import ru.kovalenko.client.data.ApiError
import ru.kovalenko.client.data.JobStatus
import ru.kovalenko.client.data.SummaryDto

data class SummaryItem(
    val recordingId: String,
    val recordingTitle: String,
    val transcriptionId: String,
    val summary: SummaryDto,
)

data class ChatsState(
    val items: List<SummaryItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class ChatsViewModel(private val api: ApiClient) : ViewModel() {
    var state by mutableStateOf(ChatsState())
        private set

    fun load() {
        state = state.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val items = mutableListOf<SummaryItem>()
                var cursor: String? = null
                do {
                    val page = api.listRecordings(cursor = cursor)
                    for (rec in page.items) {
                        val transcriptions = api.listTranscriptions(rec.id)
                        for (t in transcriptions) {
                            if (t.status == JobStatus.DONE) {
                                val summaries = api.listSummaries(t.id)
                                items += summaries.map { SummaryItem(rec.id, rec.title, t.id, it) }
                            }
                        }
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
