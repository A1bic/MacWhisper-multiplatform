package ru.kovalenko

import io.ktor.client.HttpClient
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import kotlinx.coroutines.runBlocking
import ru.kovalenko.config.string
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.infrastructure.Database
import ru.kovalenko.repository.TranscriptionRepositoryImpl
import ru.kovalenko.services.TranscriptionServiceImpl
import ru.kovalenko.transcription.jooq.TranscriptionSchema
import ru.kovalenko.whisper.WhisperClient

fun Application.transcriptionModule(
    database: Database,
    httpClient: HttpClient,
    recordings: RecordingProvider,
): TranscriptionProvider {
    database.migrate(TranscriptionSchema.TRANSCRIPTION_SCHEMA.name)

    val repository = TranscriptionRepositoryImpl(database.dsl)
    runBlocking { repository.failInterrupted() }

    val bootstrapServers = environment.config.string("kafka.bootstrapServers") ?: "localhost:29092"
    val topic = environment.config.string("kafka.topic") ?: "transcription.jobs"
    val groupId = environment.config.string("kafka.groupId") ?: "transcription-worker"
    val partitions = environment.config.string("kafka.partitions")?.toInt() ?: 3

    val queue = TranscriptionQueueImpl(bootstrapServers, topic)
    queue.ensureTopic(partitions)

    val timeoutMs = environment.config.string("transcription.timeoutMs")?.toLong() ?: 300_000
    val retryMaxAttempts = environment.config.string("transcription.retry.maxAttempts")?.toInt() ?: 3
    val retryBackoffBaseMs = environment.config.string("transcription.retry.backoffBaseMs")?.toLong() ?: 1_000

    val worker =
        TranscriptionWorker(
            repository,
            recordings,
            WhisperClient(httpClient, timeoutMs),
            RetryPolicy(retryMaxAttempts, retryBackoffBaseMs),
        )
    val consumer = TranscriptionConsumer(bootstrapServers, topic, groupId, worker)
    consumer.start(this)

    monitor.subscribe(ApplicationStopped) {
        consumer.close()
        queue.close()
    }

    configureTranscriptionRouting(TranscriptionServiceImpl(repository, recordings, queue))

    return TranscriptionProviderImpl(repository, recordings)
}
