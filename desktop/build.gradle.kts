import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    id("org.jlleitschuh.gradle.ktlint")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.13.0-beta02")
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
}

compose.desktop {
    application {
        mainClass = "de.cresol.calendula.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb)
            packageName = "calendula-desktop"
            packageVersion = project.version.toString()
            description = "A Material 3 Expressive calendar for the Linux desktop"
            vendor = "Cresol3127"
            linux {
                iconFile.set(project.file("icons/calendula.png"))
                menuGroup = "Office"
            }
        }
    }
}
