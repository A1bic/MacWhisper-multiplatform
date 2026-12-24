package ru.kovalenko

import io.ktor.server.application.Application
import io.minio.MinioClient
import ru.kovalenko.infrastructure.Database
import ru.kovalenko.recordings.jooq.RecordingsSchema
import ru.kovalenko.repository.RecordingRepositoryImpl
import ru.kovalenko.repository.RecordingStorageImpl
import ru.kovalenko.service.RecordingServiceImpl

fun Application.recordingsModule(
    database: Database,
    minio: MinioClient,
): RecordingProvider {
    database.migrate(RecordingsSchema.RECORDINGS_SCHEMA.name)

    val bucket = environment.config.property("minio.buckets.recordings").getString()
    val storage = RecordingStorageImpl(minio, bucket)
    storage.ensureBucket()

    val repository = RecordingRepositoryImpl(database.dsl)
    configureRecordingRouting(RecordingServiceImpl(storage, repository))

    return RecordingProviderImpl(repository, storage)
}
