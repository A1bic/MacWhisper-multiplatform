package ru.kovalenko

import io.grpc.ServerBuilder
import io.grpc.Status
import io.ktor.server.application.Application
import io.ktor.server.application.serverConfig
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.ConfigLoader
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import ru.kovalenko.config.string
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.helpers.toProto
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
import ru.kovalenko.whisper.WhisperClient
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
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

fun Application.transcriptionHttpModule(service: TranscriptionService) {
    configureHealthRouting()
    configureSerialization()
    configureErrorHandling()
    configureSecurity(jwtConfig())
    configureTranscriptionRouting(service)
}

private fun jwtConfig(config: ApplicationConfig): JwtConfig =
    config.config("jwt").let {
        JwtConfig(
            secret = it.property("secret").getString(),
            issuer = it.property("issuer").getString(),
            audience = it.property("audience").getString(),
            realm = it.property("realm").getString(),
            accessTtl =
                it
                    .property("accessTtlMinutes")
                    .getString()
                    .toInt()
                    .minutes,
            refreshTtl =
                it
                    .property("refreshTtlDays")
                    .getString()
                    .toInt()
                    .days,
        )
    }

fun main() {
    val profile = System.getenv("APP_ENV") ?: "development"
    val appConfig = ConfigLoader.loadAll("application.yaml", "application-$profile.yaml")
    val env = applicationEnvironment { config = appConfig }

    val database = database(appConfig)
    val httpClient = httpClient()

    val recordings =
        RecordingsHttpClient(
            httpClient,
            appConfig.string("recordings.baseUrl") ?: "http://localhost:8082",
            jwtConfig(appConfig),
        )

    database.migrate(TranscriptionSchema.TRANSCRIPTION_SCHEMA.name)
    val repository = TranscriptionRepositoryImpl(database.dsl)
    runBlocking { repository.failInterrupted() }

    val bootstrapServers = appConfig.string("kafka.bootstrapServers") ?: "localhost:29092"
    val topic = appConfig.string("kafka.topic") ?: "transcription.jobs"
    val groupId = appConfig.string("kafka.groupId") ?: "transcription-worker"
    val partitions = appConfig.string("kafka.partitions")?.toInt() ?: 3
    val queue = TranscriptionQueueImpl(bootstrapServers, topic)
    queue.ensureTopic(partitions)

    val timeoutMs = appConfig.string("transcription.timeoutMs")?.toLong() ?: 300_000
    val retryMaxAttempts = appConfig.string("transcription.retry.maxAttempts")?.toInt() ?: 3
    val retryBackoffBaseMs = appConfig.string("transcription.retry.backoffBaseMs")?.toLong() ?: 1_000

    val service = TranscriptionServiceImpl(repository, recordings, queue)
    val worker =
        TranscriptionWorker(
            repository,
            recordings,
            WhisperClient(httpClient, timeoutMs),
            RetryPolicy(retryMaxAttempts, retryBackoffBaseMs),
        )
    val consumer = TranscriptionConsumer(bootstrapServers, topic, groupId, worker)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    consumer.start(scope)

    val grpcServer =
        ServerBuilder
            .forPort(appConfig.property("grpc.port").getString().toInt())
            .addService(TranscriptionGrpcService(service))
            .build()
            .start()

    Runtime.getRuntime().addShutdownHook(
        Thread {
            runCatching { grpcServer.shutdown().awaitTermination(30, TimeUnit.SECONDS) }
            runCatching { consumer.close() }
            runCatching { queue.close() }
            runCatching { httpClient.close() }
            runCatching { database.close() }
            runCatching { scope.cancel() }
        },
    )

    embeddedServer(
        factory = Netty,
        rootConfig =
            serverConfig(env) {
                module {
                    transcriptionHttpModule(service)
                }
            },
        configure = {
            connector {
                port = appConfig.property("ktor.deployment.port").getString().toInt()
            }
        },
    ).start(wait = true)
}
