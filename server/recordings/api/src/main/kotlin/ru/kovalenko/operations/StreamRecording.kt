package ru.kovalenko.operations

import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId
import java.io.InputStream

class StreamRecording private constructor() {
    data class Request(
        val userId: UserId,
        val recordingId: RecordingId,
    )

    sealed interface Response {
        data class Success(
            val stream: InputStream,
            val mimeType: String,
            val filename: String,
            val sizeBytes: Long,
        ) : Response

        data class NotFound(
            val error: String,
        ) : Response
    }
}
