package ru.kovalenko

import ru.kovalenko.dto.RecordingDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId
import java.io.InputStream

interface RecordingProvider {
    suspend fun find(
        recordingId: RecordingId,
        userId: UserId,
    ): RecordingDto?

    suspend fun openAudio(
        recordingId: RecordingId,
        userId: UserId,
    ): InputStream
}
