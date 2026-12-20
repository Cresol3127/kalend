package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventGuest
import de.cresol.calendula.core.domain.EventStatus
import de.cresol.calendula.core.domain.EventVisibility
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class EditorSubScreen {
    Form,
    CalendarPicker,
    MoreFields,
    TimeZonePicker,
    ReminderPicker,
    RecurrencePicker,
    AvailabilityPicker,
    StatusPicker,
    VisibilityPicker,
    ColorPicker,
    GuestsEditor,
}

internal enum class MoreFieldKind(
    val title: String,
    val icon: ImageVector,
) {
    TIME_ZONE("Time zone", Icons.Default.Public),
    REMINDERS("Reminders", Icons.Default.Notifications),
    RECURRENCE("Recurrence", Icons.Default.Repeat),
    AVAILABILITY("Availability", Icons.Default.EventAvailable),
    STATUS("Status", Icons.Default.CheckCircleOutline),
    VISIBILITY("Visibility", Icons.Default.Lock),
    COLOR("Color", Icons.Default.Palette),
    GUESTS("Guests", Icons.Default.Group),
}

private data class RecurrenceOption(
    val label: String,
    val rule: String?,
)

private val recurrenceOptions =
    listOf(
        RecurrenceOption("Does not repeat", null),
        RecurrenceOption("Daily", "FREQ=DAILY"),
        RecurrenceOption("Weekly", "FREQ=WEEKLY"),
        RecurrenceOption("Monthly", "FREQ=MONTHLY"),
        RecurrenceOption("Yearly", "FREQ=YEARLY"),
    )

private val reminderPresetMinutes = listOf(0, 5, 10, 15, 30, 60, 120, 1440)

