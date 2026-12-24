package ru.kovalenko.operations

import kotlinx.serialization.Serializable
import ru.kovalenko.dto.RecordingDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId

@Serializable
data class RenameRecordingRequest(
    val title: String,
)

class RenameRecording private constructor() {
    data class Request(
        val userId: UserId,
        val recordingId: RecordingId,
        val title: String,
    )

    sealed interface Response {
        data class Success(
            val recording: RecordingDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response
    }
}
