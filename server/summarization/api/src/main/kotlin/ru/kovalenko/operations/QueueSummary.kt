package ru.kovalenko.operations

import kotlinx.serialization.Serializable
import ru.kovalenko.dto.ChatEngineDto
import ru.kovalenko.dto.SummaryDto
import ru.kovalenko.dto.SummaryKind
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

@Serializable
data class CreateSummaryRequest(
    val kind: SummaryKind = SummaryKind.SHORT,
    val engine: ChatEngineDto,
    val prompt: String? = null,
)

class QueueSummary private constructor() {
    data class Request(
        val userId: UserId,
        val transcriptionId: TranscriptionId,
        val kind: SummaryKind,
        val engine: ChatEngineDto,
        val prompt: String?,
    )

    sealed interface Response {
        data class Success(
            val dto: SummaryDto,
        ) : Response

        data class NotFound(
            val message: String,
        ) : Response

        data class NotReady(
            val message: String,
        ) : Response

        data class Invalid(
            val message: String,
        ) : Response

        data class Unavailable(
            val message: String,
        ) : Response
    }
}
