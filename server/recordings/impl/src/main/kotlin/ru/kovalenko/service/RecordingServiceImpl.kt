package ru.kovalenko.service

import ru.kovalenko.api.FileStorage
import ru.kovalenko.dto.DownloadLinkDto
import ru.kovalenko.dto.RecordingPageDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.operations.AddRecording
import ru.kovalenko.operations.DeleteRecording
import ru.kovalenko.operations.DownloadRecording
import ru.kovalenko.operations.GetAllRecordings
import ru.kovalenko.operations.GetRecording
import ru.kovalenko.operations.RenameRecording
import ru.kovalenko.operations.StreamRecording
import ru.kovalenko.repository.RecordingRepository
import ru.kovalenko.repository.entity.NewRecording
import ru.kovalenko.repository.entity.RecordingEntity
import ru.kovalenko.repository.entity.toDto
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.uuid.Uuid

class RecordingServiceImpl(
    private val recordingStorage: FileStorage,
    private val recordingRepository: RecordingRepository,
) : RecordingService {
    override suspend fun save(request: AddRecording.Request): AddRecording.Response {
        val recordingId = RecordingId(Uuid.random())
        val key = "users/${request.userId.value}/recordings/${recordingId.value}"

        val stored = recordingStorage.upload(key, request.content, request.mimeType)

        val saved =
            try {
                recordingRepository.save(
                    NewRecording(
                        id = recordingId,
                        userId = request.userId,
                        title = request.title,
                        originalFilename = request.originalFilename,
                        mimeType = request.mimeType,
                        sizeBytes = stored.sizeBytes,
                        checksumSha256 = stored.sha256,
                        storageBucket = recordingStorage.bucket,
                        storageKey = key,
                    ),
                )
            } catch (e: Exception) {
                recordingStorage.delete(key)
                throw e
            }

        return AddRecording.Response.Success(saved.toDto())
    }

    override suspend fun delete(request: DeleteRecording.Request): DeleteRecording.Response {
        recordingRepository.findById(request.recordingId, request.userId)
            ?: return DeleteRecording.Response.NotFound("Recording not found")
        recordingRepository.softDelete(request.recordingId)
        return DeleteRecording.Response.Success
    }

    override suspend fun getAll(request: GetAllRecordings.Request): GetAllRecordings.Response {
        val entities =
            recordingRepository
                .findByUser(request.userId, request.updatedSince != null)
                .asSequence()
                .filter { it.title.contains(request.q ?: "", ignoreCase = true) }
                .sortedWith(comparator(request.sort))
                .take(request.limit)
                .toList()
        val page =
            RecordingPageDto(
                items = entities.map { it.toDto() },
                nextCursor = null,
                serverTime = Clock.System.now(),
            )
        return GetAllRecordings.Response.Success(page)
    }

    override suspend fun get(request: GetRecording.Request): GetRecording.Response {
        val entity =
            recordingRepository.findById(request.recordingId, request.userId)
                ?: return GetRecording.Response.NotFound("Recording not found")
        return GetRecording.Response.Success(entity.toDto())
    }

    override suspend fun rename(request: RenameRecording.Request): RenameRecording.Response {
        val entity =
            recordingRepository.findById(request.recordingId, request.userId)
                ?: return RenameRecording.Response.NotFound("Recording not found")
        recordingRepository.rename(entity.id, request.title)
        return RenameRecording.Response.Success(entity.copy(title = request.title).toDto())
    }

    override suspend fun download(request: DownloadRecording.Request): DownloadRecording.Response {
        val rec =
            recordingRepository.findById(request.recordingId, request.userId)
                ?: return DownloadRecording.Response.NotFound("Recording not found")

        val ttl = 15.minutes
        val downloadLinkDto =
            DownloadLinkDto(
                url = recordingStorage.downloadUrl(rec.storageKey, ttl),
                expiresAt = Clock.System.now() + ttl,
                mimeType = rec.mimeType,
                sizeBytes = rec.sizeBytes,
            )
        return DownloadRecording.Response.Success(downloadLinkDto)
    }

    override suspend fun stream(request: StreamRecording.Request): StreamRecording.Response {
        val rec =
            recordingRepository.findById(request.recordingId, request.userId)
                ?: return StreamRecording.Response.NotFound("Recording not found")
        return StreamRecording.Response.Success(
            stream = recordingStorage.open(rec.storageKey),
            mimeType = rec.mimeType,
            filename = rec.originalFileName ?: "recording",
            sizeBytes = rec.sizeBytes,
        )
    }

    private fun comparator(sort: String): Comparator<RecordingEntity> =
        when (sort) {
            "createdAt" -> compareBy { it.createdAt }
            "-createdAt" -> compareByDescending { it.createdAt }
            "updatedAt" -> compareBy { it.updatedAt }
            "-updatedAt" -> compareByDescending { it.updatedAt }
            "title" -> compareBy { it.title.lowercase() }
            else -> compareByDescending { it.createdAt }
        }
}
