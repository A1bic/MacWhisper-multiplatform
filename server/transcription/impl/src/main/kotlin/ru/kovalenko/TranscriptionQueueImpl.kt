package ru.kovalenko

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.apache.kafka.clients.admin.AdminClient
import org.apache.kafka.clients.admin.AdminClientConfig
import org.apache.kafka.clients.admin.NewTopic
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerConfig
import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.kafka.common.config.TopicConfig
import org.apache.kafka.common.errors.TopicExistsException
import org.apache.kafka.common.serialization.StringSerializer
import java.time.Duration
import java.util.Properties
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

class TranscriptionQueueImpl(
    private val bootstrapServers: String,
    private val topic: String,
) : TranscriptionQueue,
    AutoCloseable {
    private val json = Json { ignoreUnknownKeys = true }

    private val producer =
        KafkaProducer<String, String>(
            Properties().apply {
                put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers)
                put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer::class.java.name)
                put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer::class.java.name)
                put(ProducerConfig.ACKS_CONFIG, "all")
                put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, "true")
                put(ProducerConfig.MAX_BLOCK_MS_CONFIG, "10000")
                put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, "20000")
                put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, "10000")
            },
        )

    fun ensureTopic(
        partitions: Int = 3,
        retentionMs: Long = 3_600_000,
    ) {
        AdminClient
            .create(mapOf(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG to bootstrapServers))
            .use { admin ->
                if (topic in admin.listTopics().names().get()) return
                try {
                    admin
                        .createTopics(
                            listOf(
                                NewTopic(topic, partitions, 1)
                                    .configs(mapOf(TopicConfig.RETENTION_MS_CONFIG to retentionMs.toString())),
                            ),
                        ).all()
                        .get()
                } catch (e: ExecutionException) {
                    if (e.cause !is TopicExistsException) throw e
                }
            }
    }

    override suspend fun publish(job: TranscriptionJob) {
        val message = job.toMessage()
        withContext(Dispatchers.IO) {
            producer
                .send(
                    ProducerRecord(
                        topic,
                        message.transcriptionId,
                        json.encodeToString(TranscriptionJobMessage.serializer(), message),
                    ),
                ).get(10, TimeUnit.SECONDS)
        }
    }

    override fun close() {
        producer.close(Duration.ofSeconds(10))
    }
}
