package ru.kovalenko.client.ui.recordings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.kovalenko.client.data.ApiClient
import ru.kovalenko.client.data.ApiError
import ru.kovalenko.client.data.PickedFile
import ru.kovalenko.client.data.RecordingDto

data class RecordingsState(
    val items: List<RecordingDto> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val nextCursor: String? = null,
    val loadingMore: Boolean = false,
    val uploading: Boolean = false,
    val deletingId: String? = null,
    val message: String? = null,
)

class RecordingsViewModel(private val api: ApiClient) : ViewModel() {
    var state by mutableStateOf(RecordingsState())
        private set

    private var searchJob: Job? = null

    fun refresh() {
        state = state.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val page = api.listRecordings(q = state.query.trim().ifBlank { null })
                state = state.copy(items = page.items, nextCursor = page.nextCursor, loading = false)
            } catch (e: ApiError) {
                state = state.copy(loading = false, error = e.message ?: "Ошибка загрузки")
            } catch (e: Exception) {
                state = state.copy(loading = false, error = "Неизвестная ошибка")
            }
        }
    }

    fun onQueryChange(value: String) {
        state = state.copy(query = value)
        searchJob?.cancel()
        searchJob =
            viewModelScope.launch {
                delay(400)
                refresh()
            }
    }

    fun loadMore() {
        val cursor = state.nextCursor ?: return
        if (state.loadingMore || state.loading) return
        state = state.copy(loadingMore = true)
        viewModelScope.launch {
            try {
                val page = api.listRecordings(cursor = cursor, q = state.query.trim().ifBlank { null })
                state =
                    state.copy(
                        items = state.items + page.items,
                        nextCursor = page.nextCursor,
                        loadingMore = false,
                    )
            } catch (e: ApiError) {
                state = state.copy(loadingMore = false)
            } catch (e: Exception) {
                state = state.copy(loadingMore = false)
            }
        }
    }

    fun upload(file: PickedFile) {
        if (state.uploading) return
        state = state.copy(uploading = true, message = null)
        viewModelScope.launch {
            try {
                api.uploadRecording(file.name.substringBeforeLast('.').ifBlank { file.name }, file)
                state = state.copy(uploading = false, message = "Запись загружена")
                refresh()
            } catch (e: ApiError) {
                state = state.copy(uploading = false, message = e.message ?: "Не удалось загрузить")
            } catch (e: Exception) {
                state = state.copy(uploading = false, message = "Не удалось загрузить")
            }
        }
    }

    fun delete(recording: RecordingDto) {
        if (state.deletingId != null) return
        state = state.copy(deletingId = recording.id)
        viewModelScope.launch {
            try {
                api.deleteRecording(recording.id)
                state = state.copy(deletingId = null, message = "Запись удалена")
                refresh()
            } catch (e: ApiError) {
                state = state.copy(deletingId = null, message = e.message ?: "Не удалось удалить")
            } catch (e: Exception) {
                state = state.copy(deletingId = null, message = "Не удалось удалить")
            }
        }
    }

    fun clearMessage() {
        state = state.copy(message = null)
    }
}
