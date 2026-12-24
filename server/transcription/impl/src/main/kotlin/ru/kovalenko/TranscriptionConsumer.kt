package ru.kovalenko

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.errors.WakeupException
import org.apache.kafka.common.serialization.StringDeserializer
import java.time.Duration
import java.util.Properties

class TranscriptionConsumer(
    bootstrapServers: String,
    private val topic: String,
    groupId: String,
    private val worker: TranscriptionWorker,
) : AutoCloseable {
    private val json = Json { ignoreUnknownKeys = true }

    private val consumer =
        KafkaConsumer<String, String>(
            Properties().apply {
                put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers)
                put(ConsumerConfig.GROUP_ID_CONFIG, groupId)
                put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
                put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer::class.java.name)
                put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false")
                put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest")
                put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, "1")
                put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, "1800000")
                put(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, "45000")
            },
        )

    fun start(scope: CoroutineScope) {
        consumer.subscribe(listOf(topic))
        scope.launch(Dispatchers.IO) {
            try {
                while (isActive) {
                    for (record in consumer.poll(Duration.ofSeconds(1))) {
                        val message = json.decodeFromString(TranscriptionJobMessage.serializer(), record.value())
                        worker.process(message.toJob())
                        consumer.commitSync()
                    }
                }
            } catch (_: WakeupException) {
            } finally {
                consumer.close(Duration.ofSeconds(5))
            }
        }
    }

    override fun close() {
        consumer.wakeup()
    }
}
