plugins {
    id("db-conventions")
}

db {
    configFile.set("server/recordings/server/src/main/resources/application.yaml")
}

dependencies {
    api(project(":server:recordings:api"))
    api(project(":server:infrastructure"))
    implementation(libs.ktor.server.core)
    implementation(libs.minio)
}

tasks.named("flywayMigrate") {
    dependsOn(":server:identity:impl:flywayMigrate")
}
