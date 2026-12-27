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

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.jar {
    manifest.attributes["Implementation-Version"] = project.version.toString()
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "failed", "skipped")
    }
}

compose.desktop {
    application {
        mainClass = "de.cresol.calendula.MainKt"

        buildTypes {
            release {
                proguard {
                    // ProGuard currently treats the full desktop dependency graph as
                    // program input and fails on duplicate classes and optional APIs.
                    // Keep the release package unshrunk rather than hiding those warnings.
                    isEnabled.set(false)
                }
            }
        }

        nativeDistributions {
            modules("java.sql")
            // No jpackage installers. The portable artifact is a single-file
            // AppImage produced by scripts/build-appimage.sh.
            packageName = "kalend"
            packageVersion = project.version.toString()
            description = "Kalend — an unofficial Material 3 Expressive calendar for the Linux desktop, based on Calendula"
            vendor = "Cresol3127"
            linux {
                iconFile.set(project.file("icons/kalend.png"))
                menuGroup = "Office"
            }
        }
    }
}
