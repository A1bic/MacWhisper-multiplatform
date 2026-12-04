package ru.kovalenko

import io.grpc.ManagedChannel
import io.grpc.ManagedChannelBuilder
import io.grpc.Status
import io.grpc.StatusException
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.transcription.v1.GetTranscriptionResponse
import ru.kovalenko.transcription.v1.TranscriptionServiceGrpcKt
import ru.kovalenko.transcription.v1.getTranscriptionRequest
import java.util.concurrent.TimeUnit

class TranscriptionClient(
    private val channel: ManagedChannel,
    private val deadlineMs: Long = 5_000,
    private val maxAttempts: Int = 3,
) : AutoCloseable {
    val stub = TranscriptionServiceGrpcKt.TranscriptionServiceCoroutineStub(channel)

    suspend fun findTranscription(
        transcriptionId: TranscriptionId,
        userId: UserId,
    ): GetTranscriptionResponse? {
        var attempt = 0
        while (true) {
            try {
                return stub
                    .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                    .getTranscription(
                        getTranscriptionRequest {
                            this.transcriptionId = transcriptionId.value.toString()
                            this.userId = userId.value.toString()
                        },
                    )
            } catch (e: StatusException) {
                when (e.status.code) {
                    Status.Code.NOT_FOUND -> {
                        return null
                    }

                    Status.Code.UNAVAILABLE, Status.Code.DEADLINE_EXCEEDED -> {
                        attempt++
                        if (attempt >= maxAttempts) throw e
                    }

                    else -> {
                        throw e
                    }
                }
            }
        }
    }

    override fun close() {
        channel.shutdown().awaitTermination(5, TimeUnit.SECONDS)
    }

    companion object {
        fun create(
            host: String,
            port: Int,
            deadlineMs: Long = 5_000,
            maxAttempts: Int = 3,
        ) = TranscriptionClient(
            ManagedChannelBuilder.forAddress(host, port).usePlaintext().build(),
            deadlineMs,
            maxAttempts,
        )
    }
}
