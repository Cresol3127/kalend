package de.cresol.calendula

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.awt.Desktop
import java.net.URI

internal data class DesktopAttribution(
    val name: String,
    val copyright: String,
    val license: String,
    val sourceUrl: String,
    val licenseUrl: String,
)

/**
 * Grouped notices for shipped runtime libraries and bundled assets.
 * Test-only dependencies are intentionally excluded. Keep this list aligned
 * with the resolved runtime classpath when dependencies change.
 */
internal object DesktopOpenSourceLicenses {
    val all =
        listOf(
            DesktopAttribution(
                name = "Kotlin and kotlinx libraries",
                copyright = "Copyright JetBrains s.r.o. and Kotlin contributors",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/JetBrains/kotlin",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Compose Multiplatform and Material 3",
                copyright = "Copyright JetBrains s.r.o. and the Android Open Source Project",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/JetBrains/compose-multiplatform",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "AndroidX runtime components",
                copyright = "Copyright Google LLC and AndroidX contributors",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/androidx/androidx",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Skiko graphics backend",
                copyright = "Copyright JetBrains s.r.o.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/JetBrains/skiko",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "JetBrains Runtime API",
                copyright = "Copyright JetBrains s.r.o.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/JetBrains/JetBrainsRuntimeApi",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Material Design icons",
                copyright = "Copyright Google LLC",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/google/material-design-icons",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "SQLite",
                copyright = "SQLite authors",
                license = "Public domain",
                sourceUrl = "https://sqlite.org",
                licenseUrl = "https://sqlite.org/copyright.html",
            ),
            DesktopAttribution(
                name = "OkHttp and Okio",
                copyright = "Copyright Square, Inc.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/square/okhttp",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "SQLite JDBC",
                copyright = "Copyright Xerial, Inc.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/xerial/sqlite-jdbc",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "lib-recur and RFC 5545 date-time",
                copyright = "Copyright dmfs GmbH",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/dmfs/lib-recur",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Biweekly",
                copyright = "Copyright Michael Angstadt and contributors",
                license = "FreeBSD License (BSD-2-Clause)",
                sourceUrl = "https://github.com/mangstadt/biweekly",
                licenseUrl = "https://opensource.org/license/bsd-2-clause/",
            ),
            DesktopAttribution(
                name = "Vinnie",
                copyright = "Copyright Michael Angstadt",
                license = "MIT",
                sourceUrl = "https://github.com/mangstadt/vinnie",
                licenseUrl = "https://opensource.org/license/mit",
            ),
            DesktopAttribution(
                name = "Jackson Core",
                copyright = "Copyright FasterXML, LLC",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/FasterXML/jackson-core",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Roboto",
                copyright = "Copyright 2015 Google Inc.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/google/fonts/tree/main/apache/roboto",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Calendula for Android (adapted mark and calendar styling)",
                copyright = "Copyright 2022–2026 Jean-Luc Makiola",
                license = "MIT",
                sourceUrl = "https://codeberg.org/jlmakiola/calendula",
                licenseUrl = "https://opensource.org/license/mit",
            ),
        )
}

@Composable
internal fun OpenSourceLicensesSection() {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "Calendula Desktop includes or adapts the following open-source software and assets.",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedInk,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
        Spacer(Modifier.padding(top = 4.dp))
        DesktopOpenSourceLicenses.all.forEachIndexed { index, attribution ->
            Surface(
                shape = groupedRowShape(index, DesktopOpenSourceLicenses.all.size),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            attribution.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = Ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${attribution.copyright} · ${attribution.license}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { openExternalUrl(attribution.sourceUrl) }) {
                            Text("Source")
                        }
                        TextButton(onClick = { openExternalUrl(attribution.licenseUrl) }) {
                            Text("License")
                        }
                    }
                }
            }
        }
        Text(
            "The desktop application is independently maintained and licensed under MIT. " +
                "The full MIT and bundled Roboto license texts are included with the project; see LICENSE, NOTICE, " +
                "and desktop/src/main/resources/fonts/LICENSE-Roboto.txt.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedInk,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
        )
    }
}

internal fun openExternalUrl(url: String) {
    runCatching {
        require(url.startsWith("https://"))
        if (!Desktop.isDesktopSupported()) return
        Desktop.getDesktop().browse(URI(url))
    }
}
