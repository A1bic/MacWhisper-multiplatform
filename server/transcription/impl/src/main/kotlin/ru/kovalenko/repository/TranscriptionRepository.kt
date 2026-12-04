package ru.kovalenko.repository

import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.repository.entity.NewSegment
import ru.kovalenko.repository.entity.NewTranscription
import ru.kovalenko.repository.entity.SegmentEntity
import ru.kovalenko.repository.entity.TranscriptionEntity

interface TranscriptionRepository {
    suspend fun save(t: NewTranscription): TranscriptionEntity

    suspend fun findById(id: TranscriptionId): TranscriptionEntity?

    suspend fun markProcessing(id: TranscriptionId)

    suspend fun markDone(
        id: TranscriptionId,
        fullText: String,
        segments: List<NewSegment>,
    )

    suspend fun markFailed(
        id: TranscriptionId,
        message: String,
    )

    suspend fun failInterrupted()

    suspend fun findByRecordingId(recordingId: RecordingId): List<TranscriptionEntity>

    suspend fun findSegments(id: TranscriptionId): List<SegmentEntity>

    suspend fun updateFullText(
        id: TranscriptionId,
        fullText: String,
    )

    suspend fun delete(id: TranscriptionId)

    suspend fun requeue(
        id: TranscriptionId,
        model: String,
    ): TranscriptionEntity?
}
