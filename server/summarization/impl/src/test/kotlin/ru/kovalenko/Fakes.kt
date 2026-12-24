package ru.kovalenko

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import ru.kovalenko.api.FileStorage
import ru.kovalenko.api.StoredObject
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.RecordingRepository
import ru.kovalenko.repository.SummaryRepository
import ru.kovalenko.repository.TranscriptionRepository
import ru.kovalenko.repository.entity.NewRecording
import ru.kovalenko.repository.entity.NewSegment
import ru.kovalenko.repository.entity.NewSummary
import ru.kovalenko.repository.entity.NewTranscription
import ru.kovalenko.repository.entity.RecordingEntity
import ru.kovalenko.repository.entity.SegmentEntity
import ru.kovalenko.repository.entity.SummaryEntity
import ru.kovalenko.repository.entity.TranscriptionEntity
import ru.kovalenko.summarization.jooq.enums.JobStatus
import java.io.InputStream
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.uuid.Uuid
import ru.kovalenko.transcription.jooq.enums.JobStatus as TranscriptionJobStatus

class FakeSummaryRepository : SummaryRepository {
    val entities = mutableMapOf<SummaryId, SummaryEntity>()
    val statusHistory = mutableListOf<JobStatus>()

    override suspend fun save(s: NewSummary): SummaryEntity {
        val entity =
            SummaryEntity(
                id = SummaryId(Uuid.random()),
                transcriptionId = s.transcriptionId,
                kind = s.kind,
                status = JobStatus.queued,
                model = s.model,
                prompt = s.prompt,
                content = null,
                errorMessage = null,
                createdAt = Clock.System.now(),
                finishedAt = null,
            )
        entities[entity.id] = entity
        statusHistory += entity.status
        return entity
    }

    override suspend fun findById(id: SummaryId): SummaryEntity? = entities[id]

    override suspend fun findByTranscriptionId(transcriptionId: TranscriptionId): List<SummaryEntity> =
        entities.values.filter { it.transcriptionId == transcriptionId }

    override suspend fun markProcessing(id: SummaryId) {
        update(id) { it.copy(status = JobStatus.processing) }
    }

    override suspend fun markDone(
        id: SummaryId,
        content: String,
    ) {
        update(id) { it.copy(status = JobStatus.done, content = content, finishedAt = Clock.System.now()) }
    }

    override suspend fun markFailed(
        id: SummaryId,
        message: String,
    ) {
        update(id) { it.copy(status = JobStatus.failed, errorMessage = message, finishedAt = Clock.System.now()) }
    }

    override suspend fun failInterrupted() {
        entities.replaceAll { _, e ->
            if (e.status == JobStatus.queued || e.status == JobStatus.processing) {
                e.copy(status = JobStatus.failed, errorMessage = "interrupted")
            } else {
                e
            }
        }
    }

    override suspend fun delete(id: SummaryId) {
        entities.remove(id)
    }

    private fun update(
        id: SummaryId,
        change: (SummaryEntity) -> SummaryEntity,
    ) {
        val current = entities[id] ?: return
        val updated = change(current)
        entities[id] = updated
        statusHistory += updated.status
    }
}

class FakeTranscriptionProvider : TranscriptionProvider {
    var transcription: TranscriptionDto? = null

    override suspend fun find(
        transcriptionId: TranscriptionId,
        userId: UserId,
    ): TranscriptionDto? = transcription?.takeIf { it.id == transcriptionId.value }
}

class FakeTranscriptionRepository : TranscriptionRepository {
    val entities = mutableMapOf<TranscriptionId, TranscriptionEntity>()
    val segments = mutableMapOf<TranscriptionId, List<NewSegment>>()
    val statusHistory = mutableListOf<TranscriptionJobStatus>()

