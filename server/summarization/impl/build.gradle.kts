plugins {
    id("db-conventions")
}

db {
    configFile.set("server/summarization/server/src/main/resources/application.yaml")
}

dependencies {
    implementation(project(":server:summarization:api"))
    api(project(":server:transcription:api"))
    api(project(":server:transcription:client"))
    api(project(":server:infrastructure"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.kafka.client)

    testImplementation(libs.ktor.client.mock)
    testImplementation(project(":server:transcription:impl"))
    testImplementation(project(":server:recordings:impl"))
}

tasks.named("flywayMigrate") {
    dependsOn(":server:transcription:impl:flywayMigrate")
}
