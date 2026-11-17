plugins {
    kotlin("jvm") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
    id("org.jetbrains.compose") version "1.12.2" apply false
    id("org.jlleitschuh.gradle.ktlint") version "14.2.0" apply false
}

val appVersion = providers.gradleProperty("appVersion").orElse("0.1.0-dev").get()

allprojects {
    group = "de.cresol.calendula"
    version = appVersion
}
