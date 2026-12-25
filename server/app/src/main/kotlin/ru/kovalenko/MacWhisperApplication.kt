package ru.kovalenko

import io.ktor.server.application.Application
import io.ktor.server.application.serverConfig
import io.ktor.server.config.ConfigLoader
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import ru.kovalenko.infrastructure.database
import ru.kovalenko.infrastructure.httpClient
import ru.kovalenko.infrastructure.httpClientScoped
import ru.kovalenko.infrastructure.minioClient

fun main() {
    val profile = System.getenv("APP_ENV") ?: "development"
    val env =
        applicationEnvironment {
            config = ConfigLoader.loadAll("application.yaml", "application-$profile.yaml")
        }

    embeddedServer(
        factory = Netty,
        rootConfig =
            serverConfig(env) {
                module(Application::macWhisperModule)
            },
        configure = {
            connector {
                port =
                    env.config
                        .property("ktor.deployment.port")
                        .getString()
                        .toInt()
            }
        },
    ).start(wait = true)
}

fun Application.macWhisperModule() {
    configureSerialization()
    configureErrorHandling()
    configureHealthRouting()
    configureSecurity(jwtConfig())

    val database = database()
    val httpClient = httpClientScoped()
    val minio = minioClient()

    identityModule(database)
    val recordings = recordingsModule(database, minio)
    val transcriptions = transcriptionModule(database, httpClient, recordings)
    summarizationModule(database, httpClient, transcriptions)
    donationsModule(httpClient)
}
