package ru.kovalenko.config

import io.ktor.server.config.ApplicationConfig

fun ApplicationConfig.string(path: String): String? = propertyOrNull(path)?.getString()