/**
 * The Android detail/edit screen, adapted to a desktop window: a full-screen
 * surface with its own top bar, a centred column of grouped cards, and
 * full-screen Calendar / More-fields sub-screens.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Inspector(
    event: CalendarEntry?,
    calendars: List<CalendarItem>,
    onClose: () -> Unit,
    onSave: suspend (original: CalendarEntry, updated: CalendarEntry) -> Unit,
    onDelete: suspend (String) -> Unit,
    modifier: Modifier = Modifier,
    startEditing: Boolean = false,
    onDuplicate: ((String) -> Unit)? = null,
    canDuplicate: Boolean = true,
    onShareIcs: ((CalendarEntry) -> Unit)? = null,
    onOpenCalendarsSettings: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val preferences = LocalCalendulaPreferences.current
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        if (event == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nothing selected", style = MaterialTheme.typography.titleMedium)
                Text("Select an event to see its details.", color = MutedInk)
            }
        } else {
            val calendar = calendars.firstOrNull { it.id == event.calendarId }
            val canEdit =
                event.isUnsavedDraft ||
                    event.domainEvent == null ||
                    calendar?.mutable == true &&
                    (event.domainEvent.etag != null || event.isPendingCreate)
            val scheduleEditable =
                event.domainEvent?.let { domainEvent ->
                    domainEvent.recurrenceRule == null &&
                        domainEvent.recurrenceId == null &&
                        domainEvent.exceptionDates.isEmpty()
                } ?: true
            // Saved events can also be moved to another writable calendar;
            // pushEvent() re-files them on save.
            val calendarEditable = calendars.any { it.mutable }
            val recurrenceEditable = event.isUnsavedDraft
            var editing by remember(event.id, startEditing) {
                mutableStateOf(event.isUnsavedDraft || (startEditing && canEdit))
            }
            var editingBase by remember(event.id, startEditing) {
                mutableStateOf(if (event.isUnsavedDraft || (startEditing && canEdit)) event else null)
            }
            var draft by remember(event.id, startEditing) { mutableStateOf(event.editorDraft()) }
            var draftReminder by remember(event.id, startEditing) { mutableStateOf(event.reminder) }
            var revealedFields by remember(event.id, startEditing, preferences.defaultFormFields) {
                mutableStateOf(if (event.isUnsavedDraft) preferences.defaultFormFields else emptySet())
            }
            val titleFocusRequester = remember(event.id, startEditing) { FocusRequester() }
            var subScreen by remember(event.id, startEditing) { mutableStateOf(EditorSubScreen.Form) }
            var pickStartDate by remember(event.id) { mutableStateOf(false) }
            var pickEndDate by remember(event.id) { mutableStateOf(false) }
            var pickStartTime by remember(event.id) { mutableStateOf(false) }
            var pickEndTime by remember(event.id) { mutableStateOf(false) }
            var saving by remember(event.id) { mutableStateOf(false) }
            var saveError by remember(event.id) { mutableStateOf<String?>(null) }
            var confirmDeleteEvent by remember(event.id) { mutableStateOf(false) }
            var eventActionsOpen by remember(event.id) { mutableStateOf(false) }
            LaunchedEffect(event.id, editing, preferences.autofocusEventTitle) {
                if (event.isUnsavedDraft && editing && preferences.autofocusEventTitle) {
                    titleFocusRequester.requestFocus()
                }
            }
            val draftError = draft.validationError(scheduleEditable)
            val scheduleError = draftError?.takeUnless { it == "Choose a calendar." }
            val displayedCalendar =
                calendars.firstOrNull { it.id == if (editing) draft.calendarId else event.calendarId } ?: calendar
            val displayedColor =
                if (editing) {
                    draft.colorArgb?.let(::Color) ?: displayedCalendar?.color ?: Lavender
                } else {
                    event.colorOverride ?: displayedCalendar?.color ?: Lavender
                }

            fun stepBackSubScreen() {
                subScreen =
                    when (subScreen) {
                        EditorSubScreen.Form,
                        EditorSubScreen.CalendarPicker,
                        EditorSubScreen.MoreFields,
                        -> EditorSubScreen.Form
                        EditorSubScreen.TimeZonePicker,
                        EditorSubScreen.ReminderPicker,
                        EditorSubScreen.RecurrencePicker,
                        EditorSubScreen.AvailabilityPicker,
                        EditorSubScreen.StatusPicker,
                        EditorSubScreen.VisibilityPicker,
                        EditorSubScreen.ColorPicker,
                        EditorSubScreen.GuestsEditor,
                        -> EditorSubScreen.MoreFields
                    }
            }

            RegisterOverlayDismiss(visible = editing && subScreen != EditorSubScreen.Form) {
                stepBackSubScreen()
            }

            // Closing an editor that holds edits asks first, as on the phone.
            var confirmDiscard by remember(event.id) { mutableStateOf(false) }

            fun hasUnsavedEdits(): Boolean {
                val base = editingBase ?: return false
                return draft != base.editorDraft() || draftReminder != event.reminder
            }

            fun cancelEditing(discard: Boolean = false) {
                if (saving) return
                if (!discard && hasUnsavedEdits()) {
                    confirmDiscard = true
                    return
                }
                if (!event.isUnsavedDraft) {
                    editing = false
                    editingBase = null
                    draft = event.editorDraft()
                    draftReminder = event.reminder
                    revealedFields = emptySet()
                    subScreen = EditorSubScreen.Form
                    saveError = null
                } else {
                    onClose()
                }
            }

            fun saveDraft() {
                if (saving || draftError != null) return
                val original = editingBase ?: event
                val updated =
                    try {
                        draft
                            .toCalendarEntry(
                                base = original,
                                scheduleEditable = scheduleEditable,
                                calendarEditable = calendarEditable,
                                recurrenceEditable = recurrenceEditable,
                            ).let { entry ->
                                if (original.domainEvent == null) {
                                    entry.copy(reminder = draftReminder)
                                } else {
                                    entry
                                }
                            }
                    } catch (failure: Exception) {
                        saveError = failure.message ?: "Could not validate this event."
                        return
                    }
                if (updated == original && draftReminder == original.reminder) {
                    editing = false
                    editingBase = null
                    subScreen = EditorSubScreen.Form
                    return
                }
                scope.launch {
                    saving = true
                    saveError = null
                    try {
                        onSave(original, updated)
                        editing = false
                        editingBase = null
                        subScreen = EditorSubScreen.Form
                    } catch (failure: Exception) {
                        saveError = failure.message?.take(140) ?: "Could not save this event."
                    } finally {
                        saving = false
                    }
                }
            }

            val handleCtrlEnterSave by rememberUpdatedState {
                if (
                    editing &&
                    subScreen == EditorSubScreen.Form &&
                    !saving &&
                    draftError == null &&
                    canEdit &&
                    !confirmDeleteEvent &&
                    !pickStartDate &&
                    !pickEndDate
                ) {
                    saveDraft()
                    true
                } else {
                    false
                }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { keyEvent ->
                        if (
                            keyEvent.type == KeyEventType.KeyDown &&
                            keyEvent.isCtrlPressed &&
                            !keyEvent.isAltPressed &&
                            (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                        ) {
                            handleCtrlEnterSave()
                        } else {
                            false
                        }
                    },
            ) {
                val effectsSpec = rememberCalendarFadeSpec()
                val slideSpec = rememberCalendarSlideSpec()
                val sizeSpec = rememberCalendarSizeSpec()
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (editing && subScreen != EditorSubScreen.Form) {
                            IconButton(onClick = ::stepBackSubScreen, enabled = !saving) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                            Text(
                                subScreenTitle(subScreen),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                            Spacer(Modifier.weight(1f))
                        } else {
                            IconButton(
                                onClick = { if (editing) cancelEditing() else onClose() },
                                enabled = !saving,
                            ) {
                                Icon(
                                    if (editing) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (editing) "Cancel editing" else "Back",
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            AnimatedContent(
                                targetState = editing,
                                transitionSpec = {
                                    fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec)
                                },
                                label = "inspector-topbar-actions",
                            ) { isEditing ->
                                if (isEditing) {
                                    val primaryLabel =
                                        when {
                                            event.isUnsavedDraft && saving -> "Creating…"
                                            event.isUnsavedDraft -> "Create"
                                            saving -> "Saving…"
                                            else -> "Save"
                                        }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (!event.isUnsavedDraft && canEdit) {
                                            EventActionsMenu(
                                                event = event,
                                                onDuplicate = onDuplicate,
                                                canDuplicate = canDuplicate,
                                                onShareIcs = onShareIcs,
                                                onDelete = { confirmDeleteEvent = true },
                                            )
                                        }
                                        Button(
                                            onClick = ::saveDraft,
                                            enabled = !saving && draftError == null && canEdit,
                                            shape = MaterialTheme.shapes.large,
                                            colors =
                                                ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                                ),
                                        ) {
                                            Text(primaryLabel)
                                        }
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (onShareIcs != null) {
                                            IconButton(onClick = { onShareIcs(event) }) {
                                                Icon(Icons.Default.Share, contentDescription = "Export .ics")
                                            }
                                        }
                                        if (onDuplicate != null && canDuplicate) {
                                            IconButton(onClick = { onDuplicate(event.id) }) {
                                                Icon(
                                                    Icons.Default.ContentCopy,
                                                    contentDescription = "Duplicate event",
                                                )
                                            }
                                        }
                                        if (canEdit) {
                                            IconButton(
                                                onClick = {
                                                    editingBase = event
                                                    draft = event.editorDraft()
                                                    draftReminder = event.reminder
                                                    revealedFields = emptySet()
                                                    subScreen = EditorSubScreen.Form
                                                    editing = true
                                                    saveError = null
                                                },
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit event")
                                            }
                                            IconButton(onClick = { confirmDeleteEvent = true }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete event")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val accent =
                    calendarAccentColor(
                        displayedColor,
                        isDarkPalette,
                        preferences.harmoniseCalendarColors,
                    )

                fun subScreenDepth(screen: EditorSubScreen): Int =
                    when (screen) {
                        EditorSubScreen.Form -> 0
                        EditorSubScreen.CalendarPicker,
                        EditorSubScreen.MoreFields,
                        -> 1
                        else -> 2
                    }
                val displayedSubScreen = if (editing) subScreen else EditorSubScreen.Form
                AnimatedContent(
                    targetState = displayedSubScreen,
                    transitionSpec = {
                        val initialDepth = subScreenDepth(initialState)
                        val targetDepth = subScreenDepth(targetState)
                        when {
                            targetDepth > initialDepth ->
                                directionalSlideTransition(
                                    forward = true,
                                    slideSpec = slideSpec,
                                    fadeSpec = effectsSpec,
                                    travelFraction = 4,
                                )
                            targetDepth < initialDepth ->
                                directionalSlideTransition(
                                    forward = false,
                                    slideSpec = slideSpec,
                                    fadeSpec = effectsSpec,
                                    travelFraction = 4,
                                )
                            else -> fadeThroughTransition(effectsSpec)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "inspector-subscreen",
                ) { activeSubScreen ->
                    if (activeSubScreen != EditorSubScreen.Form) {
                        when (activeSubScreen) {
                            EditorSubScreen.CalendarPicker ->
                                EditorCalendarPickerPane(
                                    calendars = calendars,
                                    selectedCalendarId = draft.calendarId,
                                    onSelect = { chosenId ->
                                        draft = draft.copy(calendarId = chosenId)
                                        subScreen = EditorSubScreen.Form
                                    },
                                    onOpenCalendarsSettings = onOpenCalendarsSettings,
                                )

                            EditorSubScreen.MoreFields ->
                                EditorMoreFieldsMenuPane(
                                    draft = draft,
                                    recurrenceEditable = recurrenceEditable,
                                    onSelectField = { field ->
                                        revealedFields = revealedFields + field
                                        subScreen =
                                            when (field) {
                                                MoreFieldKind.TIME_ZONE -> EditorSubScreen.TimeZonePicker
                                                MoreFieldKind.REMINDERS -> EditorSubScreen.ReminderPicker
                                                MoreFieldKind.RECURRENCE -> EditorSubScreen.RecurrencePicker
                                                MoreFieldKind.AVAILABILITY -> EditorSubScreen.AvailabilityPicker
                                                MoreFieldKind.STATUS -> EditorSubScreen.StatusPicker
                                                MoreFieldKind.VISIBILITY -> EditorSubScreen.VisibilityPicker
                                                MoreFieldKind.COLOR -> EditorSubScreen.ColorPicker
                                                MoreFieldKind.GUESTS -> EditorSubScreen.GuestsEditor
                                            }
                                    },
                                )

                            EditorSubScreen.TimeZonePicker ->
                                EditorTimeZonePickerPane(
                                    timeKind = draft.timeKind,
                                    timeZoneId = draft.timeZoneId,
                                    onSelect = { kind, zoneId ->
                                        draft = draft.copy(timeKind = kind, timeZoneId = zoneId)
                                        subScreen = EditorSubScreen.Form
                                    },
                                )

                            EditorSubScreen.ReminderPicker ->
                                EditorReminderPickerPane(
                                    selectedMinutes = draft.reminderMinutes,
                                    onChange = { draft = draft.copy(reminderMinutes = it) },
                                )

                            EditorSubScreen.RecurrencePicker ->
                                EditorRecurrencePickerPane(
                                    currentRule = draft.recurrenceRule,
                                    editable = recurrenceEditable && scheduleEditable,
                                    onSelect = { rule ->
                                        draft = draft.copy(recurrenceRule = rule)
                                        subScreen = EditorSubScreen.Form
                                    },
                                )

                            EditorSubScreen.AvailabilityPicker ->
                                EditorChoicePickerPane(
                                    options = listOf(null to "Calendar default") + EventAvailability.entries.map { it to it.label },
                                    selected = draft.availability,
                                    onSelect = { chosen ->
                                        draft = draft.copy(availability = chosen)
                                        subScreen = EditorSubScreen.Form
                                    },
                                )

                            EditorSubScreen.StatusPicker ->
                                EditorChoicePickerPane(
                                    options = listOf(null to "None") + EventStatus.entries.map { it to it.label },
                                    selected = draft.status,
                                    onSelect = { chosen ->
                                        draft = draft.copy(status = chosen)
                                        subScreen = EditorSubScreen.Form
                                    },
                                )

                            EditorSubScreen.VisibilityPicker ->
                                EditorChoicePickerPane(
                                    options = listOf(null to "Default") + EventVisibility.entries.map { it to it.label },
                                    selected = draft.visibility,
                                    onSelect = { chosen ->
                                        draft = draft.copy(visibility = chosen)
                                        subScreen = EditorSubScreen.Form
                                    },
                                )

                            EditorSubScreen.ColorPicker ->
                                EditorColorPickerPane(
                                    selectedArgb = draft.colorArgb,
                                    onSelect = { argb ->
                                        draft = draft.copy(colorArgb = argb)
                                        subScreen = EditorSubScreen.Form
                                    },
                                )

                            EditorSubScreen.GuestsEditor ->
                                EditorGuestsPane(
                                    guests = draft.guests,
                                    onChange = { draft = draft.copy(guests = it) },
                                )

                            EditorSubScreen.Form -> Unit
                        }
                    } else {
                        val scrollState = rememberScrollState()
                        Box(Modifier.fillMaxSize()) {
                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .verticalScroll(scrollState)
                                        .padding(horizontal = 24.dp, vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AnimatedContent(
                                    targetState = editing,
                                    transitionSpec = {
                                        fadeThroughTransition(effectsSpec)
                                    },
                                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                                    label = "inspector-body",
                                ) { isEditing ->
                                    Column(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .animateContentSize(sizeSpec),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        if (isEditing) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                InlineTextField(
                                                    value = draft.title,
                                                    onValueChange = { draft = draft.copy(title = it) },
                                                    placeholder = "Add title",
                                                    textStyle =
                                                        MaterialTheme.typography.headlineMedium.copy(
                                                            fontWeight = FontWeight.SemiBold,
                                                        ),
                                                    singleLine = false,
                                                    enabled = !saving,
                                                    modifier =
                                                        Modifier
                                                            .fillMaxWidth()
                                                            .focusRequester(titleFocusRequester),
                                                )
                                                Box(
                                                    Modifier
                                                        .width(48.dp)
                                                        .height(3.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(accent),
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))

                                            // 1. Time / Schedule Card
                                            GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Default.Schedule,
                                                        contentDescription = null,
                                                        tint = MutedInk,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                    Text(
                                                        "All day",
                                                        modifier = Modifier.weight(1f),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                    Switch(
                                                        checked = draft.isAllDay,
                                                        onCheckedChange = { draft = draft.copy(isAllDay = it) },
                                                        modifier = Modifier.semantics { contentDescription = "All-day event" },
                                                        enabled = !saving && scheduleEditable,
                                                    )
                                                }
                                                Spacer(Modifier.height(14.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    Spacer(Modifier.width(24.dp))
                                                    Text(
                                                        "Starts",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MutedInk,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    DatePickerFieldButton(
                                                        isoDate = draft.startDate,
                                                        enabled = !saving && scheduleEditable,
                                                        onClick = { pickStartDate = true },
                                                    )
                                                    if (!draft.isAllDay) {
                                                        TimePickerFieldButton(
                                                            hhMmTime = draft.startTime,
                                                            enabled = !saving && scheduleEditable,
                                                            onClick = { pickStartTime = true },
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(10.dp))
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    Spacer(Modifier.width(24.dp))
                                                    Text(
                                                        "Ends",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MutedInk,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    DatePickerFieldButton(
                                                        isoDate = draft.endDate,
                                                        enabled = !saving && scheduleEditable,
                                                        onClick = { pickEndDate = true },
                                                    )
                                                    if (!draft.isAllDay) {
                                                        TimePickerFieldButton(
                                                            hhMmTime = draft.endTime,
                                                            enabled = !saving && scheduleEditable,
                                                            onClick = { pickEndTime = true },
                                                        )
                                                    }
                                                }
                                                if (!scheduleEditable) {
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(
                                                        "This recurring event’s schedule is preserved. " +
                                                            "Recurrence editing is not available yet.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MutedInk,
                                                        modifier = Modifier.padding(start = 40.dp),
                                                    )
                                                }
                                                scheduleError?.let { message ->
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(
                                                        message,
                                                        color = MaterialTheme.colorScheme.error,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        modifier = Modifier.padding(start = 40.dp),
                                                    )
                                                }
                                            }

                                            // 2. Calendar Card (opens full-screen Calendar picker)
                                            val editableCalendars = calendars.filter { it.mutable }
                                            val canPickCalendar = calendarEditable && editableCalendars.isNotEmpty()
                                            MorphPressSurface(
                                                onClick = {
                                                    if (canPickCalendar && !saving) {
                                                        subScreen = EditorSubScreen.CalendarPicker
                                                    }
                                                },
                                                enabled = canPickCalendar && !saving,
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(20.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Default.CalendarMonth,
                                                        contentDescription = null,
                                                        tint = accent,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                    Column(Modifier.weight(1f)) {
                                                        Text(
                                                            displayedCalendar?.name ?: "Choose calendar",
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.Medium,
                                                        )
                                                        Text(
                                                            displayedCalendar?.owner ?: "Calendula Desktop",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MutedInk,
                                                        )
                                                    }
                                                }
                                            }

                                            // 3. Location Card
                                            GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Default.Place,
                                                        contentDescription = null,
                                                        tint = MutedInk,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                    InlineTextField(
                                                        value = draft.location,
                                                        onValueChange = { draft = draft.copy(location = it) },
                                                        placeholder = "Location",
                                                        singleLine = true,
                                                        enabled = !saving,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }

                                            // 4. Description Card
                                            GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                Row(
                                                    verticalAlignment = Alignment.Top,
                                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                ) {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.Notes,
                                                        contentDescription = null,
                                                        tint = MutedInk,
                                                        modifier = Modifier.size(24.dp).padding(top = 2.dp),
                                                    )
                                                    InlineTextField(
                                                        value = draft.description,
                                                        onValueChange = { draft = draft.copy(description = it) },
                                                        placeholder = "Description",
                                                        minLines = 3,
                                                        singleLine = false,
                                                        enabled = !saving,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }

                                            // 5. Revealed/Populated More Fields Cards
                                            if (MoreFieldKind.TIME_ZONE in revealedFields ||
                                                draft.timeKind == EventTimeKind.FLOATING ||
                                                (draft.timeZoneId != null && draft.timeZoneId != ZoneId.systemDefault().id)
                                            ) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.Public,
                                                    title = "Time zone",
                                                    value =
                                                        if (draft.timeKind == EventTimeKind.FLOATING) {
                                                            "Floating (no time zone)"
                                                        } else {
                                                            draft.timeZoneId ?: ZoneId.systemDefault().id
                                                        },
                                                    enabled = !saving && scheduleEditable,
                                                    onClick = { subScreen = EditorSubScreen.TimeZonePicker },
                                                )
                                            }
                                            if (MoreFieldKind.REMINDERS in revealedFields || draft.reminderMinutes.isNotEmpty()) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.Notifications,
                                                    title = "Reminders",
                                                    value =
                                                        formatReminderSummary(draft.reminderMinutes)
                                                            .ifBlank { "No reminders" },
                                                    enabled = !saving,
                                                    onClick = { subScreen = EditorSubScreen.ReminderPicker },
                                                )
                                            }
                                            if (MoreFieldKind.RECURRENCE in revealedFields || !draft.recurrenceRule.isNullOrBlank()) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.Repeat,
                                                    title = "Recurrence",
                                                    value = formatRecurrenceLabel(draft.recurrenceRule),
                                                    enabled = !saving,
                                                    onClick = { subScreen = EditorSubScreen.RecurrencePicker },
                                                )
                                            }
                                            if (MoreFieldKind.AVAILABILITY in revealedFields || draft.availability != null) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.EventAvailable,
                                                    title = "Availability",
                                                    value = draft.availability?.label ?: "Calendar default",
                                                    enabled = !saving,
                                                    onClick = { subScreen = EditorSubScreen.AvailabilityPicker },
                                                )
                                            }
                                            if (MoreFieldKind.STATUS in revealedFields || draft.status != null) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.CheckCircleOutline,
                                                    title = "Status",
                                                    value = draft.status?.label ?: "None",
                                                    enabled = !saving,
                                                    onClick = { subScreen = EditorSubScreen.StatusPicker },
                                                )
                                            }
                                            if (MoreFieldKind.VISIBILITY in revealedFields || draft.visibility != null) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.Lock,
                                                    title = "Visibility",
                                                    value = draft.visibility?.label ?: "Default",
                                                    enabled = !saving,
                                                    onClick = { subScreen = EditorSubScreen.VisibilityPicker },
                                                )
                                            }
                                            if (MoreFieldKind.COLOR in revealedFields || draft.colorArgb != null) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.Palette,
                                                    title = "Color",
                                                    value =
                                                        draft.colorArgb?.let { "#%06X".format(it and 0xFFFFFF) }
                                                            ?: "Calendar default",
                                                    iconTint = draft.colorArgb?.let(::Color) ?: MutedInk,
                                                    enabled = !saving,
                                                    onClick = { subScreen = EditorSubScreen.ColorPicker },
                                                )
                                            }
                                            if (MoreFieldKind.GUESTS in revealedFields || draft.guests.isNotEmpty()) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.Group,
                                                    title = "Guests",
                                                    value =
                                                        if (draft.guests.isEmpty()) {
                                                            "No guests"
                                                        } else {
                                                            draft.guests.joinToString { it.name ?: it.email }
                                                        },
                                                    enabled = !saving,
                                                    onClick = { subScreen = EditorSubScreen.GuestsEditor },
                                                )
                                            }

                                            Box(
                                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                TextButton(
                                                    onClick = { subScreen = EditorSubScreen.MoreFields },
                                                    enabled = !saving,
                                                ) {
                                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("More fields")
                                                }
                                            }

                                            saveError?.let { message ->
                                                Text(
                                                    message,
                                                    color = MaterialTheme.colorScheme.error,
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            }
                                        } else {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    displayEventTitle(event.title),
                                                    style = MaterialTheme.typography.headlineMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Ink,
                                                )
                                                Box(
                                                    Modifier
                                                        .width(48.dp)
                                                        .height(3.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(accent),
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            val use24Hour = LocalUse24HourFormat.current
                                            GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                DetailInfoRow(
                                                    icon = Icons.Default.Schedule,
                                                    title =
                                                        event.date.format(
                                                            DateTimeFormatter.ofPattern(
                                                                "EEEE, MMMM d, yyyy",
                                                                Locale.getDefault(),
                                                            ),
                                                        ),
                                                    subtitle =
                                                        if (event.isAllDay) {
                                                            "All day"
                                                        } else {
                                                            formatClockRange(event.start, event.end, use24Hour)
                                                        },
                                                )
                                            }
                                            GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Default.CalendarMonth,
                                                        contentDescription = null,
                                                        tint = accent,
                                                        modifier = Modifier.size(24.dp),
                                                    )
                                                    Text(
                                                        calendar?.name ?: "Personal",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = Ink,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                            if (event.location.isNotBlank()) {
                                                GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                    ) {
                                                        Icon(
                                                            Icons.Default.Place,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(24.dp),
                                                        )
                                                        Text(
                                                            event.location,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                }
                                            }
                                            if (event.description.isNotBlank()) {
                                                GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                    Row(
                                                        verticalAlignment = Alignment.Top,
                                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                    ) {
                                                        Icon(
                                                            Icons.AutoMirrored.Filled.Notes,
                                                            contentDescription = null,
                                                            tint = MutedInk,
                                                            modifier = Modifier.size(24.dp),
                                                        )
                                                        Text(
                                                            event.description,
                                                            modifier = Modifier.weight(1f),
                                                            color = Ink,
                                                            style = MaterialTheme.typography.bodyMedium,
                                                        )
                                                    }
                                                }
                                            }
                                            val detailReminders =
                                                event.domainEvent
                                                    ?.reminderMinutes
                                                    ?.let(::formatReminderSummary)
                                                    ?.takeIf(String::isNotBlank)
                                                    ?: event.reminder.takeIf(String::isNotBlank)
                                            if (detailReminders != null) {
                                                GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                    DetailInfoRow(
                                                        icon = Icons.Default.Notifications,
                                                        title = detailReminders,
                                                    )
                                                }
                                            }
                                            val domain = event.domainEvent
                                            if (domain?.recurrenceRule != null) {
                                                GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                    DetailInfoRow(
                                                        icon = Icons.Default.Repeat,
                                                        title = formatRecurrenceLabel(domain.recurrenceRule),
                                                    )
                                                }
                                            }
                                            if (domain != null &&
                                                (domain.availability != null || domain.status != null || domain.visibility != null)
                                            ) {
                                                val parts =
                                                    listOfNotNull(
                                                        domain.availability?.label,
                                                        domain.status?.label,
                                                        domain.visibility?.label,
                                                    )
                                                GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                    DetailInfoRow(
                                                        icon = Icons.Default.EventAvailable,
                                                        title = parts.joinToString(" · "),
                                                    )
                                                }
                                            }
                                            val detailGuests = domain?.guests.orEmpty()
                                            if (detailGuests.isNotEmpty()) {
                                                GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                                                    DetailInfoRow(
                                                        icon = Icons.Default.Group,
                                                        title = "Guests (${detailGuests.size})",
                                                        subtitle =
                                                            detailGuests.joinToString("\n") { guest ->
                                                                if (!guest.name.isNullOrBlank()) {
                                                                    "${guest.name} <${guest.email}>"
                                                                } else {
                                                                    guest.email
                                                                }
                                                            },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            CalendulaVerticalScrollbar(
                                adapter = rememberScrollbarAdapter(scrollState),
                                modifier =
                                    Modifier
                                        .align(Alignment.CenterEnd)
                                        .fillMaxHeight()
                                        .padding(end = 2.dp, top = 4.dp, bottom = 4.dp),
                            )
                        }
                    }
                }
            }

            if (pickStartDate) {
                val initial = runCatching { LocalDate.parse(draft.startDate.trim()) }.getOrElse { event.date }
                CalendarDatePickerDialog(
                    initial = initial,
                    onConfirm = { picked ->
                        val oldStart = runCatching { LocalDate.parse(draft.startDate.trim()) }.getOrNull()
                        val oldEnd = runCatching { LocalDate.parse(draft.endDate.trim()) }.getOrNull()
                        val shiftedEnd =
                            if (oldStart != null && oldEnd != null && !oldEnd.isBefore(oldStart)) {
                                picked.plusDays(oldEnd.toEpochDay() - oldStart.toEpochDay())
                            } else {
                                picked
                            }
                        draft = draft.copy(startDate = picked.toString(), endDate = shiftedEnd.toString())
                        pickStartDate = false
                    },
                    onDismiss = { pickStartDate = false },
                )
            }

            if (pickEndDate) {
                val initial = runCatching { LocalDate.parse(draft.endDate.trim()) }.getOrElse { event.endDate }
                CalendarDatePickerDialog(
                    initial = initial,
                    onConfirm = { picked ->
                        draft = draft.copy(endDate = picked.toString())
                        pickEndDate = false
                    },
                    onDismiss = { pickEndDate = false },
                )
            }

            if (pickStartTime) {
                val initial =
                    runCatching { LocalTime.parse(draft.startTime.trim()) }.getOrElse { event.start }
                TimePickerAlert(
                    initial = initial,
                    onConfirm = { picked ->
                        val startDateParsed =
                            runCatching { LocalDate.parse(draft.startDate.trim()) }.getOrNull()
                        val endDateParsed =
                            runCatching { LocalDate.parse(draft.endDate.trim()) }.getOrNull()
                        val oldStartTime =
                            runCatching { LocalTime.parse(draft.startTime.trim()) }.getOrNull()
                        val oldEndTime =
                            runCatching { LocalTime.parse(draft.endTime.trim()) }.getOrNull()
                        val formattedStart = String.format("%02d:%02d", picked.hour, picked.minute)
                        if (startDateParsed != null &&
                            endDateParsed != null &&
                            oldStartTime != null &&
                            oldEndTime != null
                        ) {
                            val oldStartDt = LocalDateTime.of(startDateParsed, oldStartTime)
                            val oldEndDt = LocalDateTime.of(endDateParsed, oldEndTime)
                            val duration = Duration.between(oldStartDt, oldEndDt)
                            if (!duration.isNegative && !duration.isZero) {
                                val newEndDt = LocalDateTime.of(startDateParsed, picked).plus(duration)
                                draft =
                                    draft.copy(
                                        startTime = formattedStart,
                                        endDate = newEndDt.toLocalDate().toString(),
                                        endTime =
                                            String.format(
                                                "%02d:%02d",
                                                newEndDt.hour,
                                                newEndDt.minute,
                                            ),
                                    )
                            } else {
                                draft = draft.copy(startTime = formattedStart)
                            }
                        } else {
                            draft = draft.copy(startTime = formattedStart)
                        }
                        pickStartTime = false
                    },
                    onDismiss = { pickStartTime = false },
                )
            }

            if (pickEndTime) {
                val initial =
                    runCatching { LocalTime.parse(draft.endTime.trim()) }.getOrElse { event.end }
                TimePickerAlert(
                    initial = initial,
                    onConfirm = { picked ->
                        draft =
                            draft.copy(
                                endTime = String.format("%02d:%02d", picked.hour, picked.minute),
                            )
                        pickEndTime = false
                    },
                    onDismiss = { pickEndTime = false },
                )
            }

            if (confirmDiscard) {
                RegisterOverlayDismiss(true) { if (!saving) confirmDiscard = false }
                AlertDialog(
                    onDismissRequest = { if (!saving) confirmDiscard = false },
                    title = { Text("Unsaved changes") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DiscardChoiceRow(
                                label = "Save changes",
                                enabled = !saving && draftError == null,
                                onClick = {
                                    confirmDiscard = false
                                    saveDraft()
                                },
                            )
                            DiscardChoiceRow(
                                label = "Discard changes",
                                enabled = !saving,
                                onClick = {
                                    confirmDiscard = false
                                    cancelEditing(discard = true)
                                },
                            )
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { confirmDiscard = false }, enabled = !saving) {
                            Text("Keep editing")
                        }
                    },
                )
            }

            if (confirmDeleteEvent) {
                RegisterOverlayDismiss(true) { if (!saving) confirmDeleteEvent = false }
                AlertDialog(
                    onDismissRequest = { if (!saving) confirmDeleteEvent = false },
                    title = { Text(if (event.isUnsavedDraft) "Delete this draft?" else "Delete event?") },
                    text = {
                        Text(
                            if (event.isUnsavedDraft) {
                                "This new event has not been saved."
                            } else {
                                "This will queue the event for deletion from its calendar."
                            },
                        )
                    },
                    confirmButton = {
                        DangerHoverButton(
                            label = "Delete",
                            enabled = !saving,
                            onClick = {
                                scope.launch {
                                    saving = true
                                    saveError = null
                                    try {
                                        onDelete(event.id)
                                        confirmDeleteEvent = false
                                        onClose()
                                    } catch (failure: Exception) {
                                        saveError = failure.message?.take(140) ?: "Could not delete this event."
                                        confirmDeleteEvent = false
                                    } finally {
                                        saving = false
                                    }
                                }
                            },
                        )
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { confirmDeleteEvent = false },
                            enabled = !saving,
                        ) {
                            Text("Keep event")
                        }
                    },
                )
            }
        }
    }
}

private fun subScreenTitle(subScreen: EditorSubScreen): String =
    when (subScreen) {
        EditorSubScreen.Form -> ""
        EditorSubScreen.CalendarPicker -> "Calendar"
        EditorSubScreen.MoreFields -> "More fields"
        EditorSubScreen.TimeZonePicker -> "Time zone"
        EditorSubScreen.ReminderPicker -> "Reminders"
        EditorSubScreen.RecurrencePicker -> "Recurrence"
        EditorSubScreen.AvailabilityPicker -> "Availability"
        EditorSubScreen.StatusPicker -> "Status"
        EditorSubScreen.VisibilityPicker -> "Visibility"
        EditorSubScreen.ColorPicker -> "Color"
        EditorSubScreen.GuestsEditor -> "Guests"
    }

/** Overflow menu for a saved event: duplicate, share, delete. */
@Composable
private fun EventActionsMenu(
    event: CalendarEntry,
    onDuplicate: ((String) -> Unit)?,
    canDuplicate: Boolean,
    onShareIcs: ((CalendarEntry) -> Unit)?,
    onDelete: () -> Unit,
) {
    var open by remember(event.id) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "More actions")
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(14.dp),
        ) {
            DropdownMenuItem(
                text = { Text("Duplicate") },
                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                enabled = onDuplicate != null && canDuplicate,
                onClick = {
                    open = false
                    onDuplicate?.invoke(event.id)
                },
            )
            DropdownMenuItem(
                text = { Text("Share") },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                enabled = onShareIcs != null,
                onClick = {
                    open = false
                    onShareIcs?.invoke(event)
                },
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                onClick = {
                    open = false
                    onDelete()
                },
            )
        }
    }
}

