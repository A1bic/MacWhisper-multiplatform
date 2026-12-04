package ru.kovalenko.repository

import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.repository.entity.NewSummary
import ru.kovalenko.repository.entity.SummaryEntity

interface SummaryRepository {
    suspend fun save(s: NewSummary): SummaryEntity

    suspend fun findById(id: SummaryId): SummaryEntity?

    suspend fun findByTranscriptionId(transcriptionId: TranscriptionId): List<SummaryEntity>

    suspend fun markProcessing(id: SummaryId)

    suspend fun markDone(
        id: SummaryId,
        content: String,
    )

    suspend fun markFailed(
        id: SummaryId,
        message: String,
    )

    suspend fun failInterrupted()

    suspend fun delete(id: SummaryId)
}
