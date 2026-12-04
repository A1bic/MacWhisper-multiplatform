package ru.kovalenko.services

import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import ru.kovalenko.FakeSummaryQueue
import ru.kovalenko.FakeSummaryRepository
import ru.kovalenko.FakeTranscriptionProvider
import ru.kovalenko.dto.ChatEngineDto
import ru.kovalenko.dto.SummaryKind
import ru.kovalenko.dto.SummaryStatus
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.dto.TranscriptionStatus
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.operations.DeleteSummary
import ru.kovalenko.operations.GetAllSummaries
import ru.kovalenko.operations.GetSummary
import ru.kovalenko.operations.QueueSummary
import ru.kovalenko.repository.entity.NewSummary
import ru.kovalenko.summarization.jooq.enums.JobStatus
import kotlin.time.Clock
import kotlin.uuid.Uuid
import ru.kovalenko.summarization.jooq.enums.SummaryKind as DbSummaryKind

class SummaryServiceImplTest {
    private val repository = FakeSummaryRepository()
    private val transcriptions = FakeTranscriptionProvider()
    private val queue = FakeSummaryQueue()
    private val owner = UserId(Uuid.random())
    private val transcriptionId = TranscriptionId(Uuid.random())
    private val engine = ChatEngineDto("http://chat.test/v1", "key", "llama-3")

    private val service = SummaryServiceImpl(repository, transcriptions, queue)

    private fun transcription(
        status: TranscriptionStatus = TranscriptionStatus.DONE,
        fullText: String? = "Полный текст записи",
        id: TranscriptionId = transcriptionId,
    ) = TranscriptionDto(
        id = id.value,
        recordingId = Uuid.random(),
        status = status,
        model = "gigaam-mlx-rnnt",
        language = "ru",
        fullText = fullText,
        errorMessage = null,
        attempts = 1,
        createdAt = Clock.System.now(),
        startedAt = Clock.System.now(),
        finishedAt = Clock.System.now(),
    )

    @Test
    fun `queue creates queued summary and publishes job`() {
        runBlocking {
            transcriptions.transcription = transcription()

            val response = service.queueSummary(QueueSummary.Request(owner, transcriptionId, SummaryKind.SHORT, engine, null))

            val dto = (response as QueueSummary.Response.Success).dto
            assertThat(dto.status).isEqualTo(SummaryStatus.QUEUED)
            assertThat(dto.content).isNull()
            assertThat(dto.kind).isEqualTo(SummaryKind.SHORT)
            assertThat(dto.model).isEqualTo("llama-3")

            val job = queue.jobs.single()
            assertThat(job.summaryId).isEqualTo(SummaryId(dto.id))
            assertThat(job.userId).isEqualTo(owner)
            assertThat(job.engine).isEqualTo(engine)
        }
    }

    @Test
    fun `queue returns unavailable and marks summary failed when publish fails`() {
        runBlocking {
            transcriptions.transcription = transcription()
            queue.failure = RuntimeException("broker down")

            val response = service.queueSummary(QueueSummary.Request(owner, transcriptionId, SummaryKind.SHORT, engine, null))

            assertThat(response).isInstanceOf(QueueSummary.Response.Unavailable::class.java)
            val entity = repository.entities.values.single()
            assertThat(entity.status).isEqualTo(JobStatus.failed)
            assertThat(entity.errorMessage).contains("broker down")
        }
    }

    @Test
    fun `queue fails when transcription not found`() {
        runBlocking {
            val response = service.queueSummary(QueueSummary.Request(owner, transcriptionId, SummaryKind.SHORT, engine, null))

            assertThat(response).isEqualTo(QueueSummary.Response.NotFound("Transcription not found"))
            assertThat(repository.entities).isEmpty()
        }
    }

    @Test
    fun `queue rejects summary while transcription is still processing`() {
        runBlocking {
            transcriptions.transcription = transcription(TranscriptionStatus.PROCESSING)

            val response = service.queueSummary(QueueSummary.Request(owner, transcriptionId, SummaryKind.SHORT, engine, null))

            assertThat(response).isEqualTo(QueueSummary.Response.NotReady("Transcription is not done yet"))
            assertThat(repository.entities).isEmpty()
        }
    }

    @Test
    fun `queue rejects summary when transcription has no text`() {
        runBlocking {
            transcriptions.transcription = transcription(fullText = null)

            val response = service.queueSummary(QueueSummary.Request(owner, transcriptionId, SummaryKind.SHORT, engine, null))

            assertThat(response).isEqualTo(QueueSummary.Response.NotReady("Transcription is not done yet"))
            assertThat(repository.entities).isEmpty()
        }
    }

    @Test
    fun `queue rejects custom summary without prompt`() {
        runBlocking {
            transcriptions.transcription = transcription()

            val response = service.queueSummary(QueueSummary.Request(owner, transcriptionId, SummaryKind.CUSTOM, engine, null))

            assertThat(response).isEqualTo(QueueSummary.Response.Invalid("Prompt is required for custom summary"))
            assertThat(repository.entities).isEmpty()
        }
    }

    @Test
    fun `get returns summary to transcription owner`() {
        runBlocking {
            val entity = repository.save(NewSummary(transcriptionId, DbSummaryKind.short, engine.model, null))
            transcriptions.transcription = transcription()

            val response = service.getSummary(GetSummary.Request(owner, entity.id))

            val dto = (response as GetSummary.Response.Success).dto
            assertThat(dto.id).isEqualTo(entity.id.value)
            assertThat(dto.transcriptionId).isEqualTo(transcriptionId.value)
        }
    }

    @Test
    fun `get fails for unknown summary`() {
        runBlocking {
            val response = service.getSummary(GetSummary.Request(owner, SummaryId(Uuid.random())))

            assertThat(response).isEqualTo(GetSummary.Response.NotFound("Summary not found"))
        }
    }

    @Test
    fun `get hides summary when transcription is inaccessible`() {
        runBlocking {
            val entity = repository.save(NewSummary(transcriptionId, DbSummaryKind.short, engine.model, null))

            val response = service.getSummary(GetSummary.Request(owner, entity.id))

            assertThat(response).isEqualTo(GetSummary.Response.NotFound("Summary not found"))
        }
    }

    @Test
    fun `getAll returns summaries of transcription`() {
        runBlocking {
            transcriptions.transcription = transcription()
            val first = repository.save(NewSummary(transcriptionId, DbSummaryKind.short, engine.model, null))
            val second = repository.save(NewSummary(transcriptionId, DbSummaryKind.detailed, engine.model, null))

            val response = service.getAllSummaries(GetAllSummaries.Request(owner, transcriptionId))

            val summaries = (response as GetAllSummaries.Response.Success).summaries
            assertThat(summaries.map { it.id }).containsExactlyInAnyOrder(first.id.value, second.id.value)
        }
    }

    @Test
    fun `getAll fails for unknown transcription`() {
        runBlocking {
            val response = service.getAllSummaries(GetAllSummaries.Request(owner, transcriptionId))

            assertThat(response).isEqualTo(GetAllSummaries.Response.NotFound("Transcription not found"))
        }
    }

    @Test
    fun `delete removes summary of transcription owner`() {
        runBlocking {
            val entity = repository.save(NewSummary(transcriptionId, DbSummaryKind.short, engine.model, null))
            transcriptions.transcription = transcription()

            val response = service.deleteSummary(DeleteSummary.Request(owner, entity.id))

            val dto = (response as DeleteSummary.Response.Success).dto
            assertThat(dto.id).isEqualTo(entity.id.value)
            assertThat(repository.entities).doesNotContainKey(entity.id)
        }
    }

    @Test
    fun `delete fails for unknown summary`() {
        runBlocking {
            val response = service.deleteSummary(DeleteSummary.Request(owner, SummaryId(Uuid.random())))

            assertThat(response).isEqualTo(DeleteSummary.Response.NotFound("Summary not found"))
        }
    }
}
