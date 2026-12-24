package ru.kovalenko.operations

import ru.kovalenko.dto.DownloadLinkDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId

class DownloadRecording private constructor() {
    data class Request(
        val userId: UserId,
        val recordingId: RecordingId,
    )

    sealed interface Response {
        data class Success(
            val response: DownloadLinkDto,
        ) : Response

        data class NotFound(
            val error: String,
        ) : Response
    }
}
