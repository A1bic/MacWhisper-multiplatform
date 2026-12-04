plugins {
    id("kotlin-conventions")
}

dependencies {
    implementation(project(":server:transcription:api"))
    implementation(libs.grpc.netty.shaded)
}
