package ru.kovalenko.services

import ru.kovalenko.operations.DeleteSummary
import ru.kovalenko.operations.GetAllSummaries
import ru.kovalenko.operations.GetSummary
import ru.kovalenko.operations.QueueSummary

interface SummaryService {
    suspend fun getAllSummaries(req: GetAllSummaries.Request): GetAllSummaries.Response

    suspend fun queueSummary(req: QueueSummary.Request): QueueSummary.Response

    suspend fun getSummary(req: GetSummary.Request): GetSummary.Response

    suspend fun deleteSummary(req: DeleteSummary.Request): DeleteSummary.Response
}
