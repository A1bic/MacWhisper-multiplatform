package ru.kovalenko

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.MultiPartData
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.head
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
import ru.kovalenko.operations.StreamRecording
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
                    get("/audio/stream") {
                        val recordingId =
                            call.parameters["recordingId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::RecordingId)
                                ?: return@get call.respondProblem(HttpStatusCode.BadRequest, "Invalid recordingId", "INVALID_ID")

                        when (val r = recordingService.stream(StreamRecording.Request(call.userId(), recordingId))) {
                            is StreamRecording.Response.NotFound -> {
                                call.respondProblem(HttpStatusCode.NotFound, r.error, "NOT_FOUND")
                            }

                            is StreamRecording.Response.Success -> {
                                respondAudio(call, r.stream.use { it.readBytes() }, r.mimeType, r.filename)
                            }
                        }
                    }
                    head("/audio/stream") {
                        val recordingId =
                            call.parameters["recordingId"]
                                ?.let(Uuid::parseOrNull)
                                ?.let(::RecordingId)
                                ?: return@head call.respond(HttpStatusCode.BadRequest)

                        when (val r = recordingService.stream(StreamRecording.Request(call.userId(), recordingId))) {
                            is StreamRecording.Response.NotFound -> {
                                call.respond(HttpStatusCode.NotFound)
                            }

                            is StreamRecording.Response.Success -> {
                                respondAudio(call, r.stream.use { it.readBytes() }, r.mimeType, r.filename)
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun respondAudio(
    call: ApplicationCall,
    bytes: ByteArray,
    mimeType: String,
    filename: String,
) {
    val contentType = ContentType.parse(mimeType)
    call.response.headers.append(HttpHeaders.AcceptRanges, "bytes")
    call.response.headers.append(HttpHeaders.ContentDisposition, "inline; filename=\"$filename\"")
    val range = call.request.headers[HttpHeaders.Range]
    if (range == null) {
        call.respondBytes(bytes, contentType, HttpStatusCode.OK)
        return
    }
    val parsed = parseRange(range, bytes.size)
    if (parsed == null) {
        call.response.headers.append(HttpHeaders.ContentRange, "bytes */${bytes.size}")
        call.respondBytes(ByteArray(0), contentType, HttpStatusCode.RequestedRangeNotSatisfiable)
        return
    }
    val start = parsed.first
    val end = parsed.last
    call.response.headers.append(HttpHeaders.ContentRange, "bytes $start-$end/${bytes.size}")
    call.respondBytes(bytes.copyOfRange(start, end + 1), contentType, HttpStatusCode.PartialContent)
}

private fun parseRange(
    header: String,
    size: Int,
): IntRange? {
    if (!header.startsWith("bytes=")) return null
    val spec = header.removePrefix("bytes=").substringBefore(',')
    val dash = spec.indexOf('-')
    if (dash < 0) return null
    val startText = spec.substring(0, dash)
    val endText = spec.substring(dash + 1)
    return when {
        startText.isEmpty() -> {
            val suffix = endText.toIntOrNull() ?: return null
            if (suffix <= 0 || suffix > size) return null
            (size - suffix) until size
        }

        else -> {
            val start = startText.toIntOrNull() ?: return null
            if (start >= size) return null
            val end = if (endText.isEmpty()) size - 1 else (endText.toIntOrNull() ?: return null).coerceAtMost(size - 1)
            if (end < start) return null
            start..end
        }
    }
}