/** Full-width choice row used by the unsaved-changes sheet. */
@Composable
private fun DiscardChoiceRow(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) Ink else MutedInk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

/** Red label with no fill; a light wash appears only while hovered. */
@Composable
private fun DangerHoverButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.hoverable(interactionSource),
        shape = RoundedCornerShape(12.dp),
        color =
            if (hovered && enabled) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                Color.Transparent
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val tint =
                if (enabled) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                }
            Icon(Icons.Default.Delete, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = tint,
            )
        }
    }
}

@Composable
private fun DatePickerFieldButton(
    isoDate: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val label =
        remember(isoDate) {
            runCatching { LocalDate.parse(isoDate.trim()) }
                .getOrNull()
                ?.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault()))
                ?: isoDate
        }
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.hoverable(interactionSource),
        shape = RoundedCornerShape(10.dp),
        color =
            if (hovered && enabled) {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
            } else {
                Color.Transparent
            },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) Ink else MutedInk,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun TimePickerFieldButton(
    hhMmTime: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val use24Hour = LocalUse24HourFormat.current
    val label =
        remember(hhMmTime, use24Hour) {
            runCatching { LocalTime.parse(hhMmTime.trim()) }
                .getOrNull()
                ?.let { formatClockTime(it, use24Hour) }
                ?: hhMmTime
        }
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.hoverable(interactionSource),
        shape = RoundedCornerShape(10.dp),
        color =
            if (hovered && enabled) {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
            } else {
                Color.Transparent
            },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) Ink else MutedInk,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            maxLines = 1,
        )
    }
}

