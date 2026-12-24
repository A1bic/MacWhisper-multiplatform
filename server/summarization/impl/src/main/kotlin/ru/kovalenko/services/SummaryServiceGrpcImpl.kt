package ru.kovalenko.services

import ru.kovalenko.TranscriptionClient
import ru.kovalenko.TranscriptionProvider
import ru.kovalenko.chat.ChatClient
import ru.kovalenko.dto.SummaryKind
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.dto.TranscriptionStatus
import ru.kovalenko.helpers.toInstant
import ru.kovalenko.operations.DeleteSummary
import ru.kovalenko.operations.GetAllSummaries
import ru.kovalenko.operations.GetSummary
import ru.kovalenko.operations.QueueSummary
import ru.kovalenko.repository.SummaryRepository
import ru.kovalenko.repository.entity.NewSummary
import ru.kovalenko.repository.entity.toDto
import ru.kovalenko.repository.entity.toJooq
import ru.kovalenko.transcription.v1.getTranscriptionRequest
import kotlin.uuid.Uuid

class SummaryServiceGrpcImpl(
    private val summaries: SummaryRepository,
    private val transcriptionClient: TranscriptionClient,
//                             private val transcriptions: TranscriptionProvider,
    private val chatClient: ChatClient,
) : SummaryService {
    override suspend fun getAllSummaries(req: GetAllSummaries.Request): GetAllSummaries.Response {
        val transcription =
            transcriptionClient.findTranscription(req.transcriptionId, req.userId)
                ?: return GetAllSummaries.Response.NotFound("Transcription not found")

        val entities = summaries.findByTranscriptionId(req.transcriptionId)
        return GetAllSummaries.Response.Success(entities.map { it.toDto() })
    }

    override suspend fun queueSummary(req: QueueSummary.Request): QueueSummary.Response {
        val response =
            transcriptionClient.findTranscription(req.transcriptionId, req.userId)
                ?: return QueueSummary.Response.NotFound("Transcription not found")
        val transcription =
            TranscriptionDto(
                id = Uuid.parse(response.id),
                recordingId = Uuid.parse(response.recordingId),
                status = TranscriptionStatus.valueOf(response.status.name),
                model = response.model,
                language = response.language,
                fullText = response.fullText,
                errorMessage = response.errorMessage,
                attempts = response.attempts,
                createdAt = response.createdAt.toInstant(),
                startedAt = response.startedAt.toInstant(),
                finishedAt = response.finishedAt.toInstant(),
            )

        val fullText = transcription.fullText

        if (transcription.status != TranscriptionStatus.DONE || fullText == null) {
            return QueueSummary.Response.NotReady("Transcription is not done yet")
        }
        if (req.kind == SummaryKind.CUSTOM && req.prompt.isNullOrBlank()) {
            return QueueSummary.Response.Invalid("Prompt is required for custom summary")
        }

        val entity = summaries.save(NewSummary(req.transcriptionId, req.kind.toJooq(), req.engine.model, req.prompt))
        try {
            val content = chatClient.complete(req.engine, systemPrompt(req.kind, req.prompt), fullText)
            summaries.markDone(entity.id, content.trim())
        } catch (e: Exception) {
            summaries.markFailed(entity.id, e.message ?: e::class.simpleName ?: "Неизвестная ошибка")
        }
        val result =
            summaries.findById(entity.id)
                ?: return QueueSummary.Response.NotFound("Summary not found")
        return QueueSummary.Response.Success(result.toDto())
    }

    override suspend fun getSummary(req: GetSummary.Request): GetSummary.Response {
        TODO("Not yet implemented")
    }

    override suspend fun deleteSummary(req: DeleteSummary.Request): DeleteSummary.Response {
        TODO("Not yet implemented")
    }

    private fun systemPrompt(
        kind: SummaryKind,
        custom: String?,
    ): String =
        when (kind) {
            SummaryKind.SHORT -> "You are a helpful assistant. Summarize the text concisely."
            SummaryKind.DETAILED -> "You are a helpful assistant. Write a detailed summary of the text."
            SummaryKind.ACTION_ITEMS -> "You are a helpful assistant. Extract action items from the text."
            SummaryKind.CUSTOM -> custom ?: "You are a helpful assistant. Summarize the text."
        }
}
