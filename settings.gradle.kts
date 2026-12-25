plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "MacWhisper-multiplatform"
include("server:identity:api")
include("server:identity:impl")
include("server:recordings:impl")
include("server:recordings:api")
include("server:summarization:api")
include("server:transcription:impl")
include("server:summarization:impl")
include("server:transcription:api")
include("server:app")
include("server:shared-kernel")
include("server:infrastructure")
include("server:recordings:client")
include("server:recordings:server")
include("server:transcription:server")
include("server:transcription:client")
include("server:identity:server")
include("server:identity:client")
include("server:summarization:server")
include("server:summarization:client")
include("server:donations:api")
include("server:donations:impl")
include("server:donations:server")
