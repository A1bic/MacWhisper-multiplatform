package ru.kovalenko.services

import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import ru.kovalenko.FakeRecordingProvider
import ru.kovalenko.FakeTranscriptionQueue
import ru.kovalenko.FakeTranscriptionRepository
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.dto.TranscriptionStatus
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.operations.DeleteTranscription
import ru.kovalenko.operations.EditTranscription
import ru.kovalenko.operations.ExportFormat
import ru.kovalenko.operations.ExportTranscription
import ru.kovalenko.operations.GetTranscription
import ru.kovalenko.operations.QueueTranscription
import ru.kovalenko.repository.entity.NewTranscription
import ru.kovalenko.transcription.jooq.enums.JobStatus
import kotlin.uuid.Uuid

class TranscriptionServiceImplTest {
    private val repository = FakeTranscriptionRepository()
    private val recordings = FakeRecordingProvider()
    private val queue = FakeTranscriptionQueue()
    private val owner = UserId(Uuid.random())
    private val stranger = UserId(Uuid.random())
    private val engine = EngineDto("http://engine.test/v1", "key", "gigaam-mlx-rnnt")
    private val service = TranscriptionServiceImpl(repository, recordings, queue)

    private suspend fun stored(
        status: JobStatus,
        fullText: String? = null,
    ): TranscriptionId {
        val recordingId = recordings.add(owner)
        val entity = repository.save(NewTranscription(recordingId, engine.model, "ru"))
        repository.put(entity.copy(status = status, fullText = fullText))
        return entity.id
    }

    @Test
    fun `queue fails for unknown recording`() {
        runBlocking {
            val response = service.queueTranscription(QueueTranscription.Request(owner, RecordingId(Uuid.random()), engine, "ru"))

            assertThat(response).isEqualTo(QueueTranscription.Response.Failure("Recording not found"))
            assertThat(repository.entities).isEmpty()
        }
    }

    @Test
    fun `queue fails for recording of another user`() {
        runBlocking {
            val recordingId = recordings.add(owner)

            val response = service.queueTranscription(QueueTranscription.Request(stranger, recordingId, engine, "ru"))

            assertThat(response).isInstanceOf(QueueTranscription.Response.Failure::class.java)
            assertThat(repository.entities).isEmpty()
        }
    }

    @Test
    fun `queue saves transcription as queued`() {
        runBlocking {
            val recordingId = recordings.add(owner)

            val response = service.queueTranscription(QueueTranscription.Request(owner, recordingId, engine, "ru"))

            val dto = (response as QueueTranscription.Response.Success).dto
            assertThat(dto.status).isEqualTo(TranscriptionStatus.QUEUED)
            assertThat(dto.recordingId).isEqualTo(recordingId.value)
            assertThat(dto.model).isEqualTo("gigaam-mlx-rnnt")
            assertThat(dto.language).isEqualTo("ru")
            assertThat(repository.entities).containsKey(TranscriptionId(dto.id))
        }
    }

    @Test
    fun `queued transcription is published to the queue`() {
        runBlocking {
            val recordingId = recordings.add(owner)

            val dto =
                (
                    service.queueTranscription(QueueTranscription.Request(owner, recordingId, engine, null))
                        as QueueTranscription.Response.Success
                ).dto

            val job = queue.jobs.single()
            assertThat(job.transcriptionId).isEqualTo(TranscriptionId(dto.id))
            assertThat(job.recordingId).isEqualTo(recordingId)
            assertThat(job.engine).isEqualTo(engine)
        }
    }

    @Test
    fun `returns unavailable when queue publish fails`() {
        runBlocking {
            val recordingId = recordings.add(owner)
            queue.failure = RuntimeException("broker down")

            val response = service.queueTranscription(QueueTranscription.Request(owner, recordingId, engine, null))

            assertThat(response).isInstanceOf(QueueTranscription.Response.Unavailable::class.java)
            val entity = repository.entities.values.single()
            assertThat(entity.status).isEqualTo(JobStatus.failed)
            assertThat(entity.errorMessage).contains("broker down")
        }
    }

    @Test
    fun `get fails for unknown transcription`() {
        runBlocking {
            val response = service.getTranscription(GetTranscription.Request(owner, TranscriptionId(Uuid.random())))

            assertThat(response).isEqualTo(GetTranscription.Response.NotFound("Transcription not found"))
        }
    }

