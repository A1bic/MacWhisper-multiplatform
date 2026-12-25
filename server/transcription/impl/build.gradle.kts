plugins {
    id("db-conventions")
}

db {
    configFile.set("server/transcription/server/src/main/resources/application.yaml")
}

dependencies {
    implementation(project(":server:transcription:api"))
    implementation(project(":server:transcription:client"))
    api(project(":server:recordings:api"))
    api(project(":server:infrastructure"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.kafka.client)

    testImplementation(libs.ktor.client.mock)
}

tasks.named("flywayMigrate") {
    dependsOn(":server:recordings:impl:flywayMigrate")
}
