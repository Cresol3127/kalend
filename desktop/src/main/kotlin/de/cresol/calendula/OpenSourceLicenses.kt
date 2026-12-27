package de.cresol.calendula

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
                copyright = "JetBrains s.r.o. and Kotlin contributors",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/JetBrains/kotlin",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Compose Multiplatform and Material 3",
                copyright = "JetBrains s.r.o. and the Android Open Source Project",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/JetBrains/compose-multiplatform",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "AndroidX runtime components",
                copyright = "Google LLC and AndroidX contributors",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/androidx/androidx",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Skiko graphics backend",
                copyright = "JetBrains s.r.o.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/JetBrains/skiko",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "JetBrains Runtime API",
                copyright = "JetBrains s.r.o.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/JetBrains/JetBrainsRuntimeApi",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Material Design icons",
                copyright = "Google LLC",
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
                copyright = "Square, Inc.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/square/okhttp",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "SQLite JDBC",
                copyright = "Xerial, Inc.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/xerial/sqlite-jdbc",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "lib-recur and RFC 5545 date-time",
                copyright = "dmfs GmbH",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/dmfs/lib-recur",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Biweekly",
                copyright = "Michael Angstadt and contributors",
                license = "FreeBSD License (BSD-2-Clause)",
                sourceUrl = "https://github.com/mangstadt/biweekly",
                licenseUrl = "https://opensource.org/license/bsd-2-clause/",
            ),
            DesktopAttribution(
                name = "Vinnie",
                copyright = "Michael Angstadt",
                license = "MIT",
                sourceUrl = "https://github.com/mangstadt/vinnie",
                licenseUrl = "https://opensource.org/license/mit",
            ),
            DesktopAttribution(
                name = "Jackson Core",
                copyright = "FasterXML, LLC",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/FasterXML/jackson-core",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Roboto",
                copyright = "2015 Google Inc.",
                license = "Apache-2.0",
                sourceUrl = "https://github.com/google/fonts/tree/main/apache/roboto",
                licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
            ),
            DesktopAttribution(
                name = "Calendula by Jean-Luc Makiola (upstream Android calendar)",
                copyright = "2022–2026 Jean-Luc Makiola",
                license = "GPL-3.0-or-later (v3.0+) / MIT (≤ v2.27.0)",
                sourceUrl = "https://codeberg.org/jlmakiola/calendula",
                licenseUrl = "https://www.gnu.org/licenses/gpl-3.0.html",
            ),
        )
}

internal const val OPEN_SOURCE_LICENSES_INTRO =
    "Kalend is an unofficial Linux desktop calendar based on Calendula by Jean-Luc Makiola. Select any entry to open its source code."
internal const val OPEN_SOURCE_LICENSES_FOOTER =
    "Every project here is included under the license shown; entries marked as adapted are noted above."
private const val OPEN_SOURCE_LICENSES_DESKTOP_NOTE =
    "Kalend is independently maintained and licensed under the GNU General Public License v3.0 or later " +
        "with upstream Section 7 attribution and naming terms. See LICENSE, NOTICE, " +
        "and desktop/src/main/resources/fonts/LICENSE-*.txt for full license texts."

internal fun DesktopAttribution.subtitle(): String = "© $copyright · $license"

@Composable
internal fun OpenSourceLicensesSection() {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            OPEN_SOURCE_LICENSES_INTRO,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedInk,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(4.dp))
        DesktopOpenSourceLicenses.all.forEachIndexed { index, attribution ->
            OpenSourceLicenseRow(
                attribution = attribution,
                index = index,
                count = DesktopOpenSourceLicenses.all.size,
            )
        }
        Text(
            OPEN_SOURCE_LICENSES_FOOTER,
            style = MaterialTheme.typography.bodySmall,
            color = MutedInk,
            modifier = Modifier.padding(horizontal = 4.dp).padding(top = 12.dp, bottom = 4.dp),
        )
        Text(
            OPEN_SOURCE_LICENSES_DESKTOP_NOTE,
            style = MaterialTheme.typography.bodySmall,
            color = MutedInk,
            modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 12.dp),
        )
    }
}

@Composable
private fun OpenSourceLicenseRow(
    attribution: DesktopAttribution,
    index: Int,
    count: Int,
) {
    var menuAnchor by remember(attribution) { mutableStateOf<Offset?>(null) }
    Box(Modifier.fillMaxWidth()) {
        MorphPressSurface(
            onClick = { openExternalUrl(attribution.sourceUrl) },
            shape = groupedRowShape(index, count),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onSecondaryClick { menuAnchor = it },
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = CalendulaTokens.ListRowMinHeight)
                        .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        attribution.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        attribution.subtitle(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        CursorContextMenu(
            expanded = menuAnchor != null,
            onDismiss = { menuAnchor = null },
            anchorOffset = menuAnchor ?: Offset.Zero,
        ) {
            DropdownMenuItem(
                text = { Text("Open source") },
                leadingIcon = { Icon(Icons.Default.Code, contentDescription = null) },
                onClick = {
                    menuAnchor = null
                    openExternalUrl(attribution.sourceUrl)
                },
            )
            DropdownMenuItem(
                text = { Text("Open license") },
                leadingIcon = { Icon(Icons.Default.Gavel, contentDescription = null) },
                onClick = {
                    menuAnchor = null
                    openExternalUrl(attribution.licenseUrl)
                },
            )
        }
    }
}

internal fun openExternalUrl(
    url: String,
    browse: (URI) -> Unit = { uri ->
        if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(uri)
    },
) {
    runCatching {
        require(url.startsWith("https://"))
        browse(URI(url))
    }
}
