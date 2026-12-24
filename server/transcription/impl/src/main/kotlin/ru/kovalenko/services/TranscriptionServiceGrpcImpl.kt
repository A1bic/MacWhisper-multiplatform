package ru.kovalenko.services

import ru.kovalenko.TranscriptionClient
import ru.kovalenko.operations.DeleteTranscription
import ru.kovalenko.operations.EditTranscription
import ru.kovalenko.operations.ExportTranscription
import ru.kovalenko.operations.GetAllTranscriptions
import ru.kovalenko.operations.GetSegments
import ru.kovalenko.operations.GetTranscription
import ru.kovalenko.operations.QueueTranscription
import ru.kovalenko.operations.RetryTranscription

class TranscriptionServiceGrpcImpl(
    private val client: TranscriptionClient,
) : TranscriptionService {
    override suspend fun getTranscription(req: GetTranscription.Request): GetTranscription.Response {
        TODO("Not yet implemented")
    }

    override suspend fun getAllTranscriptions(req: GetAllTranscriptions.Request): GetAllTranscriptions.Response {
        TODO("Not yet implemented")
    }

    override suspend fun getSegments(req: GetSegments.Request): GetSegments.Response {
        TODO("Not yet implemented")
    }

    override suspend fun queueTranscription(req: QueueTranscription.Request): QueueTranscription.Response {
        TODO("Not yet implemented")
    }

    override suspend fun exportTranscription(req: ExportTranscription.Request): ExportTranscription.Response {
        TODO("Not yet implemented")
    }

    override suspend fun editTranscription(req: EditTranscription.Request): EditTranscription.Response {
        TODO("Not yet implemented")
    }

    override suspend fun deleteTranscription(req: DeleteTranscription.Request): DeleteTranscription.Response {
        TODO("Not yet implemented")
    }

    override suspend fun retryTranscription(req: RetryTranscription.Request): RetryTranscription.Response {
        TODO("Not yet implemented")
    }
}
