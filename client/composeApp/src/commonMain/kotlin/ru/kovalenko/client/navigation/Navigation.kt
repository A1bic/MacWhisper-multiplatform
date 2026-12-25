package ru.kovalenko.client.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed interface Screen {
    data object Recordings : Screen

    data object Transcriptions : Screen

    data object Chats : Screen

    data object Settings : Screen

    data object Donate : Screen

    data object Record : Screen

    data class RecordingDetail(
        val recordingId: String,
    ) : Screen

    data class Chat(
        val recordingId: String,
    ) : Screen

    data class TranscriptionDetail(
        val recordingId: String,
        val transcriptionId: String,
    ) : Screen
}

class Navigator {
    var stack by mutableStateOf(listOf<Screen>(Screen.Recordings))
        private set

    val current: Screen get() = stack.last()

    fun open(screen: Screen) {
        stack = stack + screen
    }

    fun back() {
        if (stack.size > 1) stack = stack.dropLast(1)
    }

    fun switchTop(screen: Screen) {
        stack = listOf(screen)
    }
}
