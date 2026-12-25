package ru.kovalenko

import ru.kovalenko.api.FileStorage
import ru.kovalenko.dto.RecordingDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId
import ru.kovalenko.repository.RecordingRepository
import ru.kovalenko.repository.entity.toDto
import java.io.InputStream

class RecordingProviderImpl(
    private val repository: RecordingRepository,
    private val storage: FileStorage,
) : RecordingProvider {
    override suspend fun find(
        recordingId: RecordingId,
        userId: UserId,
    ): RecordingDto? = repository.findById(recordingId, userId)?.toDto()

    override suspend fun openAudio(
        recordingId: RecordingId,
        userId: UserId,
    ): InputStream {
        val entity = repository.findById(recordingId, userId) ?: error("Запись ${recordingId.value} не найдена")
        return storage.open(entity.storageKey)
    }
}
