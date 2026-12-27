package de.cresol.calendula

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

internal object DesktopProject {
    const val APP_NAME = "Kalend"
    const val ATTRIBUTION = "Based on Calendula by Jean-Luc Makiola"
    const val SOURCE = "https://github.com/Cresol3127/calendula-desktop"
    const val LICENSE = "$SOURCE/blob/HEAD/LICENSE"
    const val CONTRIBUTE = "$SOURCE/blob/HEAD/CONTRIBUTING.md"
    const val REPORT = "$SOURCE/issues/new?template=bug.yml"
    val version: String = DesktopProject::class.java.`package`?.implementationVersion ?: "0.2.0-dev"
}

@Composable
internal fun DesktopPrivacyDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Privacy policy") },
        text = {
            Text(
                "• Local calendars and imported contact dates stay on this computer. " +
                    "CalDAV calendars sync with your chosen server and keep a local copy.\n\n" +
                    "• Calendar exports and backups can contain private event details. " +
                    "Choose a folder you trust.\n\n" +
                    "• Desktop notifications can show event details on your screen.\n\n" +
                    "• Kalend collects no analytics. Crash reports stay local unless you share them.\n\n" +
                    "• Project links open GitHub in your browser. Review any details before posting a public issue.",
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
