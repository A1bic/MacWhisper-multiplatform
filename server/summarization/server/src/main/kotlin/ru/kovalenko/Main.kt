package ru.kovalenko

import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.serverConfig
import io.ktor.server.config.ConfigLoader
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import ru.kovalenko.config.string
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.dto.TranscriptionStatus
import ru.kovalenko.helpers.toInstant
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.infrastructure.database
import ru.kovalenko.infrastructure.httpClient
import ru.kovalenko.transcription.v1.GetTranscriptionResponse
import kotlin.uuid.Uuid

class GrpcTranscriptionProvider(
    private val client: TranscriptionClient,
) : TranscriptionProvider {
    override suspend fun find(
        transcriptionId: TranscriptionId,
        userId: UserId,
    ): TranscriptionDto? = client.findTranscription(transcriptionId, userId)?.toDto()
}

fun GetTranscriptionResponse.toDto(): TranscriptionDto =
    TranscriptionDto(
        id = Uuid.parse(id),
        recordingId = Uuid.parse(recordingId),
        status = TranscriptionStatus.valueOf(status.name),
        model = model,
        language = if (hasLanguage()) language else null,
        fullText = if (hasFullText()) fullText else null,
        errorMessage = if (hasErrorMessage()) errorMessage else null,
        attempts = attempts,
        createdAt = createdAt.toInstant(),
        startedAt = if (hasStartedAt()) startedAt.toInstant() else null,
        finishedAt = if (hasFinishedAt()) finishedAt.toInstant() else null,
    )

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
                module(Application::summarizationServerModule)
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

fun Application.summarizationServerModule() {
    configureHealthRouting()

    val client =
        TranscriptionClient.create(
            environment.config.property("transcription.grpc.host").getString(),
            environment.config
                .property("transcription.grpc.port")
                .getString()
                .toInt(),
            deadlineMs = environment.config.string("transcription.grpc.deadlineMs")?.toLong() ?: 5_000,
            maxAttempts = environment.config.string("transcription.grpc.retry.maxAttempts")?.toInt() ?: 3,
        )
    monitor.subscribe(ApplicationStopped) { client.close() }

    summarizationServerModule(GrpcTranscriptionProvider(client))
}

fun Application.summarizationServerModule(transcriptions: TranscriptionProvider) {
    configureSerialization()
    configureErrorHandling()
    configureSecurity(jwtConfig())
    val database = database()
    val client = httpClient()
    summarizationModule(database, client, transcriptions)
}
