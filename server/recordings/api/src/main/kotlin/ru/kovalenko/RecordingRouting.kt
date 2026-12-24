package ru.kovalenko

import io.ktor.http.HttpStatusCode
import io.ktor.http.content.MultiPartData
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.utils.io.jvm.javaio.toInputStream
import ru.kovalenko.errors.respondProblem
import ru.kovalenko.id.RecordingId
import ru.kovalenko.operations.AddRecording
import ru.kovalenko.operations.DeleteRecording
import ru.kovalenko.operations.DownloadRecording
import ru.kovalenko.operations.GetAllRecordings
import ru.kovalenko.operations.GetRecording
import ru.kovalenko.operations.RenameRecording
import ru.kovalenko.operations.RenameRecordingRequest
import ru.kovalenko.service.RecordingService
import kotlin.time.toKotlinInstant
import kotlin.uuid.Uuid

fun Application.configureRecordingRouting(recordingService: RecordingService) {
    routing {
        authenticate("jwt") {
            route("/api/v1/recordings") {
                get {
                    val limit =
                        call.request.queryParameters["limit"]
                            ?.toIntOrNull()
                            ?.coerceIn(1, 100) ?: 20
                    val updatedSince =
                        call.request.queryParameters["updatedSince"]?.let { raw ->
                            runCatching {
                                java.time.Instant
                                    .parse(raw)
                                    .toKotlinInstant()
                            }.getOrNull()
                        }
                    if (call.request.queryParameters["updatedSince"] != null && updatedSince == null) {
                        return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid updatedSince", "INVALID_ID")
                    }

                    val request =
                        GetAllRecordings.Request(
                            userId = call.userId(),
                            cursor = call.request.queryParameters["cursor"],
                            limit = limit,
                            updatedSince = updatedSince,
                            q = call.request.queryParameters["q"],
                            sort = call.request.queryParameters["sort"] ?: "-createdAt",
                        )

                    when (val r = recordingService.getAll(request)) {
                        is GetAllRecordings.Response.Success -> {
                            call.respond(HttpStatusCode.OK, r.page)
                        }

                        is GetAllRecordings.Response.Failure -> {
                            call.respondProblem(
                                HttpStatusCode.BadRequest,
                                r.message,
                                "VALIDATION_ERROR",
                            )
                        }
                    }
                }
                post {
                    val multipart: MultiPartData = call.receiveMultipart(formFieldLimit = 500L * 1024 * 1024)
                    var title: String? = null
                    var response: AddRecording.Response? = null

                    multipart.forEachPart { part ->
                        try {
                            when (part) {
                                is PartData.FormItem -> {
                                    when (part.name) {
                                        "title" -> title = part.value
                                    }
                                }

                                is PartData.FileItem -> {
                                    response =
                                        recordingService.save(
                                            AddRecording.Request(
                                                userId = call.userId(),
                                                title = title ?: part.originalFileName ?: "Без названия",
                                                originalFilename = part.originalFileName,
                                                mimeType = part.contentType?.toString() ?: "application/octet-stream",
                                                content = part.provider().toInputStream(),
                                            ),
                                        )
                                }

                                else -> {}
                            }
                        } finally {
                            part.release()
                        }
                    }

                    when (val r = response) {
                        null -> call.respondProblem(HttpStatusCode.BadRequest, "Нет файла в поле формы", "VALIDATION_ERROR")
                        is AddRecording.Response.Success -> call.respond(HttpStatusCode.Created, r.dto)
                        is AddRecording.Response.Failure -> call.respondProblem(HttpStatusCode.BadRequest, r.message, "VALIDATION_ERROR")
                    }
                }
                route("{recordingId}") {
                    get {
                        val recordingId =
                            call.parameters["recordingId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::RecordingId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid recordingId", "INVALID_ID")

                        when (val r = recordingService.get(GetRecording.Request(call.userId(), recordingId))) {
                            is GetRecording.Response.Success -> call.respond(HttpStatusCode.OK, r.dto)
                            is GetRecording.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }
                    patch {
                        val recordingId =
                            call.parameters["recordingId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::RecordingId)
                                ?: return@patch call.respondProblem(HttpStatusCode.BadRequest, "Invalid recordingId", "INVALID_ID")
                        val body = call.receive<RenameRecordingRequest>()

                        when (val r = recordingService.rename(RenameRecording.Request(call.userId(), recordingId, body.title))) {
                            is RenameRecording.Response.Success -> call.respond(HttpStatusCode.OK, r.recording)
                            is RenameRecording.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }
                    delete {
                        val recordingId =
                            call.parameters["recordingId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::RecordingId)
                                ?: return@delete call.respondProblem(HttpStatusCode.BadRequest, "Invalid recordingId", "INVALID_ID")

                        when (val r = recordingService.delete(DeleteRecording.Request(call.userId(), recordingId))) {
                            is DeleteRecording.Response.Success -> call.respond(HttpStatusCode.NoContent)
                            is DeleteRecording.Response.NotFound -> call.respondProblem(HttpStatusCode.NotFound, r.message, "NOT_FOUND")
                        }
                    }
                    get("/audio") {
                        val recordingId =
                            call.parameters["recordingId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::RecordingId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid recordingId", "INVALID_ID")
                        val request = DownloadRecording.Request(call.userId(), recordingId)

                        when (val response = recordingService.download(request)) {
                            is DownloadRecording.Response.NotFound -> {
                                call.respondProblem(HttpStatusCode.NotFound, response.error, "NOT_FOUND")
                            }

                            is DownloadRecording.Response.Success -> {
                                call.respond(response.response)
                            }
                        }
                    }
                }
            }
        }
    }
}
