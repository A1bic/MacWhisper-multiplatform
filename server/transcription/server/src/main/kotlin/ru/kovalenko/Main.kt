package ru.kovalenko

import io.grpc.ServerBuilder
import io.grpc.Status
import io.ktor.server.config.ConfigLoader
import kotlinx.coroutines.runBlocking
import ru.kovalenko.dto.RecordingDto
import ru.kovalenko.helpers.toProto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.infrastructure.database
import ru.kovalenko.infrastructure.httpClient
import ru.kovalenko.operations.GetTranscription
import ru.kovalenko.repository.TranscriptionRepositoryImpl
import ru.kovalenko.services.TranscriptionService
import ru.kovalenko.services.TranscriptionServiceImpl
import ru.kovalenko.shared.v1.TranscriptionStatus
import ru.kovalenko.transcription.jooq.TranscriptionSchema
import ru.kovalenko.transcription.v1.GetTranscriptionRequest
import ru.kovalenko.transcription.v1.GetTranscriptionResponse
import ru.kovalenko.transcription.v1.TranscriptionServiceGrpcKt
import ru.kovalenko.transcription.v1.getTranscriptionResponse
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

class TranscriptionGrpcService(
    private val transcriptionService: TranscriptionService,
) : TranscriptionServiceGrpcKt.TranscriptionServiceCoroutineImplBase() {
    override suspend fun getTranscription(request: GetTranscriptionRequest): GetTranscriptionResponse {
        val req =
            GetTranscription.Request(
                userId = UserId(Uuid.parse(request.userId)),
                transcriptionId = TranscriptionId(Uuid.parse(request.transcriptionId)),
            )
        return when (val response = transcriptionService.getTranscription(req)) {
            is GetTranscription.Response.Success -> {
                getTranscriptionResponse {
                    id = response.dto.id.toString()
                    recordingId = response.dto.recordingId.toString()
                    status = TranscriptionStatus.valueOf(response.dto.status.name)
                    model = response.dto.model
                    response.dto.language?.let { language = it }
                    response.dto.fullText?.let { fullText = it }
                    response.dto.errorMessage?.let { errorMessage = it }
                    attempts = response.dto.attempts
                    createdAt = response.dto.createdAt.toProto()
                    response.dto.startedAt?.let { startedAt = it.toProto() }
                    response.dto.finishedAt?.let { finishedAt = it.toProto() }
                }
            }

            is GetTranscription.Response.NotFound -> {
                throw Status.NOT_FOUND.withDescription(response.message).asException()
            }

            is GetTranscription.Response.Failure -> {
                throw Status.UNKNOWN.withDescription(response.message).asException()
            }
        }
    }
}

fun main() {
    val profile = System.getenv("APP_ENV") ?: "development"
    val config = ConfigLoader.loadAll("application.yaml", "application-$profile.yaml")

    val database = database(config)
    val httpClient = httpClient()
    val recordings: RecordingProvider = recordingsStub()

    database.migrate(TranscriptionSchema.TRANSCRIPTION_SCHEMA.name)
    val repository = TranscriptionRepositoryImpl(database.dsl)
    runBlocking { repository.failInterrupted() }

    val bootstrapServers = config.propertyOrNull("kafka.bootstrapServers")?.getString() ?: "localhost:29092"
    val topic = config.propertyOrNull("kafka.topic")?.getString() ?: "transcription.jobs"
    val partitions = config.propertyOrNull("kafka.partitions")?.getString()?.toInt() ?: 3
    val queue = TranscriptionQueueImpl(bootstrapServers, topic)
    queue.ensureTopic(partitions)

    val service = TranscriptionServiceImpl(repository, recordings, queue)

    val grpcPort = config.property("grpc.port").getString().toInt()
    val server =
        ServerBuilder
            .forPort(grpcPort)
            .addService(TranscriptionGrpcService(service))
            .build()
            .start()

    Runtime.getRuntime().addShutdownHook(
        Thread {
            server.shutdown()
            server.awaitTermination(30, TimeUnit.SECONDS)
            queue.close()
            httpClient.close()
            database.close()
        },
    )

    server.awaitTermination()
}

// TODO: заменить на gRPC-клиент recordings-сервиса, когда тот появится.
// Пока transcription не может проверить наличие записи и открыть аудио.
private fun recordingsStub(): RecordingProvider =
    object : RecordingProvider {
        override suspend fun find(
            recordingId: RecordingId,
            userId: UserId,
        ): RecordingDto? = TODO("recordings gRPC-клиент ещё не реализован")

        override suspend fun openAudio(recordingId: RecordingId): InputStream = TODO("recordings gRPC-клиент ещё не реализован")
    }
