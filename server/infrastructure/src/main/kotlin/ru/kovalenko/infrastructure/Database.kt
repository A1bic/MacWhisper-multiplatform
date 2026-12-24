package ru.kovalenko.infrastructure

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.config.ApplicationConfig
import org.flywaydb.core.Flyway
import org.jooq.DSLContext
import org.jooq.SQLDialect
import org.jooq.impl.DSL
import javax.sql.DataSource

class Database(
    private val dataSource: DataSource,
) {
    val dsl: DSLContext = DSL.using(dataSource, SQLDialect.POSTGRES)

    fun migrate(schema: String) {
        Flyway
            .configure()
            .dataSource(dataSource)
            .schemas(schema)
            .locations("classpath:db/migration/$schema")
            .load()
            .migrate()
    }

    fun close() {
        (dataSource as? AutoCloseable)?.close()
    }
}

fun Application.database(): Database {
    val database = database(environment.config)
    monitor.subscribe(ApplicationStopped) { database.close() }
    return database
}

fun database(config: ApplicationConfig): Database {
    val dataSource =
        HikariDataSource(
            HikariConfig().apply {
                jdbcUrl = config.property("db.url").getString()
                username = config.property("db.user").getString()
                password = config.property("db.password").getString()
            },
        )
    return Database(dataSource)
}
