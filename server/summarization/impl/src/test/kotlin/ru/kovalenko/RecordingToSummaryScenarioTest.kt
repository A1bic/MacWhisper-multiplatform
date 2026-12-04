package ru.kovalenko

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import ru.kovalenko.chat.ChatClient
import ru.kovalenko.dto.ChatEngineDto
import ru.kovalenko.dto.EngineDto
import ru.kovalenko.dto.RecordingDto
import ru.kovalenko.dto.SummaryKind
import ru.kovalenko.dto.SummaryStatus
import ru.kovalenko.dto.TranscriptionDto
import ru.kovalenko.dto.TranscriptionStatus
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.SummaryId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.id.UserId
import ru.kovalenko.operations.AddRecording
import ru.kovalenko.operations.QueueSummary
import ru.kovalenko.operations.QueueTranscription
import ru.kovalenko.repository.entity.NewSegment
import ru.kovalenko.service.RecordingServiceImpl
import ru.kovalenko.services.SummaryServiceImpl
import ru.kovalenko.services.TranscriptionServiceImpl
import ru.kovalenko.summarization.jooq.enums.JobStatus
import kotlin.uuid.Uuid

class RecordingToSummaryScenarioTest {
    private val owner = UserId(Uuid.random())
    private val stranger = UserId(Uuid.random())
    private val audio = byteArrayOf(1, 2, 3, 4, 5)
    private val whisperEngine = EngineDto("http://whisper.test/v1", "key", "gigaam-mlx-rnnt")
    private val chatEngine = ChatEngineDto("http://chat.test/v1", "key", "llama-3")

    private val fileStorage = FakeFileStorage()
    private val recordingRepository = FakeRecordingRepository()
    private val recordings = RecordingServiceImpl(fileStorage, recordingRepository)

    private val transcriptionRepository = FakeTranscriptionRepository()
    private val recordingProvider = RecordingProviderImpl(recordingRepository, fileStorage)
    private val queue = FakeTranscriptionQueue()
    private val transcriptions = TranscriptionServiceImpl(transcriptionRepository, recordingProvider, queue)

    private val summaryRepository = FakeSummaryRepository()
    private val transcriptionProvider = TranscriptionProviderImpl(transcriptionRepository, recordingProvider)
    private val summaryQueue = FakeSummaryQueue()
    private val chatClient =
        ChatClient(
            mockHttpClient {
                respond(
                    """{"choices":[{"message":{"role":"assistant","content":"Итог встречи"}}]}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        )
    private val summaryWorker = SummaryWorker(summaryRepository, transcriptionProvider, chatClient)
    private val summaries = SummaryServiceImpl(summaryRepository, transcriptionProvider, summaryQueue)

    private suspend fun uploadRecording(): RecordingDto =
        (
            recordings.save(
                AddRecording.Request(owner, "Встреча", "meeting.m4a", "audio/mp4", audio.inputStream()),
            ) as AddRecording.Response.Success
        ).dto

    private suspend fun queueTranscription(recording: RecordingDto): TranscriptionDto =
        (
            transcriptions.queueTranscription(
                QueueTranscription.Request(owner, RecordingId(recording.id), whisperEngine, "ru"),
            ) as QueueTranscription.Response.Success
        ).dto

    @Test
    fun `recording is transcribed and summarized end to end`() {
        runBlocking {
            val recording = uploadRecording()

            val queued = queueTranscription(recording)
            assertThat(queued.status).isEqualTo(TranscriptionStatus.QUEUED)
            assertThat(queue.jobs.single().recordingId).isEqualTo(RecordingId(recording.id))

            transcriptionRepository.markDone(TranscriptionId(queued.id), "Полный текст записи", listOf(NewSegment(0, 1000, "Привет")))

            val summary =
                (
                    summaries.queueSummary(
                        QueueSummary.Request(owner, TranscriptionId(queued.id), SummaryKind.SHORT, chatEngine, null),
                    ) as QueueSummary.Response.Success
                ).dto

            assertThat(summary.status).isEqualTo(SummaryStatus.QUEUED)
            val job = summaryQueue.jobs.single()
            assertThat(job.summaryId).isEqualTo(SummaryId(summary.id))

            summaryWorker.process(job)

            val done = summaryRepository.findById(SummaryId(summary.id))!!
            assertThat(done.status).isEqualTo(JobStatus.done)
            assertThat(done.content).isEqualTo("Итог встречи")
        }
    }

    @Test
    fun `transcription is rejected for unknown recording`() {
        runBlocking {
            val response =
                transcriptions.queueTranscription(
                    QueueTranscription.Request(owner, RecordingId(Uuid.random()), whisperEngine, "ru"),
                )

            assertThat(response).isEqualTo(QueueTranscription.Response.Failure("Recording not found"))
            assertThat(transcriptionRepository.entities).isEmpty()
        }
    }

    @Test
    fun `stranger cannot transcribe someone elses recording`() {
        runBlocking {
            val recording = uploadRecording()

            val response =
                transcriptions.queueTranscription(
                    QueueTranscription.Request(stranger, RecordingId(recording.id), whisperEngine, "ru"),
                )

            assertThat(response).isInstanceOf(QueueTranscription.Response.Failure::class.java)
            assertThat(transcriptionRepository.entities).isEmpty()
        }
    }

    @Test
    fun `summary is rejected while transcription is not done`() {
        runBlocking {
            val recording = uploadRecording()
            val queued = queueTranscription(recording)

            val response =
                summaries.queueSummary(
                    QueueSummary.Request(owner, TranscriptionId(queued.id), SummaryKind.SHORT, chatEngine, null),
                )

            assertThat(response).isEqualTo(QueueSummary.Response.NotReady("Transcription is not done yet"))
        }
    }

    @Test
    fun `stranger cannot summarize someone elses transcription`() {
        runBlocking {
            val recording = uploadRecording()
            val queued = queueTranscription(recording)
            transcriptionRepository.markDone(TranscriptionId(queued.id), "Полный текст записи", emptyList())

            val response =
                summaries.queueSummary(
                    QueueSummary.Request(stranger, TranscriptionId(queued.id), SummaryKind.SHORT, chatEngine, null),
                )

            assertThat(response).isEqualTo(QueueSummary.Response.NotFound("Transcription not found"))
        }
    }
}
