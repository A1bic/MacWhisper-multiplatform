package ru.kovalenko

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import ru.kovalenko.chat.ChatClient
import ru.kovalenko.dto.ChatEngineDto
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.dto.TranscriptionStatus
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.entity.NewSummary
import ru.kovalenko.summarization.jooq.enums.JobStatus
import ru.kovalenko.summarization.jooq.enums.SummaryKind
import kotlin.time.Clock
import kotlin.uuid.Uuid

class SummaryWorkerTest {
    private val repository = FakeSummaryRepository()
    private val transcriptions = FakeTranscriptionProvider()
    private val owner = UserId(Uuid.random())
    private val transcriptionId = TranscriptionId(Uuid.random())
    private val engine = ChatEngineDto("http://chat.test/v1", "key", "llama-3")

    private var sentBody = ""

    private fun worker(
        status: HttpStatusCode = HttpStatusCode.OK,
        response: String = json("Итог"),
        retry: RetryPolicy = RetryPolicy(),
    ) = SummaryWorker(
        repository,
        transcriptions,
        ChatClient(
            mockHttpClient { req ->
                sentBody = req.body.toByteArray().decodeToString()
                respond(response, status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ),
        retry,
    )

    private fun json(content: String) = """{"choices":[{"message":{"role":"assistant","content":"$content"}}]}"""

    private fun transcription(fullText: String = "Полный текст записи") =
        TranscriptionDto(
            id = transcriptionId.value,
            recordingId = Uuid.random(),
            status = TranscriptionStatus.DONE,
            model = "gigaam-mlx-rnnt",
            language = "ru",
            fullText = fullText,
            errorMessage = null,
            attempts = 1,
            createdAt = Clock.System.now(),
            startedAt = Clock.System.now(),
            finishedAt = Clock.System.now(),
        )

    private suspend fun queuedJob(
        kind: SummaryKind = SummaryKind.short,
        prompt: String? = null,
    ): SummaryJob {
        val entity = repository.save(NewSummary(transcriptionId, kind, engine.model, prompt))
        return SummaryJob(entity.id, owner, engine)
    }

    @Test
    fun `marks summary done from queued job`() {
        runBlocking {
            transcriptions.transcription = transcription()
            val job = queuedJob()

            worker().process(job)

            val entity = repository.entities.getValue(job.summaryId)
            assertThat(entity.status).isEqualTo(JobStatus.done)
            assertThat(entity.content).isEqualTo("Итог")
        }
    }

    @Test
    fun `passes transcription text and prompt to chat service`() {
        runBlocking {
            transcriptions.transcription = transcription("Встреча о планах на квартал")
            val job = queuedJob(SummaryKind.custom, prompt = "Выдели задачи")

            worker().process(job)

            assertThat(sentBody).contains("Встреча о планах на квартал").contains("Выдели задачи")
        }
    }

    @Test
    fun `marks processing before done`() {
        runBlocking {
            transcriptions.transcription = transcription()
            val job = queuedJob()

            worker().process(job)

            assertThat(repository.statusHistory).contains(JobStatus.processing, JobStatus.done)
        }
    }

    @Test
    fun `retries transient failure then succeeds`() {
        runBlocking {
            transcriptions.transcription = transcription()
            val job = queuedJob()
            var calls = 0
            val w =
                SummaryWorker(
                    repository,
                    transcriptions,
                    ChatClient(
                        mockHttpClient {
                            calls++
                            if (calls < 3) {
                                respond("busy", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.ContentType, "application/json"))
                            } else {
                                respond(
                                    json("Со второй попытки"),
                                    HttpStatusCode.OK,
                                    headersOf(HttpHeaders.ContentType, "application/json"),
                                )
                            }
                        },
                    ),
                    RetryPolicy(backoffBaseMs = 0),
                )

            w.process(job)

            assertThat(calls).isEqualTo(3)
            assertThat(repository.entities.getValue(job.summaryId).status).isEqualTo(JobStatus.done)
        }
    }

    @Test
    fun `marks failed after exhausting retries`() {
        runBlocking {
            transcriptions.transcription = transcription()
            val job = queuedJob()
            val w =
                SummaryWorker(
                    repository,
                    transcriptions,
                    ChatClient(
                        mockHttpClient {
                            respond("busy", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.ContentType, "application/json"))
                        },
                    ),
                    RetryPolicy(maxAttempts = 2, backoffBaseMs = 0),
                )

            w.process(job)

            assertThat(repository.entities.getValue(job.summaryId).status).isEqualTo(JobStatus.failed)
        }
    }

    @Test
    fun `marks failed on permanent error`() {
        runBlocking {
            transcriptions.transcription = transcription()
            val job = queuedJob()

            worker(HttpStatusCode.BadRequest, """{"error":"bad model"}""").process(job)

            val entity = repository.entities.getValue(job.summaryId)
            assertThat(entity.status).isEqualTo(JobStatus.failed)
            assertThat(entity.errorMessage).contains("400")
        }
    }

    @Test
    fun `ignores job whose summary is already processed`() {
        runBlocking {
            transcriptions.transcription = transcription()
            val job = queuedJob()
            repository.markDone(job.summaryId, "Готово")

            worker().process(job)

            assertThat(repository.entities.getValue(job.summaryId).content).isEqualTo("Готово")
            assertThat(sentBody).isEmpty()
        }
    }
}
