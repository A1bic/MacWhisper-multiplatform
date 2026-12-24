package ru.kovalenko

import kotlinx.coroutines.delay
import ru.kovalenko.chat.ChatClient
import ru.kovalenko.dto.ChatEngineDto
import ru.kovalenko.dto.SummaryKind
import ru.kovalenko.errors.ProviderException
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.SummaryRepository
import ru.kovalenko.repository.entity.toDto
import ru.kovalenko.summarization.jooq.enums.JobStatus
import kotlin.coroutines.cancellation.CancellationException

data class SummaryJob(
    val summaryId: SummaryId,
    val userId: UserId,
    val engine: ChatEngineDto,
)

class SummaryWorker(
    private val repository: SummaryRepository,
    private val transcriptions: TranscriptionProvider,
    private val chatClient: ChatClient,
    private val retry: RetryPolicy = RetryPolicy(),
) {
    suspend fun process(job: SummaryJob) {
        val summary = repository.findById(job.summaryId) ?: return
        if (summary.status != JobStatus.queued) return

        try {
            repository.markProcessing(job.summaryId)

            val transcription =
                transcriptions.find(summary.transcriptionId, job.userId)
                    ?: error("Транскрипция не найдена")
            val fullText =
                transcription.fullText
                    ?: error("Текст транскрипции отсутствует")

            val content = completeWithRetry(job.engine, systemPrompt(summary.kind.toDto(), summary.prompt), fullText)

            repository.markDone(job.summaryId, content.trim())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            repository.markFailed(job.summaryId, e.message ?: e::class.simpleName ?: "Неизвестная ошибка")
        }
    }

    private suspend fun completeWithRetry(
        engine: ChatEngineDto,
        system: String,
        user: String,
    ): String {
        var attempt = 0
        while (true) {
            try {
                return chatClient.complete(engine, system, user)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderException.Retryable) {
                attempt++
                if (attempt >= retry.maxAttempts) throw e
                delay(retry.backoffMillis(attempt))
            }
        }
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
