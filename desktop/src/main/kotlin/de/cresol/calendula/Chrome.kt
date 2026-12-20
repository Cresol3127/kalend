package de.cresol.calendula

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
internal fun CalDavAccountDialog(
    configuration: CalDavAccountConfiguration,
    onDismiss: () -> Unit,
    onCheckConfig: suspend (serviceUrl: String, username: String, password: String) -> SyncConfigCheckResult,
    onSave: suspend (serviceUrl: String, username: String, password: String) -> Unit,
    initialCheckOnOpen: Boolean = false,
) {
    var serviceUrl by remember(configuration.serviceUrl) { mutableStateOf(configuration.serviceUrl) }
    var username by remember(configuration.username) { mutableStateOf(configuration.username) }
    val passwordState = rememberTextFieldState()
    var passwordVisible by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<SyncConfigCheckResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val busy = saving || checking
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()
    RegisterOverlayDismiss(true) { if (!busy) onDismiss() }

    fun runCheck() {
        if (busy) return
        scope.launch {
            checking = true
            error = null
            try {
                checkResult = onCheckConfig(serviceUrl, username, passwordState.text.toString())
            } finally {
                checking = false
            }
        }
    }

    fun submit() {
        if (busy) return
        scope.launch {
            saving = true
            error = null
            try {
                onSave(serviceUrl, username, passwordState.text.toString())
                onDismiss()
            } catch (failure: Exception) {
                error = failure.message ?: "Could not save the CalDAV account."
            } finally {
                saving = false
            }
        }
    }

    LaunchedEffect(initialCheckOnOpen) {
        if (initialCheckOnOpen) {
            runCheck()
        }
    }

    LaunchedEffect(passwordState.text) {
        checkResult = null
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        modifier = Modifier.widthIn(max = 520.dp),
        title = { Text("CalDAV account") },
        text = {
            Box {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Connect to your calendar server. Use its origin, not a calendar collection URL.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                    )
                    OutlinedTextField(
                        value = serviceUrl,
                        onValueChange = {
                            serviceUrl = it
                            checkResult = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Server URL") },
                        placeholder = { Text("http://127.0.0.1:5232/") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions =
                            KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = {
                            username = it
                            checkResult = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Username") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions =
                            KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            ),
                        shape = RoundedCornerShape(12.dp),
                    )
                    OutlinedSecureTextField(
                        state = passwordState,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Password") },
                        enabled = !busy,
                        textObfuscationMode =
                            if (passwordVisible) {
                                TextObfuscationMode.Visible
                            } else {
                                TextObfuscationMode.RevealLastTyped
                            },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        onKeyboardAction = KeyboardActionHandler { submit() },
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                enabled = !busy,
                            ) {
                                Icon(
                                    imageVector =
                                        if (passwordVisible) {
                                            Icons.Default.VisibilityOff
                                        } else {
                                            Icons.Default.Visibility
                                        },
                                    contentDescription =
                                        if (passwordVisible) "Hide password" else "Show password",
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                    )
                    if (configuration.hasSavedPassword &&
                        serviceUrl.trimEnd('/') == configuration.serviceUrl.trimEnd('/') &&
                        username == configuration.username
                    ) {
                        Text(
                            "A password is already saved in the desktop keyring. Leave this blank to keep it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk,
                        )
                    }
                    Text(
                        "Passwords are stored in the Linux Secret Service. Syncs events with your CalDAV collections.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                    )
                    FilledTonalButton(
                        onClick = ::runCheck,
                        enabled = !busy,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                Icons.AutoMirrored.Filled.FactCheck,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(if (checking) "Checking sync config…" else "Check sync config")
                    }
                    checkResult?.let { result ->
                        val container =
                            if (result.ok) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            }
                        val ink =
                            if (result.ok) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        Surface(
                            color = container,
                            contentColor = ink,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector =
                                        if (result.ok) {
                                            Icons.Default.CheckCircle
                                        } else {
                                            Icons.Default.ErrorOutline
                                        },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp).padding(top = 1.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        result.summary,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        result.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                    error?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                Box(Modifier.matchParentSize()) {
                    CalendulaVerticalScrollbar(
                        adapter = rememberScrollbarAdapter(scrollState),
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = ::submit,
                shape = MaterialTheme.shapes.large,
            ) {
                Text(if (saving) "Saving…" else "Save")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                onClick = onDismiss,
                shape = MaterialTheme.shapes.large,
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
internal fun CalendarRow(
    calendar: CalendarItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
    checked: Boolean = calendar.visible,
) {
    MorphPressSurface(
        onClick = onClick,
        shape = shape,
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = CalendulaTokens.GroupedInset, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CalendulaTokens.GroupedInset),
        ) {
            CalendarColorChip(
                color = calendar.color,
                size = CalendulaTokens.CalendarChipSize,
                glyphSize = CalendulaTokens.CalendarGlyphSize,
            )
            Text(
                calendar.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!calendar.mutable) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = "Read-only calendar",
                    tint = MutedInk,
                    modifier = Modifier.size(16.dp),
                )
            }
            Checkbox(
                checked = checked,
                onCheckedChange = { onClick() },
            )
        }
    }
}
