package ru.kovalenko

import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.TranscriptionRepository
import ru.kovalenko.repository.entity.toDto

class TranscriptionProviderImpl(
    private val repository: TranscriptionRepository,
    private val recordings: RecordingProvider,
) : TranscriptionProvider {
    override suspend fun find(
        transcriptionId: TranscriptionId,
        userId: UserId,
    ): TranscriptionDto? {
        val entity = repository.findById(transcriptionId) ?: return null
        recordings.find(entity.recordingId, userId) ?: return null
        return entity.toDto()
    }
}
