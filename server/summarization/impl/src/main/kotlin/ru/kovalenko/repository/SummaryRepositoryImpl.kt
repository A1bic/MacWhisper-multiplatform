package ru.kovalenko.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.repository.entity.NewSummary
import ru.kovalenko.repository.entity.SummaryEntity
import ru.kovalenko.repository.entity.toEntity
import ru.kovalenko.summarization.jooq.enums.JobStatus
import ru.kovalenko.summarization.jooq.tables.references.SUMMARIES
import java.time.OffsetDateTime
import kotlin.uuid.toJavaUuid

class SummaryRepositoryImpl(
    private val dsl: DSLContext,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : SummaryRepository {
    override suspend fun save(s: NewSummary): SummaryEntity =
        withContext(io) {
            dsl
                .insertInto(SUMMARIES)
                .set(SUMMARIES.TRANSCRIPTION_ID, s.transcriptionId.value.toJavaUuid())
                .set(SUMMARIES.KIND, s.kind)
                .set(SUMMARIES.MODEL, s.model)
                .set(SUMMARIES.PROMPT, s.prompt)
                .returning()
                .fetchSingle()
                .toEntity()
        }

    override suspend fun findById(id: SummaryId): SummaryEntity? =
        withContext(io) {
            dsl
                .selectFrom(SUMMARIES)
                .where(SUMMARIES.ID.eq(id.value.toJavaUuid()))
                .fetchOne()
                ?.toEntity()
        }

    override suspend fun findByTranscriptionId(transcriptionId: TranscriptionId): List<SummaryEntity> =
        withContext(io) {
            dsl
                .selectFrom(SUMMARIES)
                .where(SUMMARIES.TRANSCRIPTION_ID.eq(transcriptionId.value.toJavaUuid()))
                .orderBy(SUMMARIES.CREATED_AT.desc())
                .fetch()
                .map { it.toEntity() }
        }

    override suspend fun markProcessing(id: SummaryId): Unit =
        withContext(io) {
            dsl
                .update(SUMMARIES)
                .set(SUMMARIES.STATUS, JobStatus.processing)
                .where(SUMMARIES.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun markDone(
        id: SummaryId,
        content: String,
    ): Unit =
        withContext(io) {
            dsl
                .update(SUMMARIES)
                .set(SUMMARIES.STATUS, JobStatus.done)
                .set(SUMMARIES.CONTENT, content)
                .set(SUMMARIES.FINISHED_AT, OffsetDateTime.now())
                .where(SUMMARIES.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun markFailed(
        id: SummaryId,
        message: String,
    ): Unit =
        withContext(io) {
            dsl
                .update(SUMMARIES)
                .set(SUMMARIES.STATUS, JobStatus.failed)
                .set(SUMMARIES.ERROR_MESSAGE, message.take(1000))
                .set(SUMMARIES.FINISHED_AT, OffsetDateTime.now())
                .where(SUMMARIES.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun failInterrupted(): Unit =
        withContext(io) {
            dsl
                .update(SUMMARIES)
                .set(SUMMARIES.STATUS, JobStatus.failed)
                .set(SUMMARIES.ERROR_MESSAGE, "Сервер был перезапущен, запустите суммаризацию заново")
                .set(SUMMARIES.FINISHED_AT, OffsetDateTime.now())
                .where(SUMMARIES.STATUS.`in`(JobStatus.queued, JobStatus.processing))
                .execute()
        }

    override suspend fun delete(id: SummaryId): Unit =
        withContext(io) {
            dsl
                .deleteFrom(SUMMARIES)
                .where(SUMMARIES.ID.eq(id.value.toJavaUuid()))
                .execute()
        }
}
