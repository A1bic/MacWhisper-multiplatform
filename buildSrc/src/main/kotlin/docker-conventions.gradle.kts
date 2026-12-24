import org.gradle.api.artifacts.component.ProjectComponentIdentifier

plugins {
    application
}

val runtimeClasspath = configurations.runtimeClasspath.get().incoming
val externalLibs = runtimeClasspath.artifactView { componentFilter { it !is ProjectComponentIdentifier } }.files
val projectLibs = runtimeClasspath.artifactView { componentFilter { it is ProjectComponentIdentifier } }.files

tasks.register<Sync>("dockerLayout") {
    group = "distribution"
    description = "Собирает build/docker/{libs,app} для Docker-образа"
    into(layout.buildDirectory.dir("docker"))
    into("libs") { from(externalLibs) }
    into("app") {
        from(projectLibs)
        from(tasks.jar)
    }
}
