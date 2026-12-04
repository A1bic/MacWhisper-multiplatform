import org.gradle.api.provider.Property

abstract class DatabaseConventionsExtension {
    abstract val configFile: Property<String>
}
