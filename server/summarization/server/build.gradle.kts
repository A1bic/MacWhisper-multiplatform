plugins {
    id("kotlin-conventions")
    id("docker-conventions")
}

dependencies {
    implementation(project(":server:summarization:impl"))
    implementation(project(":server:transcription:api"))
    implementation(project(":server:shared-kernel"))
    implementation(project(":server:infrastructure"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.config.yaml)
}

application {
    mainClass = "ru.kovalenko.MainKt"
}
