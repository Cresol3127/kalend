package de.cresol.calendula

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private sealed interface CopyRunState {
    data object Idle : CopyRunState

    data class Running(
        val done: Int,
        val total: Int?,
    ) : CopyRunState

    data class Done(
        val result: CalendarCopyResult,
    ) : CopyRunState

    data class Cancelled(
        val done: Int,
        val total: Int?,
    ) : CopyRunState

    data class Failed(
        val message: String,
    ) : CopyRunState
}

@Composable
internal fun CopyEventsScreen(
    calendars: List<CalendarItem>,
    onCopyEvents: suspend (sourceId: String, targetId: String, onProgress: (Int, Int) -> Unit) -> CalendarCopyResult,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val sources = copySources(calendars)
    var sourceId by remember { mutableStateOf<String?>(null) }
    var targetId by remember { mutableStateOf<String?>(null) }
    var run by remember { mutableStateOf<CopyRunState>(CopyRunState.Idle) }
    var job by remember { mutableStateOf<Job?>(null) }
    val running = run is CopyRunState.Running
    val source = sources.firstOrNull { it.id == sourceId }
    val targets = copyTargets(calendars, sourceId)
    val target = targets.firstOrNull { it.id == targetId }

    fun startCopy() {
        val from = sourceId ?: return
        val to = targetId ?: return
        if (from == to || running) return
        job =
            scope.launch {
                run = CopyRunState.Running(0, null)
                try {
                    val result =
                        onCopyEvents(from, to) { done, total ->
                            run = CopyRunState.Running(done, total)
                        }
                    run = CopyRunState.Done(result)
                } catch (cancelled: CancellationException) {
                    val previous = run as? CopyRunState.Running
                    run = CopyRunState.Cancelled(previous?.done ?: 0, previous?.total)
                } catch (failure: Exception) {
                    run = CopyRunState.Failed(failure.message?.take(160) ?: "Couldn't copy the events.")
                }
            }
    }

    fun closeOrCancel() {
        val active = job
        if (active != null && running) {
            active.cancel()
        } else {
            onBack()
        }
    }

    RegisterOverlayDismiss(visible = !running) { closeOrCancel() }

    SettingsPageScaffold(
        title =
            when (val state = run) {
                is CopyRunState.Running -> "Copying events"
                is CopyRunState.Done ->
                    when {
                        state.result.failed == 0 -> "Copy complete"
                        state.result.imported == 0 -> "Copy stopped"
                        else -> "Copy partly complete"
                    }
                is CopyRunState.Cancelled -> "Copy cancelled"
                is CopyRunState.Failed -> "Copy failed"
                else -> if (sourceId == null) "Copy events" else "Copy into"
            },
        onBack = {
            when {
                running -> closeOrCancel()
                run !is CopyRunState.Idle -> {
                    run = CopyRunState.Idle
                    targetId = null
                }
                sourceId != null -> {
                    sourceId = null
                    targetId = null
                }
                else -> onBack()
            }
        },
        modifier = modifier,
    ) {
        when (val state = run) {
            is CopyRunState.Idle -> {
                if (sourceId == null) {
                    Text(
                        "Copy events from one calendar into another. The original calendar stays as it is, " +
                            "and cancelled events are left out.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                    )
                    Spacer(Modifier.height(16.dp))
                    if (sources.isEmpty()) {
                        Text(
                            "There are no two calendars to copy between yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedInk,
                        )
                    } else {
                        SectionLabel("Copy from")
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            sources.forEachIndexed { index, calendar ->
                                CopyCalendarRow(
                                    calendar = calendar,
                                    shape = groupedRowShape(index, sources.size),
                                    onClick = {
                                        sourceId = calendar.id
                                        targetId = null
                                    },
                                )
                            }
                        }
                    }
                } else {
                    val from = source
                    Text(
                        "Choose where the copied events should go. Existing events with the same identity are skipped.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                    )
                    Spacer(Modifier.height(12.dp))
                    CopyRouteCard(from = from, to = target)
                    Spacer(Modifier.height(16.dp))
                    if (targets.isEmpty()) {
                        Text(
                            "Create another writable calendar to copy into.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedInk,
                        )
                    } else {
                        SectionLabel("Copy into")
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            targets.forEachIndexed { index, calendar ->
                                CopyCalendarRow(
                                    calendar = calendar,
                                    selected = calendar.id == targetId,
                                    shape = groupedRowShape(index, targets.size),
                                    onClick = { targetId = calendar.id },
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = { startCopy() },
                            enabled = targetId != null && targetId != sourceId,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Copy events")
                        }
                    }
                }
            }
            is CopyRunState.Running -> {
                Text(
                    state.total?.let { "${state.done} of $it" } ?: "Reading events…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                if (state.total != null && state.total > 0) {
                    LinearProgressIndicator(
                        progress = { (state.done.toFloat() / state.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(16.dp))
                CopyRouteCard(from = source, to = target)
                Spacer(Modifier.height(20.dp))
                OutlinedButton(onClick = { closeOrCancel() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancel")
                }
            }
            is CopyRunState.Done -> {
                CopyRouteCard(from = source, to = target)
                Spacer(Modifier.height(16.dp))
                Text(
                    calendarCopySummary(state.result),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.result.failed > 0 || state.result.notAttempted > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Some events could not be copied. You can try again from the same calendar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                    Text("Close")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        run = CopyRunState.Idle
                        sourceId = null
                        targetId = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Copy more")
                }
            }
            is CopyRunState.Cancelled -> {
                Text(
                    "Stopped after ${state.done}${state.total?.let { " of $it" } ?: ""}. " +
                        "Events already copied stay in the target calendar.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                    Text("Close")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        run = CopyRunState.Idle
                        sourceId = null
                        targetId = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Try again")
                }
            }
            is CopyRunState.Failed -> {
                Text(
                    state.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = {
                        run = CopyRunState.Idle
                        startCopy()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Retry")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun CopyCalendarRow(
    calendar: CalendarItem,
    shape: androidx.compose.ui.graphics.Shape,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    SettingsActionRow(
        title = calendar.name,
        subtitle =
            when {
                selected -> "Selected"
                !calendar.mutable -> "Read-only · copied from"
                else -> calendar.owner
            },
        shape = shape,
        leading = {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) calendar.color else calendar.color.copy(alpha = 0.75f)),
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun CopyRouteCard(
    from: CalendarItem?,
    to: CalendarItem?,
) {
    Surface(
        shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("From", style = MaterialTheme.typography.labelSmall, color = MutedInk)
                Text(
                    from?.name ?: "Choose a calendar",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Default.ArrowForward,
                contentDescription = null,
                tint = MutedInk,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("To", style = MaterialTheme.typography.labelSmall, color = MutedInk)
                Text(
                    to?.name ?: "Choose a calendar",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
