package ru.kovalenko

import kotlinx.coroutines.delay
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.errors.ProviderException
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.TranscriptionRepository
import ru.kovalenko.repository.entity.NewSegment
import ru.kovalenko.transcription.jooq.enums.JobStatus
import ru.kovalenko.whisper.WhisperClient
import ru.kovalenko.whisper.models.WhisperResponse
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToLong

data class TranscriptionJob(
    val transcriptionId: TranscriptionId,
    val recordingId: RecordingId,
    val userId: UserId,
    val engine: EngineDto,
    val language: String?,
)

class TranscriptionWorker(
    private val repository: TranscriptionRepository,
    private val audioProvider: RecordingProvider,
    private val whisperClient: WhisperClient,
    private val retry: RetryPolicy = RetryPolicy(),
) {
    suspend fun process(job: TranscriptionJob) {
        val transcription = repository.findById(job.transcriptionId) ?: return
        if (transcription.status != JobStatus.queued) return

        try {
            repository.markProcessing(job.transcriptionId)

            val recording =
                audioProvider.find(job.recordingId, job.userId)
                    ?: error("Запись не найдена")
            val bytes = audioProvider.openAudio(job.recordingId, job.userId).use { it.readBytes() }

            val result = transcribeWithRetry(job, recording.originalFileName ?: "audio.m4a", recording.mimeType, bytes)

            repository.markDone(
                id = job.transcriptionId,
                fullText = result.text.trim(),
                segments =
                    result.segments.map {
                        NewSegment(
                            startMs = (it.start * 1000).roundToLong(),
                            endMs = (it.end * 1000).roundToLong(),
                            text = it.text.trim(),
                        )
                    },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            repository.markFailed(job.transcriptionId, e.message ?: e::class.simpleName ?: "Неизвестная ошибка")
        }
    }

    private suspend fun transcribeWithRetry(
        job: TranscriptionJob,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): WhisperResponse {
        var attempt = 0
        while (true) {
            try {
                return whisperClient.transcribe(
                    engine = job.engine,
                    audio = bytes,
                    fileName = fileName,
                    mimeType = mimeType,
                    language = job.language,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderException.Retryable) {
                attempt++
                if (attempt >= retry.maxAttempts) throw e
                delay(retry.backoffMillis(attempt))
            }
        }
    }
}
