package ru.kovalenko

import io.ktor.client.HttpClient
import io.ktor.server.application.Application
import ru.kovalenko.config.string
import ru.kovalenko.errors.RetryPolicy
import ru.kovalenko.services.DonationServiceImpl

fun Application.donationsModule(httpClient: HttpClient) {
    val baseUrl = environment.config.string("zbank.baseUrl") ?: error("zbank.baseUrl is not configured")
    val apiKey = environment.config.string("zbank.apiKey") ?: error("zbank.apiKey is not configured")
    val maxAttempts = environment.config.string("zbank.retry.maxAttempts")?.toInt() ?: 3
    val backoffBaseMs = environment.config.string("zbank.retry.backoffBaseMs")?.toLong() ?: 1_000

    val zbank = ZBankClient(httpClient, baseUrl, apiKey)
    configureDonationRouting(DonationServiceImpl(zbank, RetryPolicy(maxAttempts, backoffBaseMs)))
}
