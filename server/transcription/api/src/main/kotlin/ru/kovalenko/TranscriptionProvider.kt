package ru.kovalenko

import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId

interface TranscriptionProvider {
    suspend fun find(
        transcriptionId: TranscriptionId,
        userId: UserId,
    ): TranscriptionDto?
}
