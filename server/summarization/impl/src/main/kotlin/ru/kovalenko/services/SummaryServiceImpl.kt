package ru.kovalenko.services

import ru.kovalenko.SummaryJob
import ru.kovalenko.SummaryQueue
import ru.kovalenko.TranscriptionProvider
import ru.kovalenko.dto.SummaryKind
import ru.kovalenko.dto.TranscriptionStatus
import ru.kovalenko.operations.DeleteSummary
import ru.kovalenko.operations.GetAllSummaries
import ru.kovalenko.operations.GetSummary
import ru.kovalenko.operations.QueueSummary
import ru.kovalenko.repository.SummaryRepository
import ru.kovalenko.repository.entity.NewSummary
import ru.kovalenko.repository.entity.toDto
import ru.kovalenko.repository.entity.toJooq

class SummaryServiceImpl(
    private val summaries: SummaryRepository,
    private val transcriptions: TranscriptionProvider,
    private val queue: SummaryQueue,
) : SummaryService {
    override suspend fun getAllSummaries(req: GetAllSummaries.Request): GetAllSummaries.Response {
        transcriptions.find(req.transcriptionId, req.userId)
            ?: return GetAllSummaries.Response.NotFound("Transcription not found")
        val entities = summaries.findByTranscriptionId(req.transcriptionId)
        return GetAllSummaries.Response.Success(entities.map { it.toDto() })
    }

    override suspend fun queueSummary(req: QueueSummary.Request): QueueSummary.Response {
        val transcription =
            transcriptions.find(req.transcriptionId, req.userId)
                ?: return QueueSummary.Response.NotFound("Transcription not found")
        val fullText = transcription.fullText
        if (transcription.status != TranscriptionStatus.DONE || fullText == null) {
            return QueueSummary.Response.NotReady("Transcription is not done yet")
        }
        if (req.kind == SummaryKind.CUSTOM && req.prompt.isNullOrBlank()) {
            return QueueSummary.Response.Invalid("Prompt is required for custom summary")
        }

        val entity = summaries.save(NewSummary(req.transcriptionId, req.kind.toJooq(), req.engine.model, req.prompt))
        try {
            queue.publish(SummaryJob(entity.id, req.userId, req.engine))
        } catch (e: Exception) {
            summaries.markFailed(entity.id, "Failed to enqueue summary: ${e.message ?: e::class.simpleName}")
            return QueueSummary.Response.Unavailable("Summary queue is unavailable")
        }
        return QueueSummary.Response.Success(entity.toDto())
    }

    override suspend fun getSummary(req: GetSummary.Request): GetSummary.Response {
        val entity =
            summaries.findById(req.summaryId)
                ?: return GetSummary.Response.NotFound("Summary not found")
        transcriptions.find(entity.transcriptionId, req.userId)
            ?: return GetSummary.Response.NotFound("Summary not found")
        return GetSummary.Response.Success(entity.toDto())
    }

    override suspend fun deleteSummary(req: DeleteSummary.Request): DeleteSummary.Response {
        val entity =
            summaries.findById(req.summaryId)
                ?: return DeleteSummary.Response.NotFound("Summary not found")
        transcriptions.find(entity.transcriptionId, req.userId)
            ?: return DeleteSummary.Response.NotFound("Summary not found")
        summaries.delete(entity.id)
        return DeleteSummary.Response.Success(entity.toDto())
    }
}
