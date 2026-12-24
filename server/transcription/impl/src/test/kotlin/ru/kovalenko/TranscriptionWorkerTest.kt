package ru.kovalenko

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.entity.NewSegment
import ru.kovalenko.repository.entity.NewTranscription
import ru.kovalenko.transcription.jooq.enums.JobStatus
import ru.kovalenko.whisper.WhisperClient
import kotlin.uuid.Uuid

class TranscriptionWorkerTest {
    private val repository = FakeTranscriptionRepository()
    private val recordings = FakeRecordingProvider()
    private val owner = UserId(Uuid.random())
    private val engine = EngineDto("http://engine.test/v1", "key", "gigaam-mlx-rnnt")
    private var sentBody = ""

    private fun worker(
        status: HttpStatusCode = HttpStatusCode.OK,
        response: String = RESPONSE,
        retry: RetryPolicy = RetryPolicy(),
    ) = TranscriptionWorker(
        repository,
        recordings,
        WhisperClient(
            mockHttpClient { req ->
                sentBody = req.body.toByteArray().decodeToString()
                respond(response, status, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ),
        retry,
    )

    private fun run(
        worker: TranscriptionWorker,
        recordingId: RecordingId,
        userId: UserId = owner,
    ): TranscriptionId =
        runBlocking {
            val id = repository.save(NewTranscription(recordingId, engine.model, "ru")).id
            worker.process(TranscriptionJob(id, recordingId, userId, engine, "ru"))
            id
        }

    @Test
    fun `stores trimmed text and segments in milliseconds`() {
        val id = run(worker(), recordings.add(owner))

        val entity = repository.entities.getValue(id)
        assertThat(entity.status).isEqualTo(JobStatus.done)
        assertThat(entity.fullText).isEqualTo("Привет мир")
        assertThat(repository.segments.getValue(id)).containsExactly(
            NewSegment(0, 1250, "Привет"),
            NewSegment(1250, 2500, "мир"),
        )
    }

    @Test
    fun `marks job as processing before it is done`() {
        run(worker(), recordings.add(owner))

        assertThat(repository.statusHistory).containsExactly(JobStatus.processing, JobStatus.done)
    }

    @Test
    fun `sends recording file name and mime type to the engine`() {
        run(worker(), recordings.add(owner, fileName = "call.wav", mimeType = "audio/wav"))

        assertThat(sentBody).contains("call.wav").contains("audio/wav")
    }

    @Test
    fun `uses default file name when recording has none`() {
        run(worker(), recordings.add(owner, fileName = null))

        assertThat(sentBody).contains("audio.m4a")
    }

    @Test
    fun `marks job as failed on permanent provider error without retrying`() {
        var calls = 0
        val w =
            TranscriptionWorker(
                repository,
                recordings,
                WhisperClient(
                    mockHttpClient {
                        calls++
                        respond("boom", HttpStatusCode.BadRequest, headersOf(HttpHeaders.ContentType, "application/json"))
                    },
                ),
                RetryPolicy(backoffBaseMs = 0),
            )

        val id = run(w, recordings.add(owner))

        assertThat(calls).isEqualTo(1)
        val entity = repository.entities.getValue(id)
        assertThat(entity.status).isEqualTo(JobStatus.failed)
        assertThat(entity.errorMessage).contains("400").contains("boom")
        assertThat(repository.segments).isEmpty()
    }

    @Test
    fun `retries transient provider error then succeeds`() {
        var calls = 0
        val w =
            TranscriptionWorker(
                repository,
                recordings,
                WhisperClient(
                    mockHttpClient {
                        calls++
                        if (calls < 3) {
                            respond("busy", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.ContentType, "application/json"))
                        } else {
                            respond(RESPONSE, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                        }
                    },
                ),
                RetryPolicy(backoffBaseMs = 0),
            )

        val id = run(w, recordings.add(owner))

        assertThat(calls).isEqualTo(3)
        assertThat(repository.entities.getValue(id).status).isEqualTo(JobStatus.done)
    }

    @Test
    fun `marks job as failed after exhausting transient retries`() {
        var calls = 0
        val w =
            TranscriptionWorker(
                repository,
                recordings,
                WhisperClient(
                    mockHttpClient {
                        calls++
                        respond("busy", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.ContentType, "application/json"))
                    },
                ),
                RetryPolicy(maxAttempts = 2, backoffBaseMs = 0),
            )

        val id = run(w, recordings.add(owner))

        assertThat(calls).isEqualTo(2)
        assertThat(repository.entities.getValue(id).status).isEqualTo(JobStatus.failed)
    }

    @Test
    fun `marks job as failed when recording belongs to another user`() {
        val id = run(worker(), recordings.add(owner), userId = UserId(Uuid.random()))

        val entity = repository.entities.getValue(id)
        assertThat(entity.status).isEqualTo(JobStatus.failed)
        assertThat(entity.errorMessage).isEqualTo("Запись не найдена")
    }

    @Test
    fun `ignores job that was already processed`() {
        val recordingId = recordings.add(owner)
        val entity = runBlocking { repository.save(NewTranscription(recordingId, engine.model, "ru")) }
        repository.put(entity.copy(status = JobStatus.done, fullText = "Готово"))

        runBlocking { worker().process(TranscriptionJob(entity.id, recordingId, owner, engine, "ru")) }

        assertThat(repository.statusHistory).isEmpty()
        assertThat(repository.entities.getValue(entity.id).fullText).isEqualTo("Готово")
    }

    companion object {
        const val RESPONSE =
            """{"text":"  Привет мир  ","segments":[{"start":0.0,"end":1.25,"text":" Привет "},{"start":1.25,"end":2.5,"text":" мир"}]}"""
    }
}
