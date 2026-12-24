package ru.kovalenko

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.apache.kafka.clients.admin.AdminClient
import org.apache.kafka.clients.admin.AdminClientConfig
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.serialization.StringDeserializer
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import java.time.Duration
import java.util.Properties
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

class KafkaSmokeTest {
    @Test
    fun `published job is readable from topic`() {
        assumeTrue(brokerAvailable()) { "Kafka недоступна на $BOOTSTRAP_SERVERS — интеграционный тест пропущен" }

        val record = publishAndRead()
        val message = Json.decodeFromString(TranscriptionJobMessage.serializer(), record.value())

        assertThat(message.transcriptionId).isEqualTo(EXPECTED_TRANSCRIPTION_ID.value.toString())
        assertThat(message.engine.model).isEqualTo("whisper-1")
        assertThat(message.language).isEqualTo("ru")
    }

    private fun publishAndRead(): ConsumerRecord<String, String> {
        TranscriptionQueueImpl(BOOTSTRAP_SERVERS, topic).use { queue ->
            queue.ensureTopic(PARTITIONS)
            runBlocking { queue.publish(job()) }
        }

        val consumer = consumer()
        try {
            consumer.subscribe(listOf(topic))
            val deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos()
            while (System.nanoTime() < deadline) {
                consumer.poll(Duration.ofSeconds(1)).firstOrNull()?.let { return it }
            }
        } finally {
            consumer.close()
        }

        error("Сообщение не появилось в топике $topic за 30 секунд")
    }

    private fun consumer(): KafkaConsumer<String, String> {
        val properties =
            Properties().apply {
                put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP_SERVERS)
                put(ConsumerConfig.GROUP_ID_CONFIG, "smoke-${Uuid.random()}")
                put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
                put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
                put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest")
            }
        return KafkaConsumer(properties)
    }

    private fun brokerAvailable(): Boolean =
        runCatching {
            AdminClient.create(adminProperties()).use { admin -> admin.listTopics().names().get(5, TimeUnit.SECONDS) }
        }.isSuccess

    private fun adminProperties() =
        mapOf(
            AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG to BOOTSTRAP_SERVERS,
            AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG to "3000",
            AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG to "5000",
        )

    private fun job() =
        TranscriptionJob(
            transcriptionId = EXPECTED_TRANSCRIPTION_ID,
            recordingId = RecordingId(Uuid.random()),
            userId = UserId(Uuid.random()),
            engine = EngineDto("http://localhost:8000/v1", "test-key", "whisper-1"),
            language = "ru",
        )

    companion object {
        private const val BOOTSTRAP_SERVERS = "localhost:29092"
        private const val PARTITIONS = 3
        private val EXPECTED_TRANSCRIPTION_ID = TranscriptionId(Uuid.random())
    }

    private val topic = "transcription.jobs.smoke.${Uuid.random()}"
}
