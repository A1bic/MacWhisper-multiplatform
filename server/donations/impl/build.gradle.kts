plugins {
    id("kotlin-conventions")
}

dependencies {
    implementation(project(":server:donations:api"))
    implementation(project(":server:shared-kernel"))
    api(project(":server:infrastructure"))
    implementation(libs.ktor.client.core)

    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.ktor.serialization.json)
}