@Composable
private fun EditorFieldSummaryCard(
    icon: ImageVector,
    title: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    iconTint: Color = MutedInk,
) {
    MorphPressSurface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodySmall, color = MutedInk)
                Text(
                    value,
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MutedInk)
        }
    }
}

@Composable
private fun EditorCalendarPickerPane(
    calendars: List<CalendarItem>,
    selectedCalendarId: String,
    onSelect: (String) -> Unit,
    onOpenCalendarsSettings: (() -> Unit)?,
) {
    val editable = calendars.filter { it.mutable }
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "Your calendars",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MutedInk,
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp),
                )
                editable.groupBy(CalendarItem::owner).forEach { (owner, groupCalendars) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Surface(
                            shape = groupedRowShape(0, groupCalendars.size + 1),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(CalendulaTokens.CalendarChipSize)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Default.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Text(
                                    owner,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = Ink,
                                )
                            }
                        }
                        groupCalendars.forEachIndexed { index, calendar ->
                            val isSelected = calendar.id == selectedCalendarId
                            val containerColor =
                                if (isSelected) {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                            MorphPressSurface(
                                onClick = { onSelect(calendar.id) },
                                shape = groupedRowShape(index + 1, groupCalendars.size + 1),
                                containerColor = containerColor,
                                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 58.dp)
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    CalendarColorChip(color = calendar.color)
                                    Text(
                                        calendar.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Ink,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = Ink,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                MorphPressSurface(
                    onClick = { onOpenCalendarsSettings?.invoke() },
                    enabled = onOpenCalendarsSettings != null,
                    shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(CalendulaTokens.CalendarChipSize)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.VisibilityOff,
                                contentDescription = null,
                                tint = MutedInk,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Missing a calendar?", style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text(
                                "It may be switched off, read-only, or from another account — manage your calendars here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedInk,
                            )
                        }
                        if (onOpenCalendarsSettings != null) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MutedInk,
                            )
                        }
                    }
                }
            }
        }
        CalendulaVerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 2.dp, top = 4.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun EditorMoreFieldsMenuPane(
    draft: EventEditorDraft,
    recurrenceEditable: Boolean,
    onSelectField: (MoreFieldKind) -> Unit,
) {
    val fields = MoreFieldKind.entries
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                fields.forEachIndexed { index, field ->
                    val subtitle =
                        when (field) {
                            MoreFieldKind.TIME_ZONE ->
                                if (draft.timeKind == EventTimeKind.FLOATING) {
                                    "Floating"
                                } else {
                                    draft.timeZoneId ?: ZoneId.systemDefault().id
                                }
                            MoreFieldKind.REMINDERS ->
                                formatReminderSummary(draft.reminderMinutes).takeIf(String::isNotBlank)
                            MoreFieldKind.RECURRENCE ->
                                draft.recurrenceRule?.let(::formatRecurrenceLabel)
                                    ?: if (recurrenceEditable) null else "Editing series recurrence is unavailable"
                            MoreFieldKind.AVAILABILITY -> draft.availability?.label
                            MoreFieldKind.STATUS -> draft.status?.label
                            MoreFieldKind.VISIBILITY -> draft.visibility?.label
                            MoreFieldKind.COLOR ->
                                draft.colorArgb?.let { "#%06X".format(it and 0xFFFFFF) }
                            MoreFieldKind.GUESTS ->
                                draft.guests.takeIf { it.isNotEmpty() }?.let { "${it.size} guest(s)" }
                        }
                    MorphPressSurface(
                        onClick = { onSelectField(field) },
                        shape = groupedRowShape(index, fields.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Icon(
                                field.icon,
                                contentDescription = null,
                                tint = MutedInk,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(field.title, style = MaterialTheme.typography.titleMedium, color = Ink)
                                if (!subtitle.isNullOrBlank()) {
                                    Text(
                                        subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        CalendulaVerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(end = 2.dp, top = 4.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun EditorTimeZonePickerPane(
    timeKind: EventTimeKind,
    timeZoneId: String?,
    onSelect: (EventTimeKind, String?) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val allZones = remember { ZoneId.getAvailableZoneIds().sorted() }
    val filtered =
        remember(search, allZones) {
            val needle = search.trim()
            if (needle.isEmpty()) {
                val common =
                    listOf(
                        ZoneId.systemDefault().id,
                        "UTC",
                        "Europe/Berlin",
                        "Europe/London",
                        "America/New_York",
                        "America/Los_Angeles",
                        "Asia/Kolkata",
                        "Asia/Tokyo",
                    ).distinct()
                (common + allZones).distinct()
            } else {
                allZones.filter { it.contains(needle, ignoreCase = true) }
            }
        }
    val listState = rememberLazyListState()
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search time zones") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            MorphPressSurface(
                onClick = { onSelect(EventTimeKind.FLOATING, null) },
                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Floating (local wall time)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (timeKind == EventTimeKind.FLOATING) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(filtered, key = { _, z -> z }) { index, zone ->
                        val selected = timeKind == EventTimeKind.ZONED && zone == timeZoneId
                        MorphPressSurface(
                            onClick = { onSelect(EventTimeKind.ZONED, zone) },
                            shape = groupedRowShape(index, filtered.size),
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(zone, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                if (selected) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
                CalendulaVerticalScrollbar(
                    adapter = rememberScrollbarAdapter(listState),
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun EditorReminderPickerPane(
    selectedMinutes: List<Int>,
    onChange: (List<Int>) -> Unit,
) {
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                reminderPresetMinutes.forEachIndexed { index, minutes ->
                    val enabled = minutes in selectedMinutes
                    MorphPressSurface(
                        onClick = {
                            val next =
                                if (enabled) {
                                    selectedMinutes - minutes
                                } else {
                                    (selectedMinutes + minutes).distinct().sorted()
                                }
                            onChange(next)
                        },
                        shape = groupedRowShape(index, reminderPresetMinutes.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                formatReminderLeadTime(minutes),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (enabled) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
        CalendulaVerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp),
        )
    }
}

@Composable
private fun EditorRecurrencePickerPane(
    currentRule: String?,
    editable: Boolean,
    onSelect: (String?) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!editable) {
                Text(
                    "Recurrence rules can be set when creating a new event. Editing an existing recurring series is not supported yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                recurrenceOptions.forEachIndexed { index, option ->
                    val selected = option.rule == currentRule
                    MorphPressSurface(
                        onClick = { if (editable) onSelect(option.rule) },
                        enabled = editable,
                        shape = groupedRowShape(index, recurrenceOptions.size),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(option.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> EditorChoicePickerPane(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            options.forEachIndexed { index, (value, label) ->
                MorphPressSurface(
                    onClick = { onSelect(value) },
                    shape = groupedRowShape(index, options.size),
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (value == selected) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorColorPickerPane(
    selectedArgb: Int?,
    onSelect: (Int?) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MorphPressSurface(
                onClick = { onSelect(null) },
                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Calendar default", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (selectedArgb == null) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CalendulaCalendarPalette.all.forEach { swatch ->
                        val argb = swatch.toArgb()
                        val selected = selectedArgb != null && (selectedArgb and 0xFFFFFF) == (argb and 0xFFFFFF)
                        Box(
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else {
                                            Modifier
                                        },
                                    ).clickable { onSelect(argb) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorGuestsPane(
    guests: List<EventGuest>,
    onChange: (List<EventGuest>) -> Unit,
) {
    var emailInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GroupedCard(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("Guest email") },
                            placeholder = { Text("name@example.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Display name (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FilledTonalButton(
                            onClick = {
                                val trimmedEmail = emailInput.trim()
                                if (trimmedEmail.isNotEmpty()) {
                                    val updated =
                                        (guests + EventGuest(email = trimmedEmail, name = nameInput.trim().ifBlank { null }))
                                            .distinctBy { it.email.lowercase() }
                                    onChange(updated)
                                    emailInput = ""
                                    nameInput = ""
                                }
                            },
                            enabled = emailInput.trim().contains('@'),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add guest")
                        }
                    }
                }
                if (guests.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        guests.forEachIndexed { index, guest ->
                            Surface(
                                shape = groupedRowShape(index, guests.size),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(guest.name ?: guest.email, style = MaterialTheme.typography.titleMedium, color = Ink)
                                        if (!guest.name.isNullOrBlank()) {
                                            Text(guest.email, style = MaterialTheme.typography.bodySmall, color = MutedInk)
                                        }
                                    }
                                    IconButton(onClick = { onChange(guests.filterNot { it.email == guest.email }) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove guest", tint = MutedInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        CalendulaVerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp),
        )
    }
}

internal fun formatReminderLeadTime(minutes: Int): String =
    when {
        minutes <= 0 -> "At time of event"
        minutes < 60 -> "$minutes minutes before"
        minutes == 60 -> "1 hour before"
        minutes < 1440 && minutes % 60 == 0 -> "${minutes / 60} hours before"
        minutes == 1440 -> "1 day before"
        minutes % 1440 == 0 -> "${minutes / 1440} days before"
        else -> "$minutes minutes before"
    }

internal fun formatReminderSummary(minutesList: List<Int>): String =
    minutesList
        .filter { it >= 0 }
        .distinct()
        .sorted()
        .joinToString(", ") { formatReminderLeadTime(it) }

internal fun formatRecurrenceLabel(rule: String?): String {
    if (rule.isNullOrBlank()) return "Does not repeat"
    return when {
        rule == "FREQ=DAILY" -> "Daily"
        rule == "FREQ=WEEKLY" -> "Weekly"
        rule == "FREQ=MONTHLY" -> "Monthly"
        rule == "FREQ=YEARLY" -> "Yearly"
        else -> rule
    }
}
