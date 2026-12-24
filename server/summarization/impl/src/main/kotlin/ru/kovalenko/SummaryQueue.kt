package ru.kovalenko

interface SummaryQueue {
    suspend fun publish(job: SummaryJob)
}
