import org.flywaydb.gradle.task.AbstractFlywayTask
import org.yaml.snakeyaml.Yaml

plugins {
    id("kotlin-conventions")
    id("org.flywaydb.flyway")
    id("org.jooq.jooq-codegen-gradle")
}

val libs = the<VersionCatalogsExtension>().named("libs")

fun lib(alias: String) = libs.findLibrary(alias).get()

val domain = requireNotNull(project.parent?.name) { "db-conventions применяется к модулю вида :server:<имя>:impl" }
val db = extensions.create("db", DatabaseConventionsExtension::class.java)
db.configFile.convention("server/$domain/server/src/main/resources/application.yaml")

val dbSchema = domain
val migrationsDir = layout.projectDirectory.dir("src/main/resources/db/migration/$dbSchema")
val jooqDir = "src/main/jooq"
val rootLayout = rootProject.layout

fun dbSetting(key: String): Provider<String> =
    db.configFile.flatMap { path ->
        providers.fileContents(rootLayout.projectDirectory.file(path)).asText.flatMap { text ->
            val yaml = Yaml().load(text) as? Map<*, *>
            val raw =
                key
                    .split('.')
                    .fold<String, Any?>(yaml) { node, k -> (node as? Map<*, *>)?.get(k) }
                    ?.toString()
            when {
                raw == null -> {
                    providers.provider { "" }
                }

                raw.startsWith("$$") -> {
                    providers.provider { raw.drop(1) }
                }

                !raw.startsWith("$") -> {
                    providers.provider { raw }
                }

                else -> {
                    val keyWithDefault = raw.drop(1).removeSurrounding("{", "}")
                    val name = keyWithDefault.substringBefore(':').removePrefix("?")
                    val default = if (':' in keyWithDefault) keyWithDefault.substringAfter(':') else ""
                    providers
                        .systemProperty(name)
                        .orElse(providers.environmentVariable(name))
                        .orElse(default)
                }
            }
        }
    }

val dbUrl = dbSetting("db.url")
val dbUser = dbSetting("db.user")
val dbPassword = dbSetting("db.password")

dependencies {
    implementation(lib("jooq"))
    implementation(lib("jooq-kotlin"))
    implementation(lib("flyway-core"))
    runtimeOnly(lib("flyway-database-postgres"))
    runtimeOnly(lib("postgres"))

    jooqCodegen(lib("postgres"))
}

tasks.withType<AbstractFlywayTask>().configureEach {
    url = dbUrl.get()
    user = dbUser.get()
    password = dbPassword.get()
    schemas = arrayOf(dbSchema)
    locations = arrayOf("filesystem:${migrationsDir.asFile.absolutePath}")
}

jooq {
    delayedConfiguration {
        jdbc {
            driver = "org.postgresql.Driver"
            url = dbUrl.get()
            user = dbUser.get()
            password = dbPassword.get()
        }
        generator {
            name = "org.jooq.codegen.KotlinGenerator"
            strategy {
                matchers {
                    schemas {
                        schema {
                            schemaClass {
                                transform = org.jooq.meta.jaxb.MatcherTransformType.PASCAL
                                expression = "$0_schema"
                            }
                            schemaIdentifier {
                                transform = org.jooq.meta.jaxb.MatcherTransformType.UPPER
                                expression = "$0_schema"
                            }
                        }
                    }
                }
            }
            database {
                name = "org.jooq.meta.postgres.PostgresDatabase"
                inputSchema = dbSchema
                excludes = "flyway_schema_history"
            }
            generate {
                isKotlinNotNullRecordAttributes = true
            }
            target {
                packageName = "ru.kovalenko.$dbSchema.jooq"
                directory = jooqDir
            }
        }
    }
}

tasks.named("jooqCodegen") {
    dependsOn("flywayMigrate")
}

kotlin {
    sourceSets.main {
        kotlin.srcDir(jooqDir)
    }
}
