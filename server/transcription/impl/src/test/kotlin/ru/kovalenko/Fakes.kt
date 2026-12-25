package ru.kovalenko

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import ru.kovalenko.dto.RecordingDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.TranscriptionRepository
import ru.kovalenko.repository.entity.NewSegment
import ru.kovalenko.repository.entity.NewTranscription
import ru.kovalenko.repository.entity.SegmentEntity
import ru.kovalenko.repository.entity.TranscriptionEntity
import ru.kovalenko.transcription.jooq.enums.JobStatus
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.uuid.Uuid

class FakeTranscriptionRepository : TranscriptionRepository {
    val entities = mutableMapOf<TranscriptionId, TranscriptionEntity>()
    val segments = mutableMapOf<TranscriptionId, List<NewSegment>>()
    val statusHistory = mutableListOf<JobStatus>()
    private val finished = CountDownLatch(1)

    fun awaitFinished() {
        check(finished.await(5, TimeUnit.SECONDS)) { "Transcription did not finish in time" }
    }

    override suspend fun save(t: NewTranscription): TranscriptionEntity {
        val entity =
            TranscriptionEntity(
                id = TranscriptionId(Uuid.random()),
                recordingId = t.recordingId,
                status = JobStatus.queued,
                model = t.model,
                language = t.language,
                fullText = null,
                errorMessage = null,
                attempts = 0,
                createdAt = Clock.System.now(),
                startedAt = null,
                finishedAt = null,
            )
        entities[entity.id] = entity
        return entity
    }

    override suspend fun findById(id: TranscriptionId): TranscriptionEntity? = entities[id]

    override suspend fun markProcessing(id: TranscriptionId) {
        update(id) { it.copy(status = JobStatus.processing, attempts = it.attempts + 1, startedAt = Clock.System.now()) }
    }

    override suspend fun markDone(
        id: TranscriptionId,
        fullText: String,
        segments: List<NewSegment>,
    ) {
        this.segments[id] = segments
        update(id) { it.copy(status = JobStatus.done, fullText = fullText, finishedAt = Clock.System.now()) }
        finished.countDown()
    }

    override suspend fun markFailed(
        id: TranscriptionId,
        message: String,
    ) {
        update(id) { it.copy(status = JobStatus.failed, errorMessage = message, finishedAt = Clock.System.now()) }
        finished.countDown()
    }

    override suspend fun failInterrupted() {
        entities.replaceAll { _, e ->
            if (e.status == JobStatus.queued || e.status == JobStatus.processing) e.copy(status = JobStatus.failed) else e
        }
    }

    override suspend fun findByRecordingId(recordingId: RecordingId): List<TranscriptionEntity> =
        entities.values.filter { it.recordingId == recordingId }.sortedByDescending { it.createdAt }

    override suspend fun findSegments(id: TranscriptionId): List<SegmentEntity> =
        segments[id].orEmpty().mapIndexed { index, s ->
            SegmentEntity(index, s.startMs, s.endMs, s.text, null, null)
        }

    override suspend fun updateFullText(
        id: TranscriptionId,
        fullText: String,
    ) {
        update(id) { it.copy(fullText = fullText) }
    }

    override suspend fun delete(id: TranscriptionId) {
        entities.remove(id)
        segments.remove(id)
    }

    override suspend fun requeue(
        id: TranscriptionId,
        model: String,
    ): TranscriptionEntity? {
        val current = entities[id] ?: return null
        if (current.status != JobStatus.failed) return null
        val updated = current.copy(status = JobStatus.queued, model = model, errorMessage = null, startedAt = null, finishedAt = null)
        entities[id] = updated
        return updated
    }

    fun put(entity: TranscriptionEntity) {
        entities[entity.id] = entity
    }

    private fun update(
        id: TranscriptionId,
        change: (TranscriptionEntity) -> TranscriptionEntity,
    ) {
        val updated =
            change(
                entities[id] ?: TranscriptionEntity(
                    id,
                    RecordingId(Uuid.random()),
                    JobStatus.queued,
                    "",
                    null,
                    null,
                    null,
                    0,
                    Clock.System.now(),
                    null,
                    null,
                ),
            )
        entities[id] = updated
        statusHistory += updated.status
    }
}

class FakeTranscriptionQueue : TranscriptionQueue {
    val jobs = mutableListOf<TranscriptionJob>()
    var failure: RuntimeException? = null

    override suspend fun publish(job: TranscriptionJob) {
        failure?.let { throw it }
        jobs += job
    }
}

class FakeRecordingProvider : RecordingProvider {
    private val recordings = mutableMapOf<RecordingId, Triple<UserId, RecordingDto, ByteArray>>()

    fun add(
        owner: UserId,
        audio: ByteArray = byteArrayOf(1, 2, 3),
        fileName: String? = "meeting.m4a",
        mimeType: String = "audio/mp4",
    ): RecordingId {
        val id = RecordingId(Uuid.random())
        val now = Clock.System.now()
        val dto = RecordingDto(id.value, "Встреча", fileName, mimeType, audio.size.toLong(), null, null, null, now, now, null)
        recordings[id] = Triple(owner, dto, audio)
        return id
    }

    override suspend fun find(
        recordingId: RecordingId,
        userId: UserId,
    ): RecordingDto? = recordings[recordingId]?.takeIf { it.first == userId }?.second

    override suspend fun openAudio(
        recordingId: RecordingId,
        userId: UserId,
    ): InputStream =
        recordings[recordingId]?.takeIf { it.first == userId }?.third?.inputStream() ?: error("Запись ${recordingId.value} не найдена")
}

fun mockHttpClient(handler: MockRequestHandler) =
    HttpClient(MockEngine(handler)) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }
