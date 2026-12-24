plugins {
    id("kotlin-conventions")
}

dependencies {
    api(libs.ktor.server.core)
    api(libs.ktor.client.core)
    api(libs.jooq)
    api(libs.minio)

    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    runtimeOnly(libs.flyway.database.postgres)
    runtimeOnly(libs.postgres)
}
