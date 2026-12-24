package ru.kovalenko.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jooq.DSLContext
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId
import ru.kovalenko.recordings.jooq.tables.references.RECORDINGS
import ru.kovalenko.repository.entity.NewRecording
import ru.kovalenko.repository.entity.RecordingEntity
import ru.kovalenko.repository.entity.toEntity
import java.time.OffsetDateTime
import kotlin.uuid.toJavaUuid

class RecordingRepositoryImpl(
    private val dsl: DSLContext,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : RecordingRepository {
    override suspend fun save(rec: NewRecording): RecordingEntity =
        withContext(io) {
            dsl
                .insertInto(RECORDINGS)
                .set(RECORDINGS.ID, rec.id.value.toJavaUuid())
                .set(RECORDINGS.USER_ID, rec.userId.value.toJavaUuid())
                .set(RECORDINGS.TITLE, rec.title)
                .set(RECORDINGS.ORIGINAL_FILENAME, rec.originalFilename)
                .set(RECORDINGS.MIME_TYPE, rec.mimeType)
                .set(RECORDINGS.SIZE_BYTES, rec.sizeBytes)
                .set(RECORDINGS.CHECKSUM_SHA256, rec.checksumSha256)
                .set(RECORDINGS.STORAGE_BUCKET, rec.storageBucket)
                .set(RECORDINGS.STORAGE_KEY, rec.storageKey)
                .returning()
                .fetchSingle()
                .toEntity()
        }

    override suspend fun findById(id: RecordingId): RecordingEntity? =
        withContext(io) {
            dsl
                .selectFrom(RECORDINGS)
                .where(RECORDINGS.ID.eq(id.value.toJavaUuid()))
                .fetchOne()
                ?.toEntity()
        }

    override suspend fun findById(
        id: RecordingId,
        userId: UserId,
    ): RecordingEntity? =
        withContext(io) {
            dsl
                .selectFrom(RECORDINGS)
                .where(RECORDINGS.ID.eq(id.value.toJavaUuid()))
                .and(RECORDINGS.USER_ID.eq(userId.value.toJavaUuid()))
                .and(RECORDINGS.DELETED_AT.isNull)
                .fetchOne()
                ?.toEntity()
        }

    override suspend fun findAll(): List<RecordingEntity> =
        withContext(io) {
            dsl
                .selectFrom(RECORDINGS)
                .fetch()
                .map { it.toEntity() }
        }

    override suspend fun findByUser(
        userId: UserId,
        includeDeleted: Boolean,
    ): List<RecordingEntity> =
        withContext(io) {
            var condition = RECORDINGS.USER_ID.eq(userId.value.toJavaUuid())
            if (!includeDeleted) {
                condition = condition.and(RECORDINGS.DELETED_AT.isNull)
            }
            dsl
                .selectFrom(RECORDINGS)
                .where(condition)
                .fetch()
                .map { it.toEntity() }
        }

    override suspend fun rename(
        id: RecordingId,
        title: String,
    ): Unit =
        withContext(io) {
            dsl
                .update(RECORDINGS)
                .set(RECORDINGS.TITLE, title)
                .set(RECORDINGS.UPDATED_AT, OffsetDateTime.now())
                .where(RECORDINGS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun softDelete(id: RecordingId): Unit =
        withContext(io) {
            val now = OffsetDateTime.now()
            dsl
                .update(RECORDINGS)
                .set(RECORDINGS.DELETED_AT, now)
                .set(RECORDINGS.UPDATED_AT, now)
                .where(RECORDINGS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }

    override suspend fun delete(id: RecordingId): Unit =
        withContext(io) {
            dsl
                .deleteFrom(RECORDINGS)
                .where(RECORDINGS.ID.eq(id.value.toJavaUuid()))
                .execute()
        }
}
