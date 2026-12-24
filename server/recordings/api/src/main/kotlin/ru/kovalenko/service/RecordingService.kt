package ru.kovalenko.service

import ru.kovalenko.operations.AddRecording
import ru.kovalenko.operations.DeleteRecording
import ru.kovalenko.operations.DownloadRecording
import ru.kovalenko.operations.GetAllRecordings
import ru.kovalenko.operations.GetRecording
import ru.kovalenko.operations.RenameRecording
import ru.kovalenko.operations.StreamRecording

interface RecordingService {
    suspend fun save(request: AddRecording.Request): AddRecording.Response

    suspend fun delete(request: DeleteRecording.Request): DeleteRecording.Response

    suspend fun getAll(request: GetAllRecordings.Request): GetAllRecordings.Response

    suspend fun get(request: GetRecording.Request): GetRecording.Response

    suspend fun rename(request: RenameRecording.Request): RenameRecording.Response

    suspend fun download(request: DownloadRecording.Request): DownloadRecording.Response

    suspend fun stream(request: StreamRecording.Request): StreamRecording.Response
}
