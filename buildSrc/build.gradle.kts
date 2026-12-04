plugins {
    `kotlin-dsl`
    id("org.jlleitschuh.gradle.ktlint") version "14.2.0" apply false
}

repositories {
    mavenCentral()
    gradlePluginPortal()
}

dependencies {
    implementation("org.jlleitschuh.gradle:ktlint-gradle:14.2.0")
    implementation(libs.kotlin.gradle.plugin)
    implementation(libs.kotlin.serialization.gradle.plugin)
    implementation(libs.flyway.gradle.plugin)
    implementation(libs.jooq.gradle.plugin)
    implementation(libs.jooq.meta)
    implementation(libs.snakeyaml)

    implementation(libs.flyway.database.postgres)
    implementation(libs.postgres)
}
