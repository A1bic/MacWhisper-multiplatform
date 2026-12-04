package ru.kovalenko

interface TranscriptionQueue {
    suspend fun publish(job: TranscriptionJob)
}