    override suspend fun save(t: NewTranscription): TranscriptionEntity {
        val entity =
            TranscriptionEntity(
                id = TranscriptionId(Uuid.random()),
                recordingId = t.recordingId,
                status = TranscriptionJobStatus.queued,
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
        statusHistory += entity.status
        return entity
    }

    override suspend fun findById(id: TranscriptionId): TranscriptionEntity? = entities[id]

    override suspend fun markProcessing(id: TranscriptionId) {
        update(id) {
            it.copy(
                status = TranscriptionJobStatus.processing,
                attempts = it.attempts + 1,
                startedAt = Clock.System.now(),
            )
        }
    }

    override suspend fun markDone(
        id: TranscriptionId,
        fullText: String,
        segments: List<NewSegment>,
    ) {
        this.segments[id] = segments
        update(id) { it.copy(status = TranscriptionJobStatus.done, fullText = fullText, finishedAt = Clock.System.now()) }
    }

    override suspend fun markFailed(
        id: TranscriptionId,
        message: String,
    ) {
        update(id) {
            it.copy(
                status = TranscriptionJobStatus.failed,
                errorMessage = message,
                finishedAt = Clock.System.now(),
            )
        }
    }

    override suspend fun failInterrupted() {
        entities.replaceAll { _, e ->
            if (e.status == TranscriptionJobStatus.queued || e.status == TranscriptionJobStatus.processing) {
                e.copy(status = TranscriptionJobStatus.failed)
            } else {
                e
            }
        }
    }

    override suspend fun findByRecordingId(recordingId: RecordingId): List<TranscriptionEntity> =
        entities.values.filter { it.recordingId == recordingId }

    override suspend fun findSegments(id: TranscriptionId): List<SegmentEntity> =
        segments[id].orEmpty().mapIndexed { index, s -> SegmentEntity(index, s.startMs, s.endMs, s.text, null, null) }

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
        if (current.status != TranscriptionJobStatus.failed) return null
        val updated =
            current.copy(
                status = TranscriptionJobStatus.queued,
                model = model,
                errorMessage = null,
                startedAt = null,
                finishedAt = null,
            )
        entities[id] = updated
        return updated
    }

    private fun update(
        id: TranscriptionId,
        change: (TranscriptionEntity) -> TranscriptionEntity,
    ) {
        val current = entities[id] ?: return
        val updated = change(current)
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

class FakeSummaryQueue : SummaryQueue {
    val jobs = mutableListOf<SummaryJob>()
    var failure: RuntimeException? = null

    override suspend fun publish(job: SummaryJob) {
        failure?.let { throw it }
        jobs += job
    }
}

class FakeFileStorage(
    override val bucket: String = "recordings",
) : FileStorage {
    val objects = mutableMapOf<String, ByteArray>()
    val contentTypes = mutableMapOf<String, String>()
    val deleted = mutableListOf<String>()

    override fun ensureBucket() {}

    override suspend fun upload(
        key: String,
        input: InputStream,
        contentType: String,
    ): StoredObject {
        val bytes = input.readBytes()
        objects[key] = bytes
        contentTypes[key] = contentType
        return StoredObject(key, bytes.size.toLong(), "sha-of-$key")
    }

    override suspend fun delete(key: String) {
        objects.remove(key)
        deleted += key
    }

    override suspend fun exists(key: String): Boolean = key in objects

    override suspend fun open(key: String): InputStream = objects.getValue(key).inputStream()

    override suspend fun downloadUrl(
        key: String,
        ttl: Duration,
    ): String = "https://storage.test/$bucket/$key?ttl=${ttl.inWholeSeconds}"
}

class FakeRecordingRepository : RecordingRepository {
    val saved = mutableListOf<NewRecording>()
    private val entities = mutableMapOf<RecordingId, Pair<UserId, RecordingEntity>>()

    override suspend fun save(rec: NewRecording): RecordingEntity {
        val now = Clock.System.now()
        val entity =
            RecordingEntity(
                id = rec.id,
                title = rec.title,
                originalFileName = rec.originalFilename,
                mimeType = rec.mimeType,
                sizeBytes = rec.sizeBytes,
                durationMs = null,
                storageBucket = rec.storageBucket,
                storageKey = rec.storageKey,
                checksumSha256 = rec.checksumSha256,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
            )
        saved += rec
        entities[rec.id] = rec.userId to entity
        return entity
    }

    override suspend fun findById(id: RecordingId): RecordingEntity? = entities[id]?.second

    override suspend fun findById(
        id: RecordingId,
        userId: UserId,
    ): RecordingEntity? = entities[id]?.takeIf { it.first == userId }?.second

    override suspend fun findAll(): List<RecordingEntity> = entities.values.map { it.second }

    override suspend fun findByUser(
        userId: UserId,
        includeDeleted: Boolean,
    ): List<RecordingEntity> =
        entities.values
            .filter { it.first == userId }
            .map { it.second }
            .filter { includeDeleted || it.deletedAt == null }

    override suspend fun rename(
        id: RecordingId,
        title: String,
    ) {
        val pair = entities[id] ?: return
        entities[id] = pair.first to pair.second.copy(title = title)
    }

    override suspend fun softDelete(id: RecordingId) {
        val pair = entities[id] ?: return
        entities[id] = pair.first to pair.second.copy(deletedAt = Clock.System.now())
    }

    override suspend fun delete(id: RecordingId) {
        entities.remove(id)
    }
}

fun mockHttpClient(handler: MockRequestHandler) =
    HttpClient(MockEngine(handler)) {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }
