package de.cresol.calendula

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.roundToInt

/** Upstream Android Material 3 Expressive morphing loading indicator. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier.size(24.dp),
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    LoadingIndicator(
        modifier = modifier,
        color = color,
    )
}

/** A calendar's identity: a tinted rounded chip, like the Android drawer rows. */
@Composable
internal fun CalendarColorChip(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = CalendulaTokens.CalendarChipSize,
    glyphSize: Dp = CalendulaTokens.CalendarGlyphSize,
    shape: Shape = CircleShape,
) {
    val accent =
        calendarAccentColor(
            color,
            isDarkPalette,
            LocalCalendulaPreferences.current.harmoniseCalendarColors,
        )
    Box(
        modifier =
            modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.CalendarMonth,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(glyphSize),
        )
    }
}

/**
 * A frameless text input with placeholder, used by the title, location,
 * and notes in the event editor to match Calendula Android's borderless look.
 */
@Composable
internal fun InlineTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    singleLine: Boolean = true,
    minLines: Int = 1,
    enabled: Boolean = true,
) {
    val textColor =
        if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        textStyle = textStyle.copy(color = textColor),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { innerTextField ->
            Box {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
                innerTextField()
            }
        },
    )
}

/** A rounded grouped surface used by agenda rows, detail cards, and the editor. */
@Composable
internal fun GroupedCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
        color = color,
    ) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}

/** Clickable coffee-cup card shown for an empty day or empty agenda range. */
@Composable
internal fun EmptyScheduleCard(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (fillHeight) Modifier.fillMaxSize() else Modifier)
                    .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
        ) {
            Icon(
                Icons.Filled.Coffee,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** A label above a group of rows. */
@Composable
internal fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        modifier = modifier.padding(top = 8.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** One icon-led detail row inside a [GroupedCard]. */
@Composable
internal fun DetailInfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = MutedInk,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = titleStyle,
                color = Ink,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            trailing()
        }
    }
}

/** The Android app's now-line: an 8 dp primary dot and a 2 dp primary rule. */
@Composable
internal fun NowLine(
    hourHeight: Dp,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(60_000)
        }
    }
    val minutes = now.hour * 60 + now.minute
    Box(
        modifier =
            modifier
                .offset(y = hourHeight * (minutes / 60f) - CalendulaTokens.NowDotSize / 2)
                .fillMaxWidth()
                .height(CalendulaTokens.NowDotSize),
        contentAlignment = Alignment.CenterStart,
    ) {
        HorizontalDivider(
            Modifier.fillMaxWidth(),
            thickness = CalendulaTokens.NowLineWidth,
            color = MaterialTheme.colorScheme.primary,
        )
        Box(
            Modifier
                .size(CalendulaTokens.NowDotSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

internal val LocalOverlayDismissStack =
    staticCompositionLocalOf<SnapshotStateList<() -> Unit>?> { null }

/** Registers an active popup or dialog dismissal callback while [visible] is true. */
@Composable
internal fun RegisterOverlayDismiss(
    visible: Boolean,
    onDismiss: () -> Unit,
) {
    val stack = LocalOverlayDismissStack.current
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(stack, visible) {
        if (stack == null || !visible) {
            onDispose {}
        } else {
            val entry: () -> Unit = { currentOnDismiss() }
            stack.add(entry)
            onDispose { stack.remove(entry) }
        }
    }
}

/** Rounded M3 dropdown menu synced with the overlay Escape-dismissal stack. */
@Composable
internal fun CalendulaDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    RegisterOverlayDismiss(expanded, onDismissRequest)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.widthIn(min = 180.dp),
        shape = RoundedCornerShape(CalendulaTokens.PopupMenuCorner),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = content,
    )
}

/** Material 3 date picker dialog shared by the app bar, drawer, and event editor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarDatePickerDialog(
    initial: LocalDate,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    RegisterOverlayDismiss(true, onDismiss)
    val pickerState =
        rememberDatePickerState(
            initialSelectedDateMillis =
                initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onConfirm(
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(),
                        )
                    }
                },
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

/** Material 3 clock-dial time picker dialog shared across the event form and settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickerAlert(
    initial: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    RegisterOverlayDismiss(true, onDismiss)
    val state =
        rememberTimePickerState(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = LocalUse24HourFormat.current,
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(state.hour, state.minute)) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        text = {
            val scrollState = rememberScrollState()
            Box(Modifier.verticalScroll(scrollState)) {
                TimePicker(
                    state = state,
                    colors =
                        TimePickerDefaults.colors(
                            selectorColor = MaterialTheme.colorScheme.primary,
                            clockDialSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    modifier =
                        Modifier.graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                        },
                )
            }
        },
    )
}

/** Subtle pill-shaped vertical scrollbar styled for the active Material theme. */
@Composable
internal fun CalendulaVerticalScrollbar(
    adapter: ScrollbarAdapter,
    modifier: Modifier = Modifier,
) {
    val style =
        defaultScrollbarStyle().copy(
            thickness = 6.dp,
            shape = CircleShape,
            unhoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
            hoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.52f),
        )
    CompositionLocalProvider(LocalScrollbarStyle provides style) {
        VerticalScrollbar(
            adapter = adapter,
            modifier = modifier,
        )
    }
}

/**
 * Invokes [onClick] with the pointer position on an unconsumed secondary
 * (right-button) press when [enabled] is true.
 */
internal fun Modifier.onSecondaryClick(
    enabled: Boolean = true,
    onClick: (Offset) -> Unit,
): Modifier =
    pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Press &&
                    event.buttons.isSecondaryPressed &&
                    event.changes.any { !it.isConsumed }
                ) {
                    val position = event.changes.first().position
                    event.changes.forEach { it.consume() }
                    onClick(position)
                }
            }
        }
    }

/** Title shown for an event that was saved or drafted without one. */
internal fun displayEventTitle(title: String): String = title.ifBlank { "(No title)" }

/** Shared rounded context menu for event cards and rows. */
@Composable
internal fun EventContextMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    canEdit: Boolean,
    canDuplicate: Boolean,
    onView: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    anchorOffset: Offset = Offset.Zero,
) {
    CursorContextMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        anchorOffset = anchorOffset,
    ) {
        EventContextMenuItem(
            label = "View details",
            icon = Icons.Outlined.Visibility,
            onDismiss = onDismiss,
            onClick = onView,
        )
        if (canEdit) {
            EventContextMenuItem(
                label = "Edit",
                icon = Icons.Default.Edit,
                onDismiss = onDismiss,
                onClick = onEdit,
            )
        }
        if (canDuplicate) {
            EventContextMenuItem(
                label = "Duplicate",
                icon = Icons.Default.ContentCopy,
                onDismiss = onDismiss,
                onClick = onDuplicate,
            )
        }
        if (canEdit) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            EventContextMenuItem(
                label = "Delete",
                icon = Icons.Default.Delete,
                onDismiss = onDismiss,
                onClick = onDelete,
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Shared rounded context menu for creating a new event at the pointer position. */
@Composable
internal fun NewEventContextMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onCreateEvent: () -> Unit,
    anchorOffset: Offset = Offset.Zero,
) {
    CursorContextMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        anchorOffset = anchorOffset,
    ) {
        EventContextMenuItem(
            label = "New event",
            icon = Icons.Default.Add,
            onDismiss = onDismiss,
            onClick = onCreateEvent,
        )
    }
}

@Composable
internal fun CursorContextMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchorOffset: Offset,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier
            .offset { IntOffset(anchorOffset.x.roundToInt(), anchorOffset.y.roundToInt()) }
            .size(0.dp),
    ) {
        CalendulaDropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            content = content,
        )
    }
}

@Composable
private fun EventContextMenuItem(
    label: String,
    icon: ImageVector,
    onDismiss: () -> Unit,
    onClick: () -> Unit,
    tint: Color? = null,
) {
    DropdownMenuItem(
        text = {
            if (tint != null) {
                Text(label, color = tint)
            } else {
                Text(label)
            }
        },
        leadingIcon = {
            if (tint != null) {
                Icon(icon, contentDescription = null, tint = tint)
            } else {
                Icon(icon, contentDescription = null)
            }
        },
        onClick = {
            onClick()
            onDismiss()
        },
    )
}
