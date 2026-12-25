package ru.kovalenko.services

import ru.kovalenko.operations.Donate

interface DonationService {
    suspend fun donate(request: Donate.Request): Donate.Response
}
