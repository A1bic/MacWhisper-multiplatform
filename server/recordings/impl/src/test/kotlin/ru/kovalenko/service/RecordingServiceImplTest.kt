package ru.kovalenko.service

import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import ru.kovalenko.FakeFileStorage
import ru.kovalenko.FakeRecordingRepository
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId
import ru.kovalenko.operations.AddRecording
import ru.kovalenko.operations.DeleteRecording
import ru.kovalenko.operations.DownloadRecording
import ru.kovalenko.operations.GetAllRecordings
import ru.kovalenko.operations.GetRecording
import ru.kovalenko.operations.RenameRecording
import ru.kovalenko.operations.StreamRecording
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

class RecordingServiceImplTest {
    private val storage = FakeFileStorage()
    private val repository = FakeRecordingRepository()
    private val service = RecordingServiceImpl(storage, repository)
    private val userId = UserId(Uuid.random())
    private val audio = byteArrayOf(1, 2, 3, 4, 5)

    private fun request() =
        AddRecording.Request(
            userId = userId,
            title = "Встреча",
            originalFilename = "meeting.m4a",
            mimeType = "audio/mp4",
            content = audio.inputStream(),
        )

    @Test
    fun `save uploads audio under user folder`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val key = "users/${userId.value}/recordings/${dto.id}"
            assertThat(storage.objects).containsOnlyKeys(key)
            assertThat(storage.objects.getValue(key)).isEqualTo(audio)
            assertThat(storage.contentTypes.getValue(key)).isEqualTo("audio/mp4")
        }
    }

    @Test
    fun `save stores metadata from uploaded object`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val saved = repository.saved.single()
            assertThat(saved.id.value).isEqualTo(dto.id)
            assertThat(saved.userId).isEqualTo(userId)
            assertThat(saved.title).isEqualTo("Встреча")
            assertThat(saved.originalFilename).isEqualTo("meeting.m4a")
            assertThat(saved.mimeType).isEqualTo("audio/mp4")
            assertThat(saved.sizeBytes).isEqualTo(5)
            assertThat(saved.checksumSha256).isEqualTo("sha-of-${saved.storageKey}")
            assertThat(saved.storageBucket).isEqualTo("recordings")
            assertThat(saved.storageKey).isEqualTo("users/${userId.value}/recordings/${dto.id}")
        }
    }

    @Test
    fun `save returns recording dto`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            assertThat(dto.title).isEqualTo("Встреча")
            assertThat(dto.originalFileName).isEqualTo("meeting.m4a")
            assertThat(dto.mimeType).isEqualTo("audio/mp4")
            assertThat(dto.sizeBytes).isEqualTo(5)
            assertThat(dto.latestTranscription).isNull()
            assertThat(dto.deletedAt).isNull()
        }
    }

    @Test
    fun `save gives every recording its own id`() {
        runBlocking {
            val first = (service.save(request()) as AddRecording.Response.Success).dto
            val second = (service.save(request()) as AddRecording.Response.Success).dto

            assertThat(first.id).isNotEqualTo(second.id)
            assertThat(storage.objects).hasSize(2)
        }
    }

    @Test
    fun `save removes uploaded audio when database save fails`() {
        runBlocking {
            repository.failOnSave = IllegalStateException("db is down")

            assertThatThrownBy {
                runBlocking {
                    service.save(request())
                }
            }.isInstanceOf(IllegalStateException::class.java)
                .hasMessage("db is down")
            assertThat(storage.objects).isEmpty()
            assertThat(storage.deleted).singleElement().asString().startsWith("users/${userId.value}/recordings/")
        }
    }

    @Test
    fun `download returns not found for unknown recording`() {
        runBlocking {
            val response = service.download(DownloadRecording.Request(userId, RecordingId(Uuid.random())))

            assertThat(response).isInstanceOf(DownloadRecording.Response.NotFound::class.java)
        }
    }

    @Test
    fun `download returns temporary link for 15 minutes`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto
            val key = repository.saved.single().storageKey

            val before = Clock.System.now()
            val response = service.download(DownloadRecording.Request(userId, RecordingId(dto.id)))
            val after = Clock.System.now()

            val link = (response as DownloadRecording.Response.Success).response
            assertThat(link.url).isEqualTo("https://storage.test/recordings/$key?ttl=900")
            assertThat(link.mimeType).isEqualTo("audio/mp4")
            assertThat(link.sizeBytes).isEqualTo(5)
            assertThat(link.expiresAt).isBetween(before + 15.minutes, after + 15.minutes)
        }
    }

    @Test
    fun `get returns recording to its owner`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val response = service.get(GetRecording.Request(userId, RecordingId(dto.id)))

            assertThat((response as GetRecording.Response.Success).dto.id).isEqualTo(dto.id)
            assertThat(response.dto.title).isEqualTo("Встреча")
        }
    }

    @Test
    fun `get hides recording from another user`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val response = service.get(GetRecording.Request(UserId(Uuid.random()), RecordingId(dto.id)))

            assertThat(response).isEqualTo(GetRecording.Response.NotFound("Recording not found"))
        }
    }

    @Test
    fun `rename updates title of own recording`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val response = service.rename(RenameRecording.Request(userId, RecordingId(dto.id), "Новое имя"))

            assertThat((response as RenameRecording.Response.Success).recording.title).isEqualTo("Новое имя")
            assertThat(repository.findById(RecordingId(dto.id))!!.title).isEqualTo("Новое имя")
        }
    }

    @Test
    fun `rename hides recording from another user`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val response = service.rename(RenameRecording.Request(UserId(Uuid.random()), RecordingId(dto.id), "Чужое имя"))

            assertThat(response).isInstanceOf(RenameRecording.Response.NotFound::class.java)
        }
    }

    @Test
    fun `delete soft-deletes own recording`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val response = service.delete(DeleteRecording.Request(userId, RecordingId(dto.id)))

            assertThat(response).isEqualTo(DeleteRecording.Response.Success)
            assertThat(repository.findById(RecordingId(dto.id))!!.deletedAt).isNotNull()
        }
    }

    @Test
    fun `delete hides recording from another user`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val response = service.delete(DeleteRecording.Request(UserId(Uuid.random()), RecordingId(dto.id)))

            assertThat(response).isEqualTo(DeleteRecording.Response.NotFound("Recording not found"))
            assertThat(repository.findById(RecordingId(dto.id))!!.deletedAt).isNull()
        }
    }

    @Test
    fun `getAll returns only recordings of the current user`() {
        runBlocking {
            val mine = (service.save(request()) as AddRecording.Response.Success).dto
            service.save(AddRecording.Request(UserId(Uuid.random()), "Другая", "x.m4a", "audio/mp4", audio.inputStream()))

            val response = service.getAll(GetAllRecordings.Request(userId))

            assertThat((response as GetAllRecordings.Response.Success).page.items.map { it.id }).containsExactly(mine.id)
        }
    }

    @Test
    fun `getAll filters by title query ignoring case`() {
        runBlocking {
            service.save(request().copy(title = "Планирование"))
            service.save(request().copy(title = "Встреча"))

            val response = service.getAll(GetAllRecordings.Request(userId, q = "ПЛАН"))

            assertThat((response as GetAllRecordings.Response.Success).page.items.map { it.title }).containsExactly("Планирование")
        }
    }

    @Test
    fun `getAll sorts by title`() {
        runBlocking {
            service.save(request().copy(title = "Браво"))
            service.save(request().copy(title = "Альфа"))

            val response = service.getAll(GetAllRecordings.Request(userId, sort = "title"))

            assertThat((response as GetAllRecordings.Response.Success).page.items.map { it.title }).containsExactly("Альфа", "Браво")
        }
    }

    @Test
    fun `getAll respects limit`() {
        runBlocking {
            repeat(3) { service.save(request()) }

            val response = service.getAll(GetAllRecordings.Request(userId, limit = 2))

            assertThat((response as GetAllRecordings.Response.Success).page.items).hasSize(2)
        }
    }

    @Test
    fun `stream returns not found for unknown recording`() {
        runBlocking {
            val response = service.stream(StreamRecording.Request(userId, RecordingId(Uuid.random())))

            assertThat(response).isInstanceOf(StreamRecording.Response.NotFound::class.java)
        }
    }

    @Test
    fun `stream returns stored bytes with mime type`() {
        runBlocking {
            val dto = (service.save(request()) as AddRecording.Response.Success).dto

            val response = service.stream(StreamRecording.Request(userId, RecordingId(dto.id)))

            val success = response as StreamRecording.Response.Success
            assertThat(success.stream.readBytes()).isEqualTo(audio)
            assertThat(success.mimeType).isEqualTo("audio/mp4")
            assertThat(success.filename).isEqualTo("meeting.m4a")
            assertThat(success.sizeBytes).isEqualTo(5)
        }
    }
}
