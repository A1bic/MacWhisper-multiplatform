package ru.kovalenko

import io.ktor.client.HttpClient
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import kotlinx.coroutines.runBlocking
import ru.kovalenko.chat.ChatClient
import ru.kovalenko.config.string
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.infrastructure.Database
import ru.kovalenko.repository.SummaryRepositoryImpl
import ru.kovalenko.services.SummaryServiceImpl
import ru.kovalenko.summarization.jooq.SummarizationSchema

fun Application.summarizationModule(
    database: Database,
    httpClient: HttpClient,
    transcriptions: TranscriptionProvider,
) {
    database.migrate(SummarizationSchema.SUMMARIZATION_SCHEMA.name)

    val repository = SummaryRepositoryImpl(database.dsl)
    runBlocking { repository.failInterrupted() }

    val bootstrapServers = environment.config.string("kafka.bootstrapServers") ?: "localhost:29092"
    val topic = environment.config.string("kafka.summaryTopic") ?: "summarization.jobs"
    val groupId = environment.config.string("kafka.summaryGroupId") ?: "summarization-worker"
    val partitions = environment.config.string("kafka.summaryPartitions")?.toInt() ?: 3

    val queue = SummaryQueueImpl(bootstrapServers, topic)
    queue.ensureTopic(partitions)

    val timeoutMs = environment.config.string("summarization.timeoutMs")?.toLong() ?: 60_000
    val retryMaxAttempts = environment.config.string("summarization.retry.maxAttempts")?.toInt() ?: 3
    val retryBackoffBaseMs = environment.config.string("summarization.retry.backoffBaseMs")?.toLong() ?: 1_000

    val worker =
        SummaryWorker(
            repository,
            transcriptions,
            ChatClient(httpClient, timeoutMs),
            RetryPolicy(retryMaxAttempts, retryBackoffBaseMs),
        )
    val consumer = SummaryConsumer(bootstrapServers, topic, groupId, worker)
    consumer.start(this)

    monitor.subscribe(ApplicationStopped) {
        consumer.close()
        queue.close()
    }

    configureSummarizationRouting(SummaryServiceImpl(repository, transcriptions, queue))
}
