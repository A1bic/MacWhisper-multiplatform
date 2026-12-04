package ru.kovalenko.services

import ru.kovalenko.RecordingProvider
import ru.kovalenko.TranscriptionJob
import ru.kovalenko.TranscriptionQueue
import ru.kovalenko.operations.DeleteTranscription
import ru.kovalenko.operations.EditTranscription
import ru.kovalenko.operations.ExportFormat
import ru.kovalenko.operations.ExportTranscription
import ru.kovalenko.operations.GetAllTranscriptions
import ru.kovalenko.operations.GetSegments
import ru.kovalenko.operations.GetTranscription
import ru.kovalenko.operations.QueueTranscription
import ru.kovalenko.operations.RetryTranscription
import ru.kovalenko.repository.TranscriptionRepository
import ru.kovalenko.repository.entity.NewTranscription
import ru.kovalenko.repository.entity.SegmentEntity
import ru.kovalenko.repository.entity.toDto
import ru.kovalenko.repository.entity.toShortDto
import ru.kovalenko.transcription.jooq.enums.JobStatus

class TranscriptionServiceImpl(
    private val transcriptions: TranscriptionRepository,
    private val recordings: RecordingProvider,
    private val queue: TranscriptionQueue,
) : TranscriptionService {
    override suspend fun queueTranscription(req: QueueTranscription.Request): QueueTranscription.Response {
        recordings.find(req.recordingId, req.userId)
            ?: return QueueTranscription.Response.Failure("Recording not found")

        val entity = transcriptions.save(NewTranscription(req.recordingId, req.engine.model, req.language))
        try {
            queue.publish(TranscriptionJob(entity.id, req.recordingId, req.userId, req.engine, req.language))
        } catch (e: Exception) {
            transcriptions.markFailed(entity.id, "Failed to enqueue transcription: ${e.message ?: e::class.simpleName}")
            return QueueTranscription.Response.Unavailable("Transcription queue is unavailable")
        }
        return QueueTranscription.Response.Success(entity.toDto())
    }

    override suspend fun getTranscription(req: GetTranscription.Request): GetTranscription.Response {
        val entity =
            transcriptions.findById(req.transcriptionId)
                ?: return GetTranscription.Response.NotFound("Transcription not found")
        recordings.find(entity.recordingId, req.userId)
            ?: return GetTranscription.Response.NotFound("Transcription not found")
        return GetTranscription.Response.Success(entity.toDto())
    }

    override suspend fun getAllTranscriptions(req: GetAllTranscriptions.Request): GetAllTranscriptions.Response {
        recordings.find(req.recordingId, req.userId)
            ?: return GetAllTranscriptions.Response.Failure("Recording not found")
        val entities = transcriptions.findByRecordingId(req.recordingId)
        return GetAllTranscriptions.Response.Success(entities.map { it.toShortDto() })
    }

    override suspend fun getSegments(req: GetSegments.Request): GetSegments.Response {
        val entity =
            transcriptions.findById(req.transcriptionId)
                ?: return GetSegments.Response.NotFound("Transcription not found")
        recordings.find(entity.recordingId, req.userId)
            ?: return GetSegments.Response.NotFound("Transcription not found")
        if (entity.status != JobStatus.done) {
            return GetSegments.Response.NotReady("Transcription is not done yet")
        }
        val segments = transcriptions.findSegments(entity.id)
        return GetSegments.Response.Success(segments.map { it.toDto() })
    }

    override suspend fun exportTranscription(req: ExportTranscription.Request): ExportTranscription.Response {
        val entity =
            transcriptions.findById(req.transcriptionId)
                ?: return ExportTranscription.Response.Failure("Transcription not found")
        recordings.find(entity.recordingId, req.userId)
            ?: return ExportTranscription.Response.Failure("Transcription not found")
        if (entity.status != JobStatus.done || entity.fullText == null) {
            return ExportTranscription.Response.NotReady("Transcription is not done yet")
        }
        val content =
            when (req.format) {
                ExportFormat.TXT -> entity.fullText
                ExportFormat.SRT -> toSrt(transcriptions.findSegments(entity.id))
                ExportFormat.VTT -> toVtt(transcriptions.findSegments(entity.id))
            }
        val extension = req.format.name.lowercase()
        return ExportTranscription.Response.Success("transcription-${entity.id.value}.$extension", content)
    }

    override suspend fun editTranscription(req: EditTranscription.Request): EditTranscription.Response {
        val transcription =
            transcriptions.findById(req.transcriptionId)
                ?: return EditTranscription.Response.NotFound("Transcription not found")
        recordings.find(transcription.recordingId, req.userId)
            ?: return EditTranscription.Response.NotFound("Transcription not found")
        if (transcription.status != JobStatus.done) {
            return EditTranscription.Response.NotReady("Transcription is not done yet")
        }
        transcriptions.updateFullText(transcription.id, req.fullText)
        return EditTranscription.Response.Success(transcription.copy(fullText = req.fullText).toDto())
    }

    override suspend fun deleteTranscription(req: DeleteTranscription.Request): DeleteTranscription.Response {
        val transcription =
            transcriptions.findById(req.transcriptionId)
                ?: return DeleteTranscription.Response.NotFound("Transcription not found")
        recordings.find(transcription.recordingId, req.userId)
            ?: return DeleteTranscription.Response.NotFound("Transcription not found")
        transcriptions.delete(transcription.id)
        return DeleteTranscription.Response.Success
    }

    override suspend fun retryTranscription(req: RetryTranscription.Request): RetryTranscription.Response {
        val transcription =
            transcriptions.findById(req.transcriptionId)
                ?: return RetryTranscription.Response.NotFound("Transcription not found")
        recordings.find(transcription.recordingId, req.userId)
            ?: return RetryTranscription.Response.NotFound("Transcription not found")

        val requeued =
            transcriptions.requeue(transcription.id, req.engine.model)
                ?: return RetryTranscription.Response.Conflict("Only failed transcription can be retried")

        try {
            queue.publish(TranscriptionJob(requeued.id, requeued.recordingId, req.userId, req.engine, requeued.language))
        } catch (e: Exception) {
            transcriptions.markFailed(requeued.id, "Failed to enqueue transcription: ${e.message ?: e::class.simpleName}")
            return RetryTranscription.Response.Unavailable("Transcription queue is unavailable")
        }
        return RetryTranscription.Response.Success(requeued.toDto())
    }

    private fun toSrt(segments: List<SegmentEntity>): String =
        segments
            .mapIndexed { index, s ->
                val start = formatSrtTime(s.startMs)
                val end = formatSrtTime(s.endMs)
                "${index + 1}\n$start --> $end\n${s.text}\n"
            }.joinToString("\n")

    private fun toVtt(segments: List<SegmentEntity>): String =
        buildString {
            appendLine("WEBVTT")
            appendLine()
            segments.forEach { s ->
                appendLine("${formatVttTime(s.startMs)} --> ${formatVttTime(s.endMs)}")
                appendLine(s.text)
                appendLine()
            }
        }

    private fun formatSrtTime(ms: Long): String {
        val hours = ms / 3_600_000
        val minutes = (ms % 3_600_000) / 60_000
        val seconds = (ms % 60_000) / 1_000
        val millis = ms % 1_000
        return "%02d:%02d:%02d,%03d".format(hours, minutes, seconds, millis)
    }

    private fun formatVttTime(ms: Long): String {
        val hours = ms / 3_600_000
        val minutes = (ms % 3_600_000) / 60_000
        val seconds = (ms % 60_000) / 1_000
        val millis = ms % 1_000
        return "%02d:%02d:%02d.%03d".format(hours, minutes, seconds, millis)
    }
}
