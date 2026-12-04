package ru.kovalenko.repository

import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.entity.NewRecording
import ru.kovalenko.repository.entity.RecordingEntity

interface RecordingRepository {
    suspend fun save(rec: NewRecording): RecordingEntity

    suspend fun findById(id: RecordingId): RecordingEntity?

    suspend fun findById(
        id: RecordingId,
        userId: UserId,
    ): RecordingEntity?

    suspend fun findAll(): List<RecordingEntity>

    suspend fun findByUser(
        userId: UserId,
        includeDeleted: Boolean,
    ): List<RecordingEntity>

    suspend fun rename(
        id: RecordingId,
        title: String,
    )

    suspend fun softDelete(id: RecordingId)

    suspend fun delete(id: RecordingId)
}
