package ru.kovalenko.services

import ru.kovalenko.operations.DeleteTranscription
import ru.kovalenko.operations.EditTranscription
import ru.kovalenko.operations.ExportTranscription
import ru.kovalenko.operations.GetAllTranscriptions
import ru.kovalenko.operations.GetSegments
import ru.kovalenko.operations.GetTranscription
import ru.kovalenko.operations.QueueTranscription
import ru.kovalenko.operations.RetryTranscription

interface TranscriptionService {
    suspend fun getTranscription(req: GetTranscription.Request): GetTranscription.Response

    suspend fun getAllTranscriptions(req: GetAllTranscriptions.Request): GetAllTranscriptions.Response

    suspend fun getSegments(req: GetSegments.Request): GetSegments.Response

    suspend fun queueTranscription(req: QueueTranscription.Request): QueueTranscription.Response

    suspend fun exportTranscription(req: ExportTranscription.Request): ExportTranscription.Response

    suspend fun editTranscription(req: EditTranscription.Request): EditTranscription.Response

    suspend fun deleteTranscription(req: DeleteTranscription.Request): DeleteTranscription.Response

    suspend fun retryTranscription(req: RetryTranscription.Request): RetryTranscription.Response
}
