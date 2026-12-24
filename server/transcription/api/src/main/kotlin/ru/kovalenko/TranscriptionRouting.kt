package ru.kovalenko

import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.withCharset
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import ru.kovalenko.errors.respondProblem
import ru.kovalenko.id.RecordingId
import ru.kovalenko.id.TranscriptionId
import ru.kovalenko.operations.CreateTranscriptionRequest
import ru.kovalenko.operations.DeleteTranscription
import ru.kovalenko.operations.EditTranscription
import ru.kovalenko.operations.EditTranscriptionRequest
import ru.kovalenko.operations.ExportFormat
import ru.kovalenko.operations.ExportTranscription
import ru.kovalenko.operations.GetAllTranscriptions
import ru.kovalenko.operations.GetSegments
import ru.kovalenko.operations.GetTranscription
import ru.kovalenko.operations.QueueTranscription
import ru.kovalenko.operations.RetryTranscription
import ru.kovalenko.operations.RetryTranscriptionRequest
import ru.kovalenko.services.TranscriptionService
import kotlin.uuid.Uuid

fun Application.configureTranscriptionRouting(service: TranscriptionService) {
    routing {
        authenticate("jwt") {
            route("/api/v1") {
                route("/recordings/{recordingId}/transcriptions") {
                    get {
                        val recordingId =
                            call.parameters["recordingId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::RecordingId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid recordingId", "INVALID_ID")

                        val request = GetAllTranscriptions.Request(recordingId, call.userId())

                        when (val r = service.getAllTranscriptions(request)) {
                            is GetAllTranscriptions.Response.Success -> call.respond(HttpStatusCode.OK, r.dtos)
                            is GetAllTranscriptions.Response.Failure -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }

                    post {
                        val recordingId =
                            call.parameters["recordingId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::RecordingId)
                                ?: return@post call.respondProblem(HttpStatusCode.BadRequest, "Invalid recordingId", "INVALID_ID")
                        val body = call.receive<CreateTranscriptionRequest>()

                        val request = QueueTranscription.Request(call.userId(), recordingId, body.engine, body.language)
                        when (val r = service.queueTranscription(request)) {
                            is QueueTranscription.Response.Success -> {
                                call.respond(HttpStatusCode.Accepted, r.dto)
                            }

                            is QueueTranscription.Response.Failure -> {
                                call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                            }

                            is QueueTranscription.Response.Unavailable -> {
                                call.respondProblem(
                                    HttpStatusCode.ServiceUnavailable,
                                    r.message,
                                    "SERVICE_UNAVAILABLE",
                                )
                            }
                        }
                    }
                }
                route("/transcriptions/{transcriptionId}") {
                    get {
                        val transcriptionId =
                            call.parameters["transcriptionId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::TranscriptionId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid transcriptionId", "INVALID_ID")

                        when (val r = service.getTranscription(GetTranscription.Request(call.userId(), transcriptionId))) {
                            is GetTranscription.Response.Success -> call.respond(HttpStatusCode.OK, r.dto)
                            is GetTranscription.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                            is GetTranscription.Response.Failure -> call.respondProblem(HttpStatusCode.BadRequest, r.message, "BAD_REQUEST")
                        }
                    }
                    patch {
                        val transcriptionId =
                            call.parameters["transcriptionId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::TranscriptionId)
                                ?: return@patch call.respondProblem(HttpStatusCode.BadRequest, "Invalid transcriptionId", "INVALID_ID")
                        val body = call.receive<EditTranscriptionRequest>()

                        val request = EditTranscription.Request(call.userId(), transcriptionId, body.fullText)
                        when (val r = service.editTranscription(request)) {
                            is EditTranscription.Response.Success -> call.respond(HttpStatusCode.OK, r.dto)
                            is EditTranscription.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                            is EditTranscription.Response.NotReady -> call.respondProblem(HttpStatusCode.Conflict, r.message, "NOT_READY")
                        }
                    }
                    delete {
                        val transcriptionId =
                            call.parameters["transcriptionId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::TranscriptionId)
                                ?: return@delete call.respondProblem(HttpStatusCode.BadRequest, "Invalid transcriptionId", "INVALID_ID")

                        when (val r = service.deleteTranscription(DeleteTranscription.Request(transcriptionId, call.userId()))) {
                            is DeleteTranscription.Response.Success -> call.respond(HttpStatusCode.NoContent)
                            is DeleteTranscription.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }
                    post("/retry") {
                        val transcriptionId =
                            call.parameters["transcriptionId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::TranscriptionId)
                                ?: return@post call.respondProblem(HttpStatusCode.BadRequest, "Invalid transcriptionId", "INVALID_ID")

                        val body = call.receive<RetryTranscriptionRequest>()
                        val request = RetryTranscription.Request(call.userId(), transcriptionId, body.engine)

                        when (val r = service.retryTranscription(request)) {
                            is RetryTranscription.Response.Success -> {
                                call.respond(HttpStatusCode.Accepted, r.dto)
                            }

                            is RetryTranscription.Response.NotFound -> {
                                call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                            }

                            is RetryTranscription.Response.Conflict -> {
                                call.respondProblem(
                                    HttpStatusCode.Conflict,
                                    r.message,
                                    "NOT_RETRYABLE",
                                )
                            }

                            is RetryTranscription.Response.Unavailable -> {
                                call.respondProblem(
                                    HttpStatusCode.ServiceUnavailable,
                                    r.message,
                                    "SERVICE_UNAVAILABLE",
                                )
                            }
                        }
                    }
                    get("/segments") {
                        val transcriptionId =
                            call.parameters["transcriptionId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::TranscriptionId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid transcriptionId", "INVALID_ID")

                        when (val r = service.getSegments(GetSegments.Request(call.userId(), transcriptionId))) {
                            is GetSegments.Response.Success -> call.respond(HttpStatusCode.OK, r.segments)
                            is GetSegments.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                            is GetSegments.Response.NotReady -> call.respondProblem(HttpStatusCode.Conflict, r.message, "NOT_READY")
                        }
                    }
                    get("/export") {
                        val transcriptionId =
                            call.parameters["transcriptionId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::TranscriptionId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid transcriptionId", "INVALID_ID")

                        val format =
                            when (call.request.queryParameters["format"]) {
                                null -> ExportFormat.TXT

                                "txt" -> ExportFormat.TXT

                                "srt" -> ExportFormat.SRT

                                "vtt" -> ExportFormat.VTT

                                else -> return@get call.respondProblem(
                                    HttpStatusCode.BadRequest,
                                    "Unsupported export format",
                                    "VALIDATION_ERROR",
                                )
                            }

                        when (val r = service.exportTranscription(ExportTranscription.Request(call.userId(), transcriptionId, format))) {
                            is ExportTranscription.Response.Success -> {
                                call.response.header(
                                    HttpHeaders.ContentDisposition,
                                    ContentDisposition.Attachment
                                        .withParameter(ContentDisposition.Parameters.FileName, r.fileName)
                                        .toString(),
                                )
                                val contentType = if (format == ExportFormat.VTT) ContentType("text", "vtt") else ContentType.Text.Plain
                                call.respondText(r.content, contentType.withCharset(Charsets.UTF_8))
                            }

                            is ExportTranscription.Response.NotReady -> {
                                call.respondProblem(HttpStatusCode.Conflict, r.message, "NOT_READY")
                            }

                            is ExportTranscription.Response.Failure -> {
                                call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                            }
                        }
                    }
                }
            }
        }
    }
}
