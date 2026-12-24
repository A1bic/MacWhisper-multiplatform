package ru.kovalenko

import io.grpc.Status
import io.ktor.server.application.Application
import io.ktor.server.application.serverConfig
import io.ktor.server.config.ConfigLoader
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.UserId
import ru.kovalenko.infrastructure.database
import ru.kovalenko.infrastructure.minioClient
import ru.kovalenko.operations.GetRecording
import ru.kovalenko.recording.v1.GetRecordingRequest
import ru.kovalenko.recording.v1.GetRecordingResponse
import ru.kovalenko.recording.v1.getRecordingResponse
import ru.kovalenko.recordings.v1.RecordingsServiceGrpcKt
import ru.kovalenko.service.RecordingService
import kotlin.uuid.Uuid

class RecordingsGrpcService(
    private val recordingService: RecordingService,
) : RecordingsServiceGrpcKt.RecordingsServiceCoroutineImplBase() {
    override suspend fun getRecording(request: GetRecordingRequest): GetRecordingResponse {
        val req =
            GetRecording.Request(
                userId = UserId(Uuid.parse(request.userId)),
                recordingId = RecordingId(Uuid.parse(request.recordingId)),
            )

        return when (val response = recordingService.get(req)) {
            is GetRecording.Response.Success -> {
                getRecordingResponse {
                    id = response.dto.id.toString()
                    title = response.dto.title
                    response.dto.originalFileName?.let { originalFileName = it }
                    mimeType = response.dto.mimeType
                    sizeBytes = response.dto.sizeBytes.toInt()
                    response.dto.durationMs?.let { durationMs = it.toInt() }
                    response.dto.checksumSha256?.let { checksumSha256 = it }
                    response.dto.latestTranscription?.let {
                        lastestTranscription
                    }
                }
            }

            is GetRecording.Response.NotFound -> {
                throw Status.NOT_FOUND.withDescription(response.message).asException()
            }
        }
    }
}

fun main() {
    val profile = System.getenv("APP_ENV") ?: "development"
    val env =
        applicationEnvironment {
            config = ConfigLoader.loadAll("application.yaml", "application-$profile.yaml")
        }
    embeddedServer(
        factory = Netty,
        rootConfig =
            serverConfig(env) {
                module(Application::recordingsServerModule)
            },
        configure = {
            connector {
                port =
                    env.config
                        .property("ktor.deployment.port")
                        .getString()
                        .toInt()
            }
        },
    ).start(wait = true)
}

fun Application.recordingsServerModule() {
    configureHealthRouting()
    configureSerialization()
    configureErrorHandling()
    configureSecurity(jwtConfig())
    val database = database()
    val minio = minioClient()
    recordingsModule(database, minio)
}
