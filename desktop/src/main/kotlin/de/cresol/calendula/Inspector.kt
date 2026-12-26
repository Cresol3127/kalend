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
import androidx.compose.material.icons.automirrored.filled.Reply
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventGuest
import de.cresol.calendula.core.domain.EventSchedule
import de.cresol.calendula.core.domain.EventStatus
import de.cresol.calendula.core.domain.EventVisibility
import de.cresol.calendula.core.domain.GuestResponse
import de.cresol.calendula.core.domain.RecurrenceEditScope
import de.cresol.calendula.core.domain.applyGuestResponse
import de.cresol.calendula.core.domain.guestStatusLabel
import de.cresol.calendula.core.domain.response
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

private enum class EditorSubScreen {
    Form,
    CalendarPicker,
    MoreFields,
    TimeZonePicker,
    ColorPicker,
    GuestsEditor,
    RecurrencePicker,
}

internal enum class MoreFieldKind(
    val title: String,
    val icon: ImageVector,
) {
    LOCATION("Location", Icons.Default.Place),
    DESCRIPTION("Description", Icons.AutoMirrored.Filled.Notes),
    TIME_ZONE("Time zone", Icons.Default.Public),
    REMINDERS("Reminders", Icons.Default.Notifications),
    RECURRENCE("Recurrence", Icons.Default.Repeat),
    AVAILABILITY("Availability", Icons.Default.EventAvailable),
    STATUS("Status", Icons.Default.CheckCircleOutline),
    VISIBILITY("Visibility", Icons.Default.Lock),
    COLOR("Color", Icons.Default.Palette),
    GUESTS("Guests", Icons.Default.Group),
}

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
    onSave: suspend (original: CalendarEntry, updated: CalendarEntry, scope: RecurrenceEditScope) -> Unit,
    onDelete: suspend (String, RecurrenceEditScope) -> Unit,
    modifier: Modifier = Modifier,
    startEditing: Boolean = false,
    onDuplicate: ((String) -> Unit)? = null,
    canDuplicate: Boolean = true,
    onShareIcs: ((CalendarEntry) -> Unit)? = null,
    onOpenCalendarsSettings: (() -> Unit)? = null,
    selfEmail: String? = null,
    initialTemplateId: String? = null,
    onPreferencesChange: ((CalendulaPreferences) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val preferences = LocalCalendulaPreferences.current
    val formatLocale = LocalFormatLocale.current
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
            val scheduleEditable = canEdit
            // Saved events can also be moved to another writable calendar;
            // pushEvent() re-files them on save.
            val calendarEditable = calendars.any { it.mutable }
            val recurrenceEditable = canEdit
            val recurringEvent = event.isRecurringEntry()
            var editing by remember(event.id, startEditing) {
                mutableStateOf(event.isUnsavedDraft || (startEditing && canEdit))
            }
            var editingBase by remember(event.id, startEditing) {
                mutableStateOf(if (event.isUnsavedDraft || (startEditing && canEdit)) event else null)
            }
            val isFreshNewEvent = event.isFreshNewEventDraft()
            var baselineDraft by remember(event.id, startEditing) {
                mutableStateOf(event.editorDraft().withInitialEditorReminder(event, preferences))
            }
            var baselineReminder by remember(event.id, startEditing) {
                mutableStateOf(
                    if (isFreshNewEvent) formatReminderSummary(baselineDraft.reminderMinutes) else event.reminder,
                )
            }
            var draft by remember(event.id, startEditing) { mutableStateOf(baselineDraft) }
            var draftReminder by remember(event.id, startEditing) { mutableStateOf(baselineReminder) }
            var showTemplates by remember(event.id) { mutableStateOf(false) }
            var showSaveTemplate by remember(event.id) { mutableStateOf(false) }
            var remindersTouched by remember(event.id, startEditing) { mutableStateOf(false) }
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
            var deleteScope by remember(event.id) { mutableStateOf(RecurrenceEditScope.THIS_OCCURRENCE) }
            var pendingRecurringEdit by remember(event.id) { mutableStateOf<CalendarEntry?>(null) }
            var eventActionsOpen by remember(event.id) { mutableStateOf(false) }
            var pendingInvitationReply by remember(event.id) { mutableStateOf<GuestResponse?>(null) }
            var invitationSaving by remember(event.id) { mutableStateOf(false) }
            var invitationMessage by remember(event.id) { mutableStateOf<String?>(null) }
            var invitationError by remember(event.id) { mutableStateOf<String?>(null) }
            val normalizedSelfEmail = selfEmail?.trim()?.takeIf(String::isNotEmpty)
            val selfGuest =
                normalizedSelfEmail?.let { email ->
                    event.domainEvent?.guests?.firstOrNull { it.email.equals(email, ignoreCase = true) }
                }
            LaunchedEffect(event.id, startEditing, initialTemplateId) {
                if (event.isUnsavedDraft && initialTemplateId != null) {
                    val template = preferences.eventTemplates.firstOrNull { it.id == initialTemplateId }
                    if (template != null) {
                        val applied = baselineDraft.withTemplate(template, calendars)
                        baselineDraft = applied
                        baselineReminder = formatReminderSummary(applied.reminderMinutes)
                        draft = applied
                        draftReminder = formatReminderSummary(applied.reminderMinutes)
                        remindersTouched = TemplateField.REMINDERS in template.fields
                        revealedFields = revealedFields + revealedFieldsFor(template)
                    }
                }
            }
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
                subScreen = EditorSubScreen.Form
            }

            // Closing an editor that holds edits asks first, as on the phone.
            var confirmDiscard by remember(event.id) { mutableStateOf(false) }

            fun hasUnsavedEdits(): Boolean {
                val base = editingBase ?: return false
                val baseDraft = if (isFreshNewEvent) baselineDraft else base.editorDraft()
                val baseReminder = if (isFreshNewEvent) baselineReminder else base.reminder
                return draft != baseDraft || draftReminder != baseReminder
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
                    remindersTouched = false
                    revealedFields = emptySet()
                    subScreen = EditorSubScreen.Form
                    saveError = null
                } else {
                    onClose()
                }
            }

            RegisterOverlayDismiss(visible = editing) {
                when {
                    pickStartDate -> pickStartDate = false
                    pickEndDate -> pickEndDate = false
                    pickStartTime -> pickStartTime = false
                    pickEndTime -> pickEndTime = false
                    subScreen != EditorSubScreen.Form -> stepBackSubScreen()
                    else -> cancelEditing()
                }
            }

            fun launchSave(
                original: CalendarEntry,
                updated: CalendarEntry,
                chosenScope: RecurrenceEditScope,
            ) {
                scope.launch {
                    saving = true
                    saveError = null
                    try {
                        onSave(original, updated, chosenScope)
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
                if (recurringEvent && updated.calendarId == original.calendarId) {
                    pendingRecurringEdit = updated
                    return
                }
                launchSave(original, updated, RecurrenceEditScope.ENTIRE_SERIES)
            }

            fun applyInvitationReply(
                response: GuestResponse,
                chosenScope: RecurrenceEditScope,
            ) {
                if (invitationSaving) return
                val domain = event.domainEvent ?: return
                val email = normalizedSelfEmail ?: return
                val updatedGuests = domain.guests.orEmpty().applyGuestResponse(email, response)
                if (updatedGuests == domain.guests) return
                val updatedEntry = event.copy(domainEvent = domain.copy(guests = updatedGuests))
                scope.launch {
                    invitationSaving = true
                    invitationMessage = null
                    invitationError = null
                    try {
                        onSave(event, updatedEntry, chosenScope)
                        invitationMessage = "Response saved."
                    } catch (failure: Exception) {
                        invitationError = failure.message?.take(140)?.ifBlank { null } ?: "Could not save your response."
                    } finally {
                        invitationSaving = false
                    }
                }
            }

            fun requestInvitationReply(response: GuestResponse) {
                if (invitationSaving) return
                if (recurringEvent) {
                    pendingInvitationReply = response
                } else {
                    applyInvitationReply(response, RecurrenceEditScope.ENTIRE_SERIES)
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
                        modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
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
                                        horizontalArrangement = Arrangement.spacedBy(0.dp),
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
                                        IconButton(onClick = { showTemplates = true }, enabled = !saving) {
                                            Icon(TemplateIcon, contentDescription = "Templates")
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
                                        horizontalArrangement = Arrangement.spacedBy(0.dp),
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
                                                    remindersTouched = false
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
                                        val applyDefault =
                                            shouldApplyEditorDefaultReminder(
                                                isFreshNewEvent = isFreshNewEvent,
                                                remindersTouched = remindersTouched,
                                                currentReminderMinutes = draft.reminderMinutes,
                                                previousCalendarId = draft.calendarId,
                                                previousAllDay = draft.isAllDay,
                                                preferences = preferences,
                                            )
                                        val selected =
                                            draft.selectCalendar(chosenId, preferences, event.isUnsavedDraft).let { updated ->
                                                if (applyDefault) {
                                                    updated.withEditorDefaultReminder(
                                                        preferences = preferences,
                                                        calendarId = chosenId,
                                                        allDay = updated.isAllDay,
                                                    )
                                                } else {
                                                    updated
                                                }
                                            }
                                        draft = selected
                                        if (applyDefault) {
                                            draftReminder = formatReminderSummary(selected.reminderMinutes)
                                        }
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
                                        subScreen = EditorSubScreen.Form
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

                            EditorSubScreen.RecurrencePicker ->
                                RecurrencePickerPane(
                                    currentRule = draft.recurrenceRule,
                                    startDate =
                                        runCatching { LocalDate.parse(draft.startDate.trim()) }
                                            .getOrDefault(LocalDate.now()),
                                    onSelect = { rule ->
                                        draft = draft.applyRecurrenceRule(rule)
                                        subScreen = EditorSubScreen.Form
                                    },
                                    onDismiss = { subScreen = EditorSubScreen.Form },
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
                                    modifier = Modifier.fillMaxWidth(),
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
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(18.dp),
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
                                            // 1. Time / Schedule Card
                                            GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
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
                                                    )
                                                    Switch(
                                                        checked = draft.isAllDay,
                                                        onCheckedChange = { allDay ->
                                                            val applyDefault =
                                                                shouldApplyEditorDefaultReminder(
                                                                    isFreshNewEvent = isFreshNewEvent,
                                                                    remindersTouched = remindersTouched,
                                                                    currentReminderMinutes = draft.reminderMinutes,
                                                                    previousCalendarId = draft.calendarId,
                                                                    previousAllDay = draft.isAllDay,
                                                                    preferences = preferences,
                                                                )
                                                            val updated =
                                                                draft.copy(
                                                                    isAllDay = allDay,
                                                                    reminderMinutes =
                                                                        if (applyDefault) {
                                                                            preferences
                                                                                .editorDefaultReminderMinutes(
                                                                                    calendarId = draft.calendarId,
                                                                                    allDay = allDay,
                                                                                )
                                                                        } else {
                                                                            draft.reminderMinutes
                                                                        },
                                                                )
                                                            draft = updated
                                                            if (applyDefault) {
                                                                draftReminder =
                                                                    formatReminderSummary(updated.reminderMinutes)
                                                            }
                                                        },
                                                        modifier = Modifier.semantics { contentDescription = "All-day event" },
                                                        enabled = !saving && scheduleEditable,
                                                    )
                                                }

                                                ScheduleRow(
                                                    label = "Starts",
                                                    date = draft.startDate,
                                                    time = draft.startTime.takeUnless { draft.isAllDay },
                                                    enabled = !saving && scheduleEditable,
                                                    onDate = { pickStartDate = true },
                                                    onTime = { pickStartTime = true },
                                                )
                                                ScheduleRow(
                                                    label = "Ends",
                                                    date = draft.endDate,
                                                    time = draft.endTime.takeUnless { draft.isAllDay },
                                                    enabled = !saving && scheduleEditable,
                                                    onDate = { pickEndDate = true },
                                                    onTime = { pickEndTime = true },
                                                )
                                                if (!draft.isAllDay &&
                                                    draft.timeZoneId != null &&
                                                    draft.timeZoneId != ZoneId.systemDefault().id
                                                ) {
                                                    val zone = ZoneId.of(draft.timeZoneId!!)
                                                    val use24 = LocalUse24HourFormat.current
                                                    val locale = LocalFormatLocale.current

                                                    fun localClock(
                                                        date: String,
                                                        time: String,
                                                    ) = runCatching {
                                                        LocalDateTime
                                                            .parse("${date}T$time")
                                                            .atZone(zone)
                                                            .withZoneSameInstant(ZoneId.systemDefault())
                                                            .toLocalTime()
                                                    }.getOrNull()?.let { formatClockTime(it, use24, locale) }
                                                    val from = localClock(draft.startDate, draft.startTime)
                                                    val until = localClock(draft.endDate, draft.endTime)
                                                    if (from != null && until != null) {
                                                        Text(
                                                            "$from – $until your time",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MutedInk,
                                                            modifier = Modifier.padding(start = 40.dp, top = 2.dp),
                                                        )
                                                    }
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
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(CalendulaTokens.GroupedInset),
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
                                                        )
                                                        Text(
                                                            displayedCalendar?.owner ?: "Calendula Desktop",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MutedInk,
                                                        )
                                                    }
                                                }
                                            }

                                            val zoneName = draft.timeZoneId
                                            val showZone =
                                                MoreFieldKind.TIME_ZONE in revealedFields ||
                                                    draft.timeKind == EventTimeKind.FLOATING ||
                                                    (zoneName != null && zoneName != ZoneId.systemDefault().id)
                                            if (showZone && !draft.isAllDay) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.Public,
                                                    title = "Time zone",
                                                    value =
                                                        when {
                                                            draft.timeKind == EventTimeKind.FLOATING -> "Floating (no time zone)"
                                                            zoneName == "Z" -> "UTC"
                                                            else -> zoneName ?: ZoneId.systemDefault().id
                                                        },
                                                    enabled = !saving && scheduleEditable,
                                                    onClick = { subScreen = EditorSubScreen.TimeZonePicker },
                                                )
                                            }
                                            if (preferences.showLocation ||
                                                !event.isUnsavedDraft ||
                                                draft.location.isNotBlank() ||
                                                MoreFieldKind.LOCATION in revealedFields
                                            ) {
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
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
                                                            modifier = Modifier.weight(1f).heightIn(min = 32.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            if (preferences.showDescription ||
                                                !event.isUnsavedDraft ||
                                                draft.description.isNotBlank() ||
                                                MoreFieldKind.DESCRIPTION in revealedFields
                                            ) {
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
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
                                                            modifier = Modifier.weight(1f).heightIn(min = 80.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            if (MoreFieldKind.REMINDERS in revealedFields || draft.reminderMinutes.isNotEmpty()) {
                                                EditorChoice(
                                                    icon = Icons.Default.Notifications,
                                                    title = "Reminders",
                                                    value =
                                                        formatReminderSummary(draft.reminderMinutes)
                                                            .ifBlank { "No reminders" },
                                                    enabled = !saving,
                                                    options =
                                                        (reminderPresetMinutes + draft.reminderMinutes).distinct().sorted().map {
                                                            it to
                                                                formatReminderLeadTime(it)
                                                        },
                                                    selected = { it in draft.reminderMinutes },
                                                    onSelect = {
                                                        remindersTouched = true
                                                        val updatedReminders =
                                                            if (it in draft.reminderMinutes) {
                                                                draft.reminderMinutes - it
                                                            } else {
                                                                (draft.reminderMinutes + it).sorted()
                                                            }
                                                        draft = draft.copy(reminderMinutes = updatedReminders)
                                                        draftReminder = formatReminderSummary(updatedReminders)
                                                    },
                                                )
                                            }
                                            if (MoreFieldKind.RECURRENCE in revealedFields || !draft.recurrenceRule.isNullOrBlank()) {
                                                EditorFieldSummaryCard(
                                                    icon = Icons.Default.Repeat,
                                                    title = "Recurrence",
                                                    value =
                                                        describeRecurrence(
                                                            draft.recurrenceRule,
                                                            formatLocale,
                                                            ZoneId.systemDefault(),
                                                        ),
                                                    enabled = !saving && recurrenceEditable && scheduleEditable,
                                                    onClick = { subScreen = EditorSubScreen.RecurrencePicker },
                                                )
                                            }
                                            if (MoreFieldKind.AVAILABILITY in revealedFields || draft.availability != null) {
                                                EditorChoice(
                                                    icon = Icons.Default.EventAvailable,
                                                    title = "Availability",
                                                    optionStyle = MaterialTheme.typography.labelLarge,
                                                    value = draft.availability?.label ?: "Calendar default",
                                                    enabled = !saving,
                                                    options =
                                                        listOf(null to "Calendar default") +
                                                            EventAvailability.entries.map { it to it.label },
                                                    selected = { it == draft.availability },
                                                    onSelect = { draft = draft.copy(availability = it) },
                                                )
                                            }
                                            if (MoreFieldKind.STATUS in revealedFields || draft.status != null) {
                                                EditorChoice(
                                                    icon = Icons.Default.CheckCircleOutline,
                                                    title = "Status",
                                                    value = draft.status?.label ?: "None",
                                                    enabled = !saving,
                                                    options = listOf(null to "None") + EventStatus.entries.map { it to it.label },
                                                    selected = { it == draft.status },
                                                    onSelect = { draft = draft.copy(status = it) },
                                                )
                                            }
                                            if (MoreFieldKind.VISIBILITY in revealedFields || draft.visibility != null) {
                                                EditorChoice(
                                                    icon = Icons.Default.Lock,
                                                    title = "Visibility",
                                                    value = draft.visibility?.label ?: "Default",
                                                    enabled = !saving,
                                                    options = listOf(null to "Default") + EventVisibility.entries.map { it to it.label },
                                                    selected = { it == draft.visibility },
                                                    onSelect = { draft = draft.copy(visibility = it) },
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
                                                modifier = Modifier.fillMaxWidth(),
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
                                                        .padding(bottom = 2.dp)
                                                        .width(48.dp)
                                                        .height(3.dp)
                                                        .clip(RoundedCornerShape(2.dp))
                                                        .background(accent),
                                                )
                                            }
                                            val use24Hour = LocalUse24HourFormat.current
                                            val locale = LocalFormatLocale.current
                                            val dateLabel =
                                                formatLongDate(event.date, locale) +
                                                    if (event.endDate != event.date) {
                                                        " – " + formatLongDate(event.endDate, locale)
                                                    } else {
                                                        ""
                                                    }
                                            val timeLabel = "${formatClockTime(
                                                event.start,
                                                use24Hour,
                                                locale,
                                            )} – ${formatClockTime(event.end, use24Hour, locale)}"
                                            GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
                                                DetailInfoRow(
                                                    Icons.Default.Schedule,
                                                    if (event.isAllDay) "All day" else dateLabel,
                                                    if (event.isAllDay) dateLabel else timeLabel,
                                                )
                                            }
                                            val timed = event.domainEvent?.schedule as? EventSchedule.Timed
                                            if (timed != null) {
                                                val zone = timed.start.zone
                                                val zoneLabel =
                                                    if (zone.normalized() == java.time.ZoneOffset.UTC &&
                                                        zone.rules.isFixedOffset
                                                    ) {
                                                        "UTC"
                                                    } else {
                                                        zone.id
                                                    }
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
                                                    DetailInfoRow(Icons.Default.Public, zoneLabel, "$zoneLabel · $timeLabel")
                                                }
                                            }
                                            GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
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
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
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
                                                            modifier = Modifier.weight(1f).padding(vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                            }
                                            if (event.description.isNotBlank()) {
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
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
                                            if (selfGuest != null && !event.isUnsavedDraft) {
                                                InvitationResponseCard(
                                                    current = selfGuest.response(),
                                                    saving = invitationSaving,
                                                    enabled = canEdit && !saving,
                                                    onReply = { response ->
                                                        if (!invitationSaving &&
                                                            (recurringEvent || selfGuest.response() != response)
                                                        ) {
                                                            requestInvitationReply(response)
                                                        }
                                                    },
                                                )
                                                invitationMessage?.let { message ->
                                                    Text(
                                                        message,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        style = MaterialTheme.typography.bodySmall,
                                                    )
                                                }
                                                invitationError?.let { message ->
                                                    Text(
                                                        message,
                                                        color = MaterialTheme.colorScheme.error,
                                                        style = MaterialTheme.typography.bodySmall,
                                                    )
                                                }
                                            }
                                            val guests = event.domainEvent?.guests.orEmpty()
                                            if (guests.isNotEmpty()) {
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
                                                    guests.forEach { guest ->
                                                        val roleLabel = guestRoleLabel(guest.role)
                                                        val subtitle =
                                                            listOfNotNull(
                                                                guest.email.takeIf { guest.name != null },
                                                                roleLabel,
                                                            ).joinToString(" · ").takeIf { it.isNotBlank() }
                                                        DetailInfoRow(
                                                            icon = Icons.Default.Group,
                                                            title = guest.name ?: guest.email,
                                                            titleStyle = MaterialTheme.typography.bodyMedium,
                                                            subtitle = subtitle,
                                                            trailing = {
                                                                Text(
                                                                    guestStatusLabel(guest.status) ?: "—",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = MutedInk,
                                                                )
                                                            },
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
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
                                                    DetailInfoRow(
                                                        icon = Icons.Default.Notifications,
                                                        title = detailReminders,
                                                    )
                                                }
                                            }
                                            val domain = event.domainEvent
                                            if (domain?.recurrenceRule != null) {
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
                                                    DetailInfoRow(
                                                        icon = Icons.Default.Repeat,
                                                        title =
                                                            describeRecurrence(
                                                                domain.recurrenceRule,
                                                                formatLocale,
                                                                ZoneId.systemDefault(),
                                                            ),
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
                                                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
                                                    DetailInfoRow(
                                                        icon = Icons.Default.EventAvailable,
                                                        title = parts.joinToString(" · "),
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

            pendingRecurringEdit?.let { updated ->
                RegisterOverlayDismiss(true) { if (!saving) pendingRecurringEdit = null }
                RecurringScopeDialog(
                    title = "Edit recurring event",
                    onSelect = { chosen ->
                        pendingRecurringEdit = null
                        launchSave(editingBase ?: event, updated, chosen)
                    },
                    onDismiss = { if (!saving) pendingRecurringEdit = null },
                )
            }

            pendingInvitationReply?.let { reply ->
                RegisterOverlayDismiss(true) { if (!invitationSaving) pendingInvitationReply = null }
                RecurringScopeDialog(
                    title = "Apply your response to",
                    allowFollowing = false,
                    onSelect = { chosen ->
                        pendingInvitationReply = null
                        applyInvitationReply(reply, chosen)
                    },
                    onDismiss = { if (!invitationSaving) pendingInvitationReply = null },
                )
            }

            if (confirmDeleteEvent) {
                RegisterOverlayDismiss(true) { if (!saving) confirmDeleteEvent = false }
                AlertDialog(
                    onDismissRequest = { if (!saving) confirmDeleteEvent = false },
                    title = {
                        Text(
                            when {
                                event.isUnsavedDraft -> "Delete this draft?"
                                recurringEvent -> "Delete recurring event"
                                else -> "Delete event?"
                            },
                        )
                    },
                    text = {
                        if (recurringEvent) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Choose which events to delete.")
                                DeleteScopeRow(
                                    label = "Only this event",
                                    selected = deleteScope == RecurrenceEditScope.THIS_OCCURRENCE,
                                    onClick = { deleteScope = RecurrenceEditScope.THIS_OCCURRENCE },
                                )
                                DeleteScopeRow(
                                    label = "This and all following events",
                                    selected = deleteScope == RecurrenceEditScope.THIS_AND_FOLLOWING,
                                    onClick = { deleteScope = RecurrenceEditScope.THIS_AND_FOLLOWING },
                                )
                                DeleteScopeRow(
                                    label = "All events in the series",
                                    selected = deleteScope == RecurrenceEditScope.ENTIRE_SERIES,
                                    onClick = { deleteScope = RecurrenceEditScope.ENTIRE_SERIES },
                                )
                            }
                        } else {
                            Text(
                                if (event.isUnsavedDraft) {
                                    "This new event has not been saved."
                                } else {
                                    "The event is removed from your calendar and from every device it syncs to."
                                },
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !saving,
                            onClick = {
                                scope.launch {
                                    saving = true
                                    saveError = null
                                    try {
                                        onDelete(
                                            event.id,
                                            if (recurringEvent) deleteScope else RecurrenceEditScope.ENTIRE_SERIES,
                                        )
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
                        ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { confirmDeleteEvent = false },
                            enabled = !saving,
                        ) {
                            Text("Cancel")
                        }
                    },
                )
            }
            if (showTemplates) {
                TemplatePickerDialog(
                    templates = preferences.eventTemplates,
                    calendars = calendars,
                    onApply = { template ->
                        val applied = draft.withTemplate(template, calendars)
                        draft = applied
                        draftReminder = formatReminderSummary(applied.reminderMinutes)
                        if (TemplateField.REMINDERS in template.fields) remindersTouched = true
                        revealedFields = revealedFields + revealedFieldsFor(template)
                        onPreferencesChange?.invoke(
                            preferences.copy(
                                recentTemplateIds =
                                    preferences.recentTemplateIds.withRecentTemplate(template.id),
                            ),
                        )
                    },
                    onSaveThis =
                        {
                            showTemplates = false
                            showSaveTemplate = true
                        }.takeIf { !event.isUnsavedDraft || draft != baselineDraft },
                    onDismiss = { showTemplates = false },
                )
            }
            if (showSaveTemplate) {
                val values = draft.toTemplate("", "", TemplateField.entries.toSet(), calendars)
                TemplateEditorDialog(
                    values = values,
                    offered = TemplateField.entries.filter { it in values.fields },
                    initialName = "",
                    initialFields = draft.suggestedTemplateFields() intersect values.fields,
                    calendars = calendars,
                    existing = preferences.eventTemplates,
                    onSave = { name, fields ->
                        val existing = preferences.eventTemplates.named(name)
                        val id = existing?.id ?: UUID.randomUUID().toString()
                        val template =
                            draft
                                .toTemplate(id, name, fields, calendars)
                                .copy(pinned = existing?.pinned == true)
                        onPreferencesChange?.invoke(
                            preferences.copy(
                                eventTemplates = preferences.eventTemplates.withTemplate(template),
                            ),
                        )
                        showSaveTemplate = false
                    },
                    onClose = { showSaveTemplate = false },
                )
            }
        }
    }
}

private fun revealedFieldsFor(template: EventTemplate): Set<MoreFieldKind> =
    buildSet {
        if (TemplateField.LOCATION in template.fields) add(MoreFieldKind.LOCATION)
        if (TemplateField.DESCRIPTION in template.fields) add(MoreFieldKind.DESCRIPTION)
        if (TemplateField.REMINDERS in template.fields) add(MoreFieldKind.REMINDERS)
        if (TemplateField.RECURRENCE in template.fields) add(MoreFieldKind.RECURRENCE)
        if (TemplateField.AVAILABILITY in template.fields) add(MoreFieldKind.AVAILABILITY)
        if (TemplateField.VISIBILITY in template.fields) add(MoreFieldKind.VISIBILITY)
        if (TemplateField.COLOR in template.fields) add(MoreFieldKind.COLOR)
        if (TemplateField.GUESTS in template.fields) add(MoreFieldKind.GUESTS)
    }

private fun CalendarEntry.isRecurringEntry(): Boolean {
    val domain = domainEvent ?: return false
    return domain.recurrenceRule != null ||
        domain.recurrenceId != null ||
        domain.exceptionDates.isNotEmpty()
}

@Composable
internal fun RecurringScopeDialog(
    title: String,
    onSelect: (RecurrenceEditScope) -> Unit,
    onDismiss: () -> Unit,
    reason: String? = null,
    allowOccurrence: Boolean = true,
    allowFollowing: Boolean = true,
    allowSeries: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reason?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (allowOccurrence) {
                    ScopeChoiceRow("Only this event") { onSelect(RecurrenceEditScope.THIS_OCCURRENCE) }
                }
                if (allowFollowing) {
                    ScopeChoiceRow("This and all following events") {
                        onSelect(RecurrenceEditScope.THIS_AND_FOLLOWING)
                    }
                }
                if (allowSeries) {
                    ScopeChoiceRow("All events in the series") { onSelect(RecurrenceEditScope.ENTIRE_SERIES) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ScopeChoiceRow(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun DeleteScopeRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun subScreenTitle(subScreen: EditorSubScreen): String =
    when (subScreen) {
        EditorSubScreen.Form -> ""
        EditorSubScreen.CalendarPicker -> "Calendar"
        EditorSubScreen.MoreFields -> "More fields"
        EditorSubScreen.TimeZonePicker -> "Time zone"
        EditorSubScreen.ColorPicker -> "Color"
        EditorSubScreen.GuestsEditor -> "Guests"
        EditorSubScreen.RecurrencePicker -> "Recurrence"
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
        modifier = Modifier.hoverable(interactionSource).height(40.dp),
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
                style = MaterialTheme.typography.bodyLarge,
                color = tint,
            )
        }
    }
}

/** Wrap the pair of pickers as a unit when a wide font leaves too little space for the label. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleRow(
    label: String,
    date: String,
    time: String?,
    enabled: Boolean,
    onDate: () -> Unit,
    onTime: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MutedInk)
        Row {
            DatePickerFieldButton(date, enabled, onDate)
            if (time != null) TimePickerFieldButton(time, enabled, onTime)
        }
    }
}

@Composable
private fun DatePickerFieldButton(
    isoDate: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val locale = LocalFormatLocale.current
    val label =
        remember(isoDate, locale) {
            runCatching { LocalDate.parse(isoDate.trim()) }
                .getOrNull()
                ?.let { formatMonthDayYear(it, locale) }
                ?: isoDate
        }
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.hoverable(interactionSource).height(40.dp),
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
            color = if (enabled) MaterialTheme.colorScheme.primary else MutedInk,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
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
    val locale = LocalFormatLocale.current
    val label =
        remember(hhMmTime, use24Hour, locale) {
            runCatching { LocalTime.parse(hhMmTime.trim()) }
                .getOrNull()
                ?.let { formatClockTime(it, use24Hour, locale) }
                ?: hhMmTime
        }
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.hoverable(interactionSource).height(40.dp),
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
            color = if (enabled) MaterialTheme.colorScheme.primary else MutedInk,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                editable.groupBy(CalendarItem::owner).forEach { (owner, groupCalendars) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Surface(
                            shape = groupedRowShape(0, groupCalendars.size + 1),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Ink,
                                )
                            }
                        }
                        groupCalendars.forEachIndexed { index, calendar ->
                            val isSelected = calendar.id == selectedCalendarId
                            val containerColor =
                                if (isSelected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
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
                                            .heightIn(min = CalendulaTokens.AgendaRowMinHeight)
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    CalendarColorChip(color = calendar.color)
                                    Text(
                                        calendar.name,
                                        style = MaterialTheme.typography.bodyLarge,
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
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                            Text("Missing a calendar?", style = MaterialTheme.typography.bodyLarge, color = Ink)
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
    val preferences = LocalCalendulaPreferences.current
    val formatLocale = LocalFormatLocale.current
    val fields =
        MoreFieldKind.entries
            .filterNot {
                (it == MoreFieldKind.LOCATION && preferences.showLocation) ||
                    (it == MoreFieldKind.DESCRIPTION && preferences.showDescription)
            }.sortedBy { it == MoreFieldKind.STATUS }
    val scrollState = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                fields.forEachIndexed { index, field ->
                    val subtitle =
                        when (field) {
                            MoreFieldKind.LOCATION, MoreFieldKind.DESCRIPTION -> null
                            MoreFieldKind.TIME_ZONE ->
                                if (draft.timeKind == EventTimeKind.FLOATING) {
                                    "Floating"
                                } else {
                                    draft.timeZoneId?.takeUnless { it == ZoneId.systemDefault().id }
                                }
                            MoreFieldKind.REMINDERS ->
                                formatReminderSummary(draft.reminderMinutes).takeIf(String::isNotBlank)
                            MoreFieldKind.RECURRENCE ->
                                draft.recurrenceRule?.let {
                                    describeRecurrence(it, formatLocale, ZoneId.systemDefault())
                                }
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
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = CalendulaTokens.AgendaRowMinHeight)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                Text(field.title, style = MaterialTheme.typography.bodyLarge, color = Ink)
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
    val deviceZone = ZoneId.systemDefault()
    val allZones = remember { ZoneId.getAvailableZoneIds().sorted() }
    val now = remember { java.time.Instant.now() }
    val filtered =
        remember(search, allZones) {
            val needle = search.trim()
            allZones.filter { it.replace('_', ' ').contains(needle.replace('_', ' '), ignoreCase = true) }
        }
    val listState = rememberLazyListState()
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = CalendulaTokens.GroupedInset, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                        .padding(horizontal = CalendulaTokens.GroupedInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Default.Search, null, tint = MutedInk)
                InlineTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = "Search time zones",
                    modifier = Modifier.weight(1f).padding(vertical = 14.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item {
                        val selected = timeKind == EventTimeKind.ZONED && timeZoneId == deviceZone.id
                        MorphPressSurface(
                            onClick = { onSelect(EventTimeKind.ZONED, deviceZone.id) },
                            shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                            containerColor =
                                if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.heightIn(min = CalendulaTokens.ListRowMinHeight).padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Public, null)
                                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                                    Text("Device time zone", style = MaterialTheme.typography.bodyLarge)
                                    Text(deviceZone.id, style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                                }
                                if (selected) Icon(Icons.Default.Check, null)
                            }
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("All time zones", style = MaterialTheme.typography.titleSmall, color = MutedInk)
                            if (search.isBlank() || "floating".contains(search, ignoreCase = true)) {
                                TextButton(
                                    modifier = Modifier.height(36.dp),
                                    onClick = { onSelect(EventTimeKind.FLOATING, null) },
                                ) {
                                    if (timeKind == EventTimeKind.FLOATING) Icon(Icons.Default.Check, null)
                                    Text("Floating (local wall time)")
                                }
                            }
                        }
                    }
                    itemsIndexed(filtered, key = { _, z -> z }) { index, zone ->
                        val selected = timeKind == EventTimeKind.ZONED && zone == timeZoneId
                        MorphPressSurface(
                            onClick = { onSelect(EventTimeKind.ZONED, zone) },
                            shape = groupedRowShape(index, filtered.size),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.heightIn(min = CalendulaTokens.ListRowMinHeight).padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(zone.replace('_', ' '), style = MaterialTheme.typography.bodyLarge)
                                    val offset =
                                        ZoneId
                                            .of(zone)
                                            .rules
                                            .getOffset(now)
                                            .id
                                    Text("GMT" + offset.removeSuffix("Z"), style = MaterialTheme.typography.bodyMedium, color = MutedInk)
                                }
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
private fun <T> EditorChoice(
    icon: ImageVector,
    title: String,
    value: String,
    options: List<Pair<T, String>>,
    enabled: Boolean,
    selected: (T) -> Boolean,
    onSelect: (T) -> Unit,
    optionStyle: TextStyle = MaterialTheme.typography.pickerOption,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        EditorFieldSummaryCard(icon, title, value, enabled, onClick = { expanded = true })
        CalendulaDropdownMenu(expanded, { expanded = false }) {
            options.forEach { (option, label) ->
                DropdownMenuItem(
                    text = { Text(label, style = optionStyle) },
                    trailingIcon =
                        if (selected(option)) {
                            { Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary) }
                        } else {
                            null
                        },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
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
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (selectedArgb != null) {
                TextButton(onClick = { onSelect(null) }) { Text("Calendar default") }
            }
            Box(Modifier.fillMaxWidth()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun InvitationResponseCard(
    current: GuestResponse?,
    saving: Boolean,
    enabled: Boolean,
    onReply: (GuestResponse) -> Unit,
) {
    GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Reply,
                    contentDescription = null,
                    tint = MutedInk,
                    modifier = Modifier.size(24.dp),
                )
                Text("Your response", style = MaterialTheme.typography.titleMedium)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                GuestResponse.entries.forEachIndexed { index, response ->
                    val label =
                        when (response) {
                            GuestResponse.ACCEPTED -> "Accept"
                            GuestResponse.TENTATIVE -> "Maybe"
                            GuestResponse.DECLINED -> "Decline"
                        }
                    ToggleButton(
                        checked = current == response,
                        onCheckedChange = { onReply(response) },
                        enabled = enabled && !saving,
                        shapes =
                            when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                GuestResponse.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(label)
                    }
                }
            }
        }
    }
}

internal fun guestRoleLabel(role: String?): String? =
    when (role?.trim()?.uppercase()) {
        "OPT-PARTICIPANT" -> "Optional"
        "NON-PARTICIPANT" -> "Resource"
        "CHAIR" -> "Organizer"
        else -> null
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
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GroupedCard(contentPadding = CalendulaTokens.GroupedInset) {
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
                                        (
                                            guests +
                                                EventGuest(
                                                    email = trimmedEmail,
                                                    name = nameInput.trim().ifBlank { null },
                                                    role = "REQ-PARTICIPANT",
                                                )
                                        ).distinctBy { it.email.lowercase() }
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
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                                        val details =
                                            listOfNotNull(
                                                guestStatusLabel(guest.status),
                                                guestRoleLabel(guest.role),
                                            ).joinToString(" · ")
                                        if (details.isNotBlank()) {
                                            Text(details, style = MaterialTheme.typography.labelSmall, color = MutedInk)
                                        }
                                    }
                                    val optional =
                                        guest.role?.trim()?.equals("OPT-PARTICIPANT", ignoreCase = true) == true
                                    TextButton(
                                        onClick = {
                                            val updatedRole = if (optional) "REQ-PARTICIPANT" else "OPT-PARTICIPANT"
                                            onChange(
                                                guests.map { item ->
                                                    if (item.email.equals(guest.email, ignoreCase = true)) {
                                                        item.copy(role = updatedRole)
                                                    } else {
                                                        item
                                                    }
                                                },
                                            )
                                        },
                                    ) {
                                        Text(if (optional) "Optional" else "Required")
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

internal fun formatRecurrenceLabel(rule: String?): String = describeRecurrence(rule, java.util.Locale.getDefault())
