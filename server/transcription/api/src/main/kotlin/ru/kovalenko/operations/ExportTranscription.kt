package ru.kovalenko.operations

import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

enum class ExportFormat {
    TXT,
    SRT,
    VTT,
}

class ExportTranscription private constructor() {
    data class Request(
        val userId: UserId,
        val transcriptionId: TranscriptionId,
        val format: ExportFormat,
    )

    sealed interface Response {
        data class Success(
            val fileName: String,
            val content: String,
        ) : Response

        data class NotReady(
            val message: String,
        ) : Response

        data class Failure(
            val message: String,
        ) : Response
    }
}
