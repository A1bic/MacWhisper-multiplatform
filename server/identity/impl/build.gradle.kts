plugins {
    id("db-conventions")
}

db {
    configFile.set("server/identity/server/src/main/resources/application.yaml")
}

dependencies {
    implementation(project(":server:shared-kernel"))
    implementation(project(":server:identity:api"))
    api(project(":server:infrastructure"))
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)
    implementation(libs.ktor.serialization.json)
    implementation(libs.bcrypt)
}
