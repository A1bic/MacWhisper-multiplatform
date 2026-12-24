package ru.kovalenko.infrastructure

import io.ktor.server.application.Application
import io.minio.MinioClient

fun Application.minioClient(): MinioClient {
    val cfg = environment.config.config("minio")
    return MinioClient
        .builder()
        .endpoint(cfg.property("endpoint").getString())
        .credentials(cfg.property("accessKey").getString(), cfg.property("secretKey").getString())
        .build()
}
