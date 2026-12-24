package ru.kovalenko.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import org.jooq.impl.DSL
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.repository.entity.NewSegment
import ru.kovalenko.repository.entity.NewTranscription
import ru.kovalenko.repository.entity.SegmentEntity
import ru.kovalenko.repository.entity.TranscriptionEntity
import ru.kovalenko.repository.entity.toEntity
import ru.kovalenko.transcription.jooq.enums.JobStatus
import ru.kovalenko.transcription.jooq.tables.references.TRANSCRIPTIONS
import ru.kovalenko.transcription.jooq.tables.references.TRANSCRIPT_SEGMENTS
import java.time.OffsetDateTime
import kotlin.uuid.toJavaUuid

class TranscriptionRepositoryImpl(
    private val dsl: DSLContext,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : TranscriptionRepository {
    override suspend fun save(t: NewTranscription): TranscriptionEntity =
        withContext(io) {
            dsl
                .insertInto(TRANSCRIPTIONS)
                .set(TRANSCRIPTIONS.RECORDING_ID, t.recordingId.value.toJavaUuid())
                .set(TRANSCRIPTIONS.MODEL, t.model)
                .set(TRANSCRIPTIONS.LANGUAGE, t.language)
                .returning()
                .fetchSingle()
                .toEntity()
        }

    override suspend fun findById(id: TranscriptionId): TranscriptionEntity? =
        withContext(io) {
            dsl
                .selectFrom(TRANSCRIPTIONS)
                .where(TRANSCRIPTIONS.ID.eq(id.value.toJavaUuid()))
                .fetchOne()
                ?.toEntity()
        }

    override suspend fun markProcessing(id: TranscriptionId): Unit =
        withContext(io) {
            dsl
                .update(TRANSCRIPTIONS)
                .set(TRANSCRIPTIONS.STARTED_AT, OffsetDateTime.now())
                .set(TRANSCRIPTIONS.ATTEMPTS, TRANSCRIPTIONS.ATTEMPTS.plus(1))
                .set(TRANSCRIPTIONS.STATUS, JobStatus.processing)
                .where(TRANSCRIPTIONS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun markFailed(
        id: TranscriptionId,
        message: String,
    ): Unit =
        withContext(io) {
            dsl
                .update(TRANSCRIPTIONS)
                .set(TRANSCRIPTIONS.STATUS, JobStatus.failed)
                .set(TRANSCRIPTIONS.ERROR_MESSAGE, message.take(1000))
                .set(TRANSCRIPTIONS.FINISHED_AT, OffsetDateTime.now())
                .where(TRANSCRIPTIONS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun markDone(
        id: TranscriptionId,
        fullText: String,
        segments: List<NewSegment>,
    ): Unit =
        withContext(io) {
            dsl.transaction { cfg ->
                val tx = DSL.using(cfg)
                tx
                    .update(TRANSCRIPTIONS)
                    .set(TRANSCRIPTIONS.STATUS, JobStatus.done)
                    .set(TRANSCRIPTIONS.FULL_TEXT, fullText)
                    .set(TRANSCRIPTIONS.FINISHED_AT, OffsetDateTime.now())
                    .where(TRANSCRIPTIONS.ID.eq(id.value.toJavaUuid()))
                    .execute()
                if (segments.isNotEmpty()) {
                    tx
                        .batchInsert(
                            segments.mapIndexed { index, s ->
                                tx.newRecord(TRANSCRIPT_SEGMENTS).apply {
                                    transcriptionId = id.value.toJavaUuid()
                                    seq = index
                                    startMs = s.startMs
                                    endMs = s.endMs
                                    text = s.text
                                }
                            },
                        ).execute()
                }
            }
        }

    override suspend fun failInterrupted(): Unit =
        withContext(io) {
            dsl
                .update(TRANSCRIPTIONS)
                .set(TRANSCRIPTIONS.STATUS, JobStatus.failed)
                .set(TRANSCRIPTIONS.ERROR_MESSAGE, "Сервер был перезапущен, запустите расшифровку заново")
                .set(TRANSCRIPTIONS.FINISHED_AT, OffsetDateTime.now())
                .where(TRANSCRIPTIONS.STATUS.`in`(JobStatus.queued, JobStatus.processing))
                .execute()
        }

    override suspend fun findByRecordingId(recordingId: RecordingId): List<TranscriptionEntity> =
        withContext(io) {
            dsl
                .selectFrom(TRANSCRIPTIONS)
                .where(TRANSCRIPTIONS.RECORDING_ID.eq(recordingId.value.toJavaUuid()))
                .orderBy(TRANSCRIPTIONS.CREATED_AT.desc())
                .fetch()
                .map { it.toEntity() }
        }

    override suspend fun updateFullText(
        id: TranscriptionId,
        fullText: String,
    ): Unit =
        withContext(io) {
            dsl
                .update(TRANSCRIPTIONS)
                .set(TRANSCRIPTIONS.FULL_TEXT, fullText)
                .where(TRANSCRIPTIONS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun delete(id: TranscriptionId): Unit =
        withContext(io) {
            dsl
                .deleteFrom(TRANSCRIPTIONS)
                .where(TRANSCRIPTIONS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun findSegments(id: TranscriptionId): List<SegmentEntity> =
        withContext(io) {
            dsl
                .selectFrom(TRANSCRIPT_SEGMENTS)
                .where(TRANSCRIPT_SEGMENTS.TRANSCRIPTION_ID.eq(id.value.toJavaUuid()))
                .orderBy(TRANSCRIPT_SEGMENTS.SEQ)
                .fetch()
                .map { it.toEntity() }
        }

    override suspend fun requeue(
        id: TranscriptionId,
        model: String,
    ): TranscriptionEntity? =
        withContext(io) {
            dsl
                .update(TRANSCRIPTIONS)
                .set(TRANSCRIPTIONS.STATUS, JobStatus.queued)
                .set(TRANSCRIPTIONS.MODEL, model)
                .setNull(TRANSCRIPTIONS.ERROR_MESSAGE)
                .setNull(TRANSCRIPTIONS.STARTED_AT)
                .setNull(TRANSCRIPTIONS.FINISHED_AT)
                .where(TRANSCRIPTIONS.ID.eq(id.value.toJavaUuid()))
                .and(TRANSCRIPTIONS.STATUS.eq(JobStatus.failed))
                .returning()
                .fetchOne()
                ?.toEntity()
        }
}