    @Test
    fun `get hides transcription from another user`() {
        runBlocking {
            val id = stored(JobStatus.done, "Текст")

            val response = service.getTranscription(GetTranscription.Request(stranger, id))

            assertThat(response).isEqualTo(GetTranscription.Response.NotFound("Transcription not found"))
        }
    }

    @Test
    fun `get returns transcription to its owner`() {
        runBlocking {
            val id = stored(JobStatus.done, "Текст")

            val response = service.getTranscription(GetTranscription.Request(owner, id))

            val dto = (response as GetTranscription.Response.Success).dto
            assertThat(dto.id).isEqualTo(id.value)
            assertThat(dto.status).isEqualTo(TranscriptionStatus.DONE)
            assertThat(dto.fullText).isEqualTo("Текст")
        }
    }

    @Test
    fun `export fails for unknown transcription`() {
        runBlocking {
            val response = service.exportTranscription(ExportTranscription.Request(owner, TranscriptionId(Uuid.random()), ExportFormat.TXT))

            assertThat(response).isEqualTo(ExportTranscription.Response.Failure("Transcription not found"))
        }
    }

    @Test
    fun `export hides transcription from another user`() {
        runBlocking {
            val id = stored(JobStatus.done, "Текст")

            val response = service.exportTranscription(ExportTranscription.Request(stranger, id, ExportFormat.TXT))

            assertThat(response).isEqualTo(ExportTranscription.Response.Failure("Transcription not found"))
        }
    }

    @Test
    fun `export is not ready while transcription is in progress`() {
        runBlocking {
            for (status in listOf(JobStatus.queued, JobStatus.processing, JobStatus.failed)) {
                val response = service.exportTranscription(ExportTranscription.Request(owner, stored(status), ExportFormat.TXT))

                assertThat(response).`as`(status.name).isInstanceOf(ExportTranscription.Response.NotReady::class.java)
            }
        }
    }

    @Test
    fun `export returns text file of finished transcription`() {
        runBlocking {
            val id = stored(JobStatus.done, "Привет мир")

            val response = service.exportTranscription(ExportTranscription.Request(owner, id, ExportFormat.TXT))

            assertThat(response).isEqualTo(ExportTranscription.Response.Success("transcription-${id.value}.txt", "Привет мир"))
        }
    }

    @Test
    fun `edit hides transcription from another user`() {
        runBlocking {
            val id = stored(JobStatus.queued)

            val response = service.editTranscription(EditTranscription.Request(stranger, id, "Чужой текст"))

            assertThat(response).isEqualTo(EditTranscription.Response.NotFound("Transcription not found"))
        }
    }

    @Test
    fun `edit is not ready while transcription is in progress`() {
        runBlocking {
            val id = stored(JobStatus.processing)

            val response = service.editTranscription(EditTranscription.Request(owner, id, "Новый текст"))

            assertThat(response).isInstanceOf(EditTranscription.Response.NotReady::class.java)
            assertThat(repository.entities.getValue(id).fullText).isNull()
        }
    }

    @Test
    fun `edit saves and returns new text`() {
        runBlocking {
            val id = stored(JobStatus.done, "Старый текст")

            val response = service.editTranscription(EditTranscription.Request(owner, id, "Новый текст"))

            assertThat((response as EditTranscription.Response.Success).dto.fullText).isEqualTo("Новый текст")
            assertThat(repository.entities.getValue(id).fullText).isEqualTo("Новый текст")
            assertThat(repository.entities.getValue(id).status).isEqualTo(JobStatus.done)
        }
    }

    @Test
    fun `delete hides transcription from another user`() {
        runBlocking {
            val id = stored(JobStatus.done, "Текст")

            val response = service.deleteTranscription(DeleteTranscription.Request(id, stranger))

            assertThat(response).isEqualTo(DeleteTranscription.Response.NotFound("Transcription not found"))
            assertThat(repository.entities).containsKey(id)
        }
    }

    @Test
    fun `delete removes transcription of its owner`() {
        runBlocking {
            val id = stored(JobStatus.done, "Текст")

            val response = service.deleteTranscription(DeleteTranscription.Request(id, owner))

            assertThat(response).isEqualTo(DeleteTranscription.Response.Success)
            assertThat(repository.entities).doesNotContainKey(id)
        }
    }
}
