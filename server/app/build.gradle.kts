plugins {
    id("kotlin-conventions")
    id("docker-conventions")
}

dependencies {
    implementation(project(":server:infrastructure"))
    implementation(project(":server:shared-kernel"))
    implementation(project(":server:identity:impl"))
    implementation(project(":server:recordings:impl"))
    implementation(project(":server:transcription:impl"))
    implementation(project(":server:summarization:impl"))
    implementation(project(":server:donations:impl"))

    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.config.yaml)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.serialization.json)
    implementation(libs.slf4j.api)
}

application {
    mainClass = "ru.kovalenko.MacWhisperApplicationKt"
}
