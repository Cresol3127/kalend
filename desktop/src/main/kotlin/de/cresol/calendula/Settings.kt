package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.contacts.SpecialDateType
import de.cresol.calendula.core.domain.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path
import javax.imageio.ImageIO

internal enum class ChipAccent {
    Neutral,
    Primary,
    Secondary,
    Tertiary,
}

internal enum class SettingsSection(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: ChipAccent,
) {
    APPEARANCE(
        title = "Appearance",
        subtitle = "Theme, colours, fonts",
        icon = Icons.Default.Palette,
        accent = ChipAccent.Secondary,
    ),
    VIEWS(
        title = "Views",
        subtitle = "Default view, layout, order",
        icon = Icons.Default.SwapVert,
        accent = ChipAccent.Tertiary,
    ),
    EVENT_FORM(
        title = "New event form",
        subtitle = "Default fields and behaviour",
        icon = Icons.Default.Tune,
        accent = ChipAccent.Neutral,
    ),
    SYNC_AND_NOTIFICATIONS(
        title = "Notifications",
        subtitle = "Reminders and delivery",
        icon = Icons.Default.Notifications,
        accent = ChipAccent.Primary,
    ),
    ACCOUNTS(
        title = "Accounts",
        subtitle = "CalDAV sync and background interval",
        icon = Icons.Default.CloudSync,
        accent = ChipAccent.Primary,
    ),
    CALENDARS(
        title = "Calendars",
        subtitle = "Manage synced calendars and visibility",
        icon = Icons.Default.CalendarMonth,
        accent = ChipAccent.Tertiary,
    ),
    SPECIAL_DATES(
        title = "Contact special dates",
        subtitle = "Contact birthdays & anniversaries",
        icon = Icons.Default.Celebration,
        accent = ChipAccent.Secondary,
    ),
    BACKUP(
        title = "Backup & restore",
        subtitle = "Export, import, automatic backup",
        icon = Icons.Outlined.CloudUpload,
        accent = ChipAccent.Secondary,
    ),
    OPEN_SOURCE_LICENSES(
        title = "Open source licenses",
        subtitle = "The projects Kalend is built on",
        icon = Icons.Default.Code,
        accent = ChipAccent.Tertiary,
    ),
}

private val eventDurationOptions = listOf(15, 30, 45, 60, 90, 120, 240, 480)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SettingsScreen(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    calendars: List<CalendarItem>,
    connectionStatus: String,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onCheckSyncConfig: () -> Unit,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onCalendarCreate: (String, Color, String) -> Unit,
    onCalendarUpdate: (String, String, Color, String) -> Unit,
    onCalendarDelete: (String) -> Unit,
    onServerCalendarCreate: (suspend (String, Color, String) -> Unit)? = null,
    onServerCalendarUpdate: (suspend (String, String, Color, String) -> Unit)? = null,
    onServerCalendarDelete: (suspend (String) -> Unit)? = null,
    writableCalendarId: String?,
    onExportBackup: suspend () -> String?,
    onImportBackup: suspend (List<CalendarEvent>, String) -> BackupRestoreResult,
    onCopyEvents: suspend (String, String, (Int, Int) -> Unit) -> CalendarCopyResult,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialSection: SettingsSection? = null,
    detectedUiScale: Float? = null,
    onOpenShortcuts: () -> Unit = {},
    onSyncSpecialDates: (CalendulaPreferences) -> Unit = {},
    onSpecialDateRemindersChange: (SpecialDateType, List<Int>) -> Unit = { _, _ -> },
    accountConfiguration: CalDavAccountConfiguration = CalDavAccountConfiguration("", "", false),
    lastSyncMillis: Long = 0L,
) {
    var selectedSection by remember(initialSection) { mutableStateOf<SettingsSection?>(initialSection) }
    var showAgendaRangePicker by remember { mutableStateOf(false) }
    var showMonthStylePicker by remember { mutableStateOf(false) }
    var showCalDavSettings by remember { mutableStateOf(false) }
    var notificationPicker by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val showNotificationPicker: ((@Composable () -> Unit)?) -> Unit = { content ->
        notificationPicker = content
    }
    val slideSpec = rememberCalendarSlideSpec()
    val fadeSpec = rememberCalendarFadeSpec()
    val formatLocale = LocalFormatLocale.current

    val activePicker = notificationPicker
    if (activePicker != null) {
        activePicker()
        return
    }

    if (showMonthStylePicker) {
        MonthStylePickerScreen(
            selected = preferences.monthViewStyle,
            weekStart = preferences.weekStartDay(formatLocale),
            showStartTimes = preferences.showMonthStartTimes,
            onSelect = { style -> onPreferencesChange(preferences.copy(monthViewStyle = style)) },
            onDismiss = { showMonthStylePicker = false },
            modifier = modifier,
        )
        return
    }

    if (showCalDavSettings) {
        CalDavSettingsPage(
            preferences = preferences,
            onPreferencesChange = onPreferencesChange,
            connectionStatus = connectionStatus,
            syncing = syncing,
            onSync = onSync,
            onOpenAccountSettings = onOpenAccountSettings,
            onCheckSyncConfig = onCheckSyncConfig,
            onBack = { showCalDavSettings = false },
            modifier = modifier,
        )
        return
    }

    AnimatedContent(
        targetState = showAgendaRangePicker,
        transitionSpec = {
            directionalSlideTransition(
                forward = targetState,
                slideSpec = slideSpec,
                fadeSpec = fadeSpec,
                travelFraction = 5,
            )
        },
        label = "settings-agenda-range",
    ) { showingRangePicker ->
        if (showingRangePicker) {
            AgendaRangePickerScreen(
                title = "Agenda range",
                description = "How far ahead the Agenda screen lists events.",
                selected = preferences.agendaRange,
                weekStart = preferences.weekStartDay(formatLocale),
                onSelect = { chosen ->
                    onPreferencesChange(preferences.copy(agendaRange = chosen))
                },
                onDismiss = { showAgendaRangePicker = false },
                modifier = modifier,
            )
        } else {
            Surface(
                modifier = modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val narrow = maxWidth < 840.dp
                    RegisterOverlayDismiss(visible = true) {
                        if (narrow && selectedSection != null) {
                            selectedSection = null
                        } else {
                            onClose()
                        }
                    }
                    if (narrow) {
                        NarrowSettingsLayout(
                            selectedSection = selectedSection,
                            onSelectSection = { selectedSection = it },
                            onBackToHub = { selectedSection = null },
                            onClose = onClose,
                            preferences = preferences,
                            onPreferencesChange = onPreferencesChange,
                            calendars = calendars,
                            connectionStatus = connectionStatus,
                            syncing = syncing,
                            onSync = onSync,
                            onOpenAccountSettings = onOpenAccountSettings,
                            onCheckSyncConfig = onCheckSyncConfig,
                            onToggleCalendar = onToggleCalendar,
                            onSetCalendarsVisible = onSetCalendarsVisible,
                            onCalendarCreate = onCalendarCreate,
                            onCalendarUpdate = onCalendarUpdate,
                            onCalendarDelete = onCalendarDelete,
                            onServerCalendarCreate = onServerCalendarCreate,
                            onServerCalendarUpdate = onServerCalendarUpdate,
                            onServerCalendarDelete = onServerCalendarDelete,
                            writableCalendarId = writableCalendarId,
                            onExportBackup = onExportBackup,
                            onImportBackup = onImportBackup,
                            onCopyEvents = onCopyEvents,
                            onOpenBackup = { selectedSection = SettingsSection.BACKUP },
                            onOpenAgendaRangePicker = { showAgendaRangePicker = true },
                            onOpenMonthStylePicker = { showMonthStylePicker = true },
                            onOpenCalDavSettings = { selectedSection = SettingsSection.ACCOUNTS },
                            onShowPicker = showNotificationPicker,
                            detectedUiScale = detectedUiScale,
                            onOpenShortcuts = onOpenShortcuts,
                            onSyncSpecialDates = onSyncSpecialDates,
                            onSpecialDateRemindersChange = onSpecialDateRemindersChange,
                            accountConfiguration = accountConfiguration,
                            lastSyncMillis = lastSyncMillis,
                        )
                    } else {
                        val activeSection = selectedSection ?: SettingsSection.APPEARANCE
                        val detailScrollState = rememberScrollState()
                        WideSettingsLayout(
                            activeSection = activeSection,
                            onSelectSection = { selectedSection = it },
                            onClose = onClose,
                            detailScrollState = detailScrollState,
                            preferences = preferences,
                            onPreferencesChange = onPreferencesChange,
                            calendars = calendars,
                            connectionStatus = connectionStatus,
                            syncing = syncing,
                            onSync = onSync,
                            onOpenAccountSettings = onOpenAccountSettings,
                            onCheckSyncConfig = onCheckSyncConfig,
                            onToggleCalendar = onToggleCalendar,
                            onSetCalendarsVisible = onSetCalendarsVisible,
                            onCalendarCreate = onCalendarCreate,
                            onCalendarUpdate = onCalendarUpdate,
                            onCalendarDelete = onCalendarDelete,
                            onServerCalendarCreate = onServerCalendarCreate,
                            onServerCalendarUpdate = onServerCalendarUpdate,
                            onServerCalendarDelete = onServerCalendarDelete,
                            writableCalendarId = writableCalendarId,
                            onExportBackup = onExportBackup,
                            onImportBackup = onImportBackup,
                            onCopyEvents = onCopyEvents,
                            onOpenBackup = { selectedSection = SettingsSection.BACKUP },
                            onOpenAgendaRangePicker = { showAgendaRangePicker = true },
                            onOpenMonthStylePicker = { showMonthStylePicker = true },
                            onOpenCalDavSettings = { selectedSection = SettingsSection.ACCOUNTS },
                            onShowPicker = showNotificationPicker,
                            detectedUiScale = detectedUiScale,
                            onOpenShortcuts = onOpenShortcuts,
                            onSyncSpecialDates = onSyncSpecialDates,
                            onSpecialDateRemindersChange = onSpecialDateRemindersChange,
                            accountConfiguration = accountConfiguration,
                            lastSyncMillis = lastSyncMillis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WideSettingsLayout(
    activeSection: SettingsSection,
    onSelectSection: (SettingsSection) -> Unit,
    onClose: () -> Unit,
    detailScrollState: ScrollState,
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    calendars: List<CalendarItem>,
    connectionStatus: String,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onCheckSyncConfig: () -> Unit,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onCalendarCreate: (String, Color, String) -> Unit,
    onCalendarUpdate: (String, String, Color, String) -> Unit,
    onCalendarDelete: (String) -> Unit,
    onServerCalendarCreate: (suspend (String, Color, String) -> Unit)?,
    onServerCalendarUpdate: (suspend (String, String, Color, String) -> Unit)?,
    onServerCalendarDelete: (suspend (String) -> Unit)?,
    writableCalendarId: String?,
    onExportBackup: suspend () -> String?,
    onImportBackup: suspend (List<CalendarEvent>, String) -> BackupRestoreResult,
    onCopyEvents: suspend (String, String, (Int, Int) -> Unit) -> CalendarCopyResult,
    onOpenBackup: () -> Unit,
    onOpenAgendaRangePicker: () -> Unit,
    onOpenMonthStylePicker: () -> Unit,
    onOpenCalDavSettings: () -> Unit,
    onShowPicker: ((@Composable () -> Unit)?) -> Unit,
    detectedUiScale: Float?,
    onOpenShortcuts: () -> Unit,
    onSyncSpecialDates: (CalendulaPreferences) -> Unit,
    onSpecialDateRemindersChange: (SpecialDateType, List<Int>) -> Unit,
    accountConfiguration: CalDavAccountConfiguration,
    lastSyncMillis: Long,
) {
    val effectsSpec = rememberCalendarFadeSpec()
    val slideSpec = rememberCalendarSlideSpec()
    val railScrollState = rememberScrollState()

    LaunchedEffect(activeSection) {
        detailScrollState.scrollTo(0)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val railWidth = (maxWidth * 0.34f).coerceIn(360.dp, 460.dp)
        val detailHorizontalPadding = (maxWidth * 0.03f).coerceIn(24.dp, 48.dp)

        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.width(railWidth).fillMaxHeight(),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(72.dp)
                                .padding(start = 12.dp, end = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Ink,
                            )
                        }
                        Text(
                            "Settings",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        Column(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(railScrollState)
                                    .padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SettingsHubContent(
                                selectedSection = activeSection,
                                onSelectSection = onSelectSection,
                                onOpenShortcuts = onOpenShortcuts,
                            )
                        }
                        WideSettingsScrollbar(railScrollState)
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(28.dp),
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 4.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                Box(Modifier.fillMaxSize()) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(detailScrollState)
                                .padding(
                                    start = detailHorizontalPadding,
                                    end = detailHorizontalPadding,
                                    top = 12.dp,
                                    bottom = 32.dp,
                                ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.widthIn(max = 920.dp).fillMaxWidth()) {
                            AnimatedContent(
                                targetState = activeSection,
                                transitionSpec = {
                                    (
                                        fadeIn(effectsSpec) +
                                            slideInVertically(animationSpec = slideSpec) { (it / 28).coerceAtLeast(1) }
                                    ) togetherWith fadeOut(effectsSpec)
                                },
                                label = "settings-wide-section",
                            ) { section ->
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    SettingsCollapsingTitle(
                                        title = section.title,
                                        subtitle = section.subtitle,
                                        scrollState = detailScrollState,
                                    )
                                    SettingsSectionContent(
                                        section = section,
                                        preferences = preferences,
                                        onPreferencesChange = onPreferencesChange,
                                        calendars = calendars,
                                        connectionStatus = connectionStatus,
                                        syncing = syncing,
                                        onSync = onSync,
                                        onOpenAccountSettings = onOpenAccountSettings,
                                        onCheckSyncConfig = onCheckSyncConfig,
                                        onToggleCalendar = onToggleCalendar,
                                        onSetCalendarsVisible = onSetCalendarsVisible,
                                        onCalendarCreate = onCalendarCreate,
                                        onCalendarUpdate = onCalendarUpdate,
                                        onCalendarDelete = onCalendarDelete,
                                        onServerCalendarCreate = onServerCalendarCreate,
                                        onServerCalendarUpdate = onServerCalendarUpdate,
                                        onServerCalendarDelete = onServerCalendarDelete,
                                        writableCalendarId = writableCalendarId,
                                        onExportBackup = onExportBackup,
                                        onImportBackup = onImportBackup,
                                        onCopyEvents = onCopyEvents,
                                        onOpenBackup = onOpenBackup,
                                        onOpenAgendaRangePicker = onOpenAgendaRangePicker,
                                        onOpenMonthStylePicker = onOpenMonthStylePicker,
                                        onOpenCalDavSettings = onOpenCalDavSettings,
                                        onShowPicker = onShowPicker,
                                        detectedUiScale = detectedUiScale,
                                        onSyncSpecialDates = onSyncSpecialDates,
                                        onSpecialDateRemindersChange = onSpecialDateRemindersChange,
                                        accountConfiguration = accountConfiguration,
                                        lastSyncMillis = lastSyncMillis,
                                    )
                                }
                            }
                        }
                    }
                    WideSettingsScrollbar(detailScrollState)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NarrowSettingsLayout(
    selectedSection: SettingsSection?,
    onSelectSection: (SettingsSection) -> Unit,
    onBackToHub: () -> Unit,
    onClose: () -> Unit,
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    calendars: List<CalendarItem>,
    connectionStatus: String,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onCheckSyncConfig: () -> Unit,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onCalendarCreate: (String, Color, String) -> Unit,
    onCalendarUpdate: (String, String, Color, String) -> Unit,
    onCalendarDelete: (String) -> Unit,
    onServerCalendarCreate: (suspend (String, Color, String) -> Unit)?,
    onServerCalendarUpdate: (suspend (String, String, Color, String) -> Unit)?,
    onServerCalendarDelete: (suspend (String) -> Unit)?,
    writableCalendarId: String?,
    onExportBackup: suspend () -> String?,
    onImportBackup: suspend (List<CalendarEvent>, String) -> BackupRestoreResult,
    onCopyEvents: suspend (String, String, (Int, Int) -> Unit) -> CalendarCopyResult,
    onOpenBackup: () -> Unit,
    onOpenAgendaRangePicker: () -> Unit,
    onOpenMonthStylePicker: () -> Unit,
    onOpenCalDavSettings: () -> Unit,
    onShowPicker: ((@Composable () -> Unit)?) -> Unit,
    detectedUiScale: Float?,
    onOpenShortcuts: () -> Unit,
    onSyncSpecialDates: (CalendulaPreferences) -> Unit,
    onSpecialDateRemindersChange: (SpecialDateType, List<Int>) -> Unit,
    accountConfiguration: CalDavAccountConfiguration,
    lastSyncMillis: Long,
) {
    val effectsSpec = rememberCalendarFadeSpec()
    val slideSpec = rememberCalendarSlideSpec()

    AnimatedContent(
        targetState = selectedSection,
        transitionSpec = {
            directionalSlideTransition(
                forward = targetState != null,
                slideSpec = slideSpec,
                fadeSpec = effectsSpec,
                travelFraction = 4,
            )
        },
        modifier = Modifier.fillMaxSize(),
        label = "settings-narrow-flow",
    ) { section ->
        if (section == null) {
            SettingsPageScaffold(
                title = "Settings",
                onBack = onClose,
            ) {
                SettingsHubContent(
                    selectedSection = null,
                    onSelectSection = onSelectSection,
                    onOpenShortcuts = onOpenShortcuts,
                )
            }
        } else {
            SettingsPageScaffold(
                title = section.title,
                onBack = onBackToHub,
            ) {
                SettingsSectionContent(
                    section = section,
                    preferences = preferences,
                    onPreferencesChange = onPreferencesChange,
                    calendars = calendars,
                    connectionStatus = connectionStatus,
                    syncing = syncing,
                    onSync = onSync,
                    onOpenAccountSettings = onOpenAccountSettings,
                    onCheckSyncConfig = onCheckSyncConfig,
                    onToggleCalendar = onToggleCalendar,
                    onSetCalendarsVisible = onSetCalendarsVisible,
                    onCalendarCreate = onCalendarCreate,
                    onCalendarUpdate = onCalendarUpdate,
                    onCalendarDelete = onCalendarDelete,
                    onServerCalendarCreate = onServerCalendarCreate,
                    onServerCalendarUpdate = onServerCalendarUpdate,
                    onServerCalendarDelete = onServerCalendarDelete,
                    writableCalendarId = writableCalendarId,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onCopyEvents = onCopyEvents,
                    onOpenBackup = onOpenBackup,
                    onOpenAgendaRangePicker = onOpenAgendaRangePicker,
                    onOpenMonthStylePicker = onOpenMonthStylePicker,
                    onOpenCalDavSettings = onOpenCalDavSettings,
                    onShowPicker = onShowPicker,
                    detectedUiScale = detectedUiScale,
                    onSyncSpecialDates = onSyncSpecialDates,
                    onSpecialDateRemindersChange = onSpecialDateRemindersChange,
                    accountConfiguration = accountConfiguration,
                    lastSyncMillis = lastSyncMillis,
                )
            }
        }
    }
}

@Composable
private fun SettingsHubContent(
    selectedSection: SettingsSection?,
    onSelectSection: (SettingsSection) -> Unit,
    onOpenShortcuts: () -> Unit,
) {
    val formatLocale = LocalFormatLocale.current
    val language = remember(formatLocale) { formatLocaleLabel(formatLocale) }
    val scope = rememberCoroutineScope()
    var showPrivacy by remember { mutableStateOf(false) }
    var desktopEntryInstalled by remember { mutableStateOf(DesktopEntryIntegration.isInstalled()) }
    var desktopEntryBusy by remember { mutableStateOf(false) }
    var desktopEntryError by remember { mutableStateOf<String?>(null) }

    fun toggleDesktopEntry(target: Boolean) {
        if (desktopEntryBusy) return
        desktopEntryBusy = true
        desktopEntryError = null
        scope.launch {
            val ok = withContext(Dispatchers.IO) { DesktopEntryIntegration.setInstalled(target) }
            desktopEntryInstalled = withContext(Dispatchers.IO) { DesktopEntryIntegration.isInstalled() }
            if (!ok) {
                desktopEntryError =
                    if (target) {
                        "Could not write kalend.desktop (an unmanaged entry may already exist)."
                    } else {
                        "Could not remove kalend.desktop."
                    }
            }
            desktopEntryBusy = false
        }
    }
    if (showPrivacy) DesktopPrivacyDialog { showPrivacy = false }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsAppCard(shape = groupedRowShape(0, 1))

        SettingsHubGroup(label = "Look & behaviour", topPadding = 16.dp) {
            SettingsHubSectionRow(
                section = SettingsSection.APPEARANCE,
                selected = selectedSection == SettingsSection.APPEARANCE,
                shape = groupedRowShape(0, 4),
                onClick = { onSelectSection(SettingsSection.APPEARANCE) },
            )
            SettingsHubSectionRow(
                section = SettingsSection.VIEWS,
                selected = selectedSection == SettingsSection.VIEWS,
                shape = groupedRowShape(1, 4),
                onClick = { onSelectSection(SettingsSection.VIEWS) },
            )
            SettingsHubSectionRow(
                section = SettingsSection.EVENT_FORM,
                selected = selectedSection == SettingsSection.EVENT_FORM,
                shape = groupedRowShape(2, 4),
                onClick = { onSelectSection(SettingsSection.EVENT_FORM) },
            )
            SettingsHubSectionRow(
                section = SettingsSection.SYNC_AND_NOTIFICATIONS,
                selected = selectedSection == SettingsSection.SYNC_AND_NOTIFICATIONS,
                shape = groupedRowShape(3, 4),
                onClick = { onSelectSection(SettingsSection.SYNC_AND_NOTIFICATIONS) },
            )
        }

        SettingsHubGroup(label = "Data") {
            SettingsHubSectionRow(
                section = SettingsSection.CALENDARS,
                selected = selectedSection == SettingsSection.CALENDARS,
                shape = groupedRowShape(0, 4),
                onClick = { onSelectSection(SettingsSection.CALENDARS) },
            )
            SettingsHubSectionRow(
                section = SettingsSection.ACCOUNTS,
                selected = selectedSection == SettingsSection.ACCOUNTS,
                shape = groupedRowShape(1, 4),
                onClick = { onSelectSection(SettingsSection.ACCOUNTS) },
            )
            SettingsHubSectionRow(
                section = SettingsSection.SPECIAL_DATES,
                selected = selectedSection == SettingsSection.SPECIAL_DATES,
                shape = groupedRowShape(2, 4),
                onClick = { onSelectSection(SettingsSection.SPECIAL_DATES) },
            )
            SettingsHubSectionRow(
                section = SettingsSection.BACKUP,
                selected = selectedSection == SettingsSection.BACKUP,
                shape = groupedRowShape(3, 4),
                onClick = { onSelectSection(SettingsSection.BACKUP) },
            )
        }

        SettingsHubGroup(label = "App") {
            SettingsHubRow(
                title = "Application menu entry",
                subtitle =
                    desktopEntryError
                        ?: if (desktopEntryInstalled) {
                            "Installed in ~/.local/share/applications/kalend.desktop"
                        } else {
                            "Add Kalend to your desktop launcher and register .ics files"
                        },
                icon = Icons.Default.Apps,
                accent = ChipAccent.Tertiary,
                shape = groupedRowShape(0, 5),
                enabled = !desktopEntryBusy,
                subtitleMaxLines = 3,
                onClick = { toggleDesktopEntry(!desktopEntryInstalled) },
                trailing = {
                    Switch(
                        checked = desktopEntryInstalled,
                        onCheckedChange = { toggleDesktopEntry(it) },
                        enabled = !desktopEntryBusy,
                    )
                },
            )
            SettingsHubRow(
                title = "Keyboard shortcuts",
                subtitle = "Press Ctrl + / anywhere to open",
                icon = Icons.Default.Keyboard,
                accent = ChipAccent.Primary,
                shape = groupedRowShape(1, 5),
                onClick = onOpenShortcuts,
            )
            SettingsHubRow(
                title = "Interface language",
                subtitle = "English — the desktop interface is currently English-only.",
                icon = Icons.Default.Language,
                accent = ChipAccent.Tertiary,
                shape = groupedRowShape(2, 5),
                subtitleMaxLines = 3,
                onClick = null,
            )
            SettingsHubRow(
                title = "Date & time format",
                subtitle =
                    "$language — Month and weekday names, date order, first day of week, " +
                        "and automatic 12/24-hour time follow this locale. " +
                        "Restart the app after changing the OS locale.",
                icon = Icons.Default.Schedule,
                accent = ChipAccent.Tertiary,
                shape = groupedRowShape(3, 5),
                subtitleMaxLines = 5,
                onClick = null,
            )
            SettingsHubRow(
                title = "Report a problem",
                subtitle = "Open a desktop issue on GitHub",
                icon = Icons.Default.BugReport,
                accent = ChipAccent.Neutral,
                shape = groupedRowShape(4, 5),
                onClick = { openExternalUrl(DesktopProject.REPORT) },
            )
        }

        SettingsHubGroup(label = "About") {
            SettingsHubRow(
                title = "Source",
                icon = Icons.Default.Code,
                accent = ChipAccent.Neutral,
                shape = groupedRowShape(0, 4),
                onClick = { openExternalUrl(DesktopProject.SOURCE) },
            )
            SettingsHubRow(
                title = "License",
                subtitle = "Free software under the GPL-3.0-or-later, with no warranty",
                subtitleMaxLines = 3,
                icon = Icons.Default.Gavel,
                accent = ChipAccent.Neutral,
                shape = groupedRowShape(1, 4),
                onClick = { openExternalUrl(DesktopProject.LICENSE) },
            )
            SettingsHubSectionRow(
                section = SettingsSection.OPEN_SOURCE_LICENSES,
                selected = selectedSection == SettingsSection.OPEN_SOURCE_LICENSES,
                shape = groupedRowShape(2, 4),
                onClick = { onSelectSection(SettingsSection.OPEN_SOURCE_LICENSES) },
            )
            SettingsHubRow(
                title = "Privacy policy",
                icon = Icons.Default.PrivacyTip,
                accent = ChipAccent.Neutral,
                shape = groupedRowShape(3, 4),
                onClick = { showPrivacy = true },
            )
        }

        Text(
            "Version ${DesktopProject.version}",
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MutedInk,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SettingsAppCard(shape: Shape) {
    val iconPainter by
        produceState<BitmapPainter?>(initialValue = null) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        CalendarView::class.java.classLoader
                            .getResourceAsStream("kalend.png")
                            ?.use { ImageIO.read(it) }
                            ?.toComposeImageBitmap()
                            ?.let(::BitmapPainter)
                    }.getOrNull()
                }
        }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF1A5A57)),
                contentAlignment = Alignment.Center,
            ) {
                val painter = iconPainter
                if (painter != null) {
                    Image(
                        painter = painter,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = Color(0xFFFAF6F0),
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    DesktopProject.APP_NAME,
                    style = MaterialTheme.typography.titleLarge,
                    color = Ink,
                )
                Text(
                    DesktopProject.ATTRIBUTION,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
            }
        }
    }
}

@Composable
private fun SettingsHubGroup(
    label: String,
    topPadding: androidx.compose.ui.unit.Dp = 8.dp,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            modifier = Modifier.padding(top = topPadding),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
    }
}

@Composable
private fun SettingsHubSectionRow(
    section: SettingsSection,
    selected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
) {
    SettingsHubRow(
        title = section.title,
        subtitle = section.subtitle,
        icon = section.icon,
        accent = section.accent,
        shape = shape,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun SettingsHubRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    accent: ChipAccent,
    shape: Shape,
    selected: Boolean = false,
    enabled: Boolean = true,
    subtitleMaxLines: Int = 2,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val effectiveShape = if (selected) RoundedCornerShape(24.dp) else shape
    val containerColor =
        if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    val titleColor =
        if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            Ink
        }
    val subtitleColor =
        if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
        } else {
            MutedInk
        }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CalendulaTokens.ListRowMinHeight)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp)
                    .alpha(if (enabled) 1f else 0.5f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CalendulaTokens.GroupedInset),
        ) {
            CategoryIcon(icon = icon, accent = accent, selected = selected)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = if (selected) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = subtitleColor,
                        maxLines = subtitleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            trailing?.invoke()
        }
    }

    if (onClick != null && enabled) {
        MorphPressSurface(
            onClick = onClick,
            shape = effectiveShape,
            containerColor = containerColor,
            pressedContainerColor =
                if (selected) {
                    containerColor
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            modifier = Modifier.fillMaxWidth(),
        ) {
            rowContent()
        }
    } else {
        Surface(
            shape = effectiveShape,
            color = containerColor,
            modifier = Modifier.fillMaxWidth(),
        ) {
            rowContent()
        }
    }
}

@Composable
private fun CategoryIcon(
    icon: ImageVector,
    accent: ChipAccent,
    selected: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val (background, iconColor) =
        if (selected) {
            scheme.primary to scheme.onPrimary
        } else {
            when (accent) {
                ChipAccent.Neutral -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
                ChipAccent.Primary -> scheme.primaryContainer to scheme.onPrimaryContainer
                ChipAccent.Secondary -> scheme.secondaryContainer to scheme.onSecondaryContainer
                ChipAccent.Tertiary -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            }
        }
    Box(
        modifier =
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SettingsSectionContent(
    section: SettingsSection,
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    calendars: List<CalendarItem>,
    connectionStatus: String,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onCheckSyncConfig: () -> Unit,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onCalendarCreate: (String, Color, String) -> Unit,
    onCalendarUpdate: (String, String, Color, String) -> Unit,
    onCalendarDelete: (String) -> Unit,
    onServerCalendarCreate: (suspend (String, Color, String) -> Unit)?,
    onServerCalendarUpdate: (suspend (String, String, Color, String) -> Unit)?,
    onServerCalendarDelete: (suspend (String) -> Unit)?,
    writableCalendarId: String?,
    onExportBackup: suspend () -> String?,
    onImportBackup: suspend (List<CalendarEvent>, String) -> BackupRestoreResult,
    onCopyEvents: suspend (String, String, (Int, Int) -> Unit) -> CalendarCopyResult,
    onOpenBackup: () -> Unit,
    onOpenAgendaRangePicker: () -> Unit,
    onOpenMonthStylePicker: () -> Unit,
    onOpenCalDavSettings: () -> Unit,
    onShowPicker: ((@Composable () -> Unit)?) -> Unit,
    detectedUiScale: Float?,
    onSyncSpecialDates: (CalendulaPreferences) -> Unit,
    onSpecialDateRemindersChange: (SpecialDateType, List<Int>) -> Unit,
    accountConfiguration: CalDavAccountConfiguration,
    lastSyncMillis: Long,
) {
    when (section) {
        SettingsSection.APPEARANCE ->
            AppearanceSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                detectedUiScale = detectedUiScale,
            )

        SettingsSection.VIEWS ->
            ViewsSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                onOpenAgendaRangePicker = onOpenAgendaRangePicker,
                onOpenMonthStylePicker = onOpenMonthStylePicker,
            )

        SettingsSection.EVENT_FORM ->
            EventFormSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                calendars = calendars,
            )

        SettingsSection.SYNC_AND_NOTIFICATIONS ->
            NotificationSettings(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                calendars = calendars,
                onShowPicker = onShowPicker,
            )

        SettingsSection.ACCOUNTS ->
            AccountsSettingsSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                accountConfiguration = accountConfiguration,
                lastSyncMillis = lastSyncMillis,
                connectionStatus = connectionStatus,
                syncing = syncing,
                onSync = onSync,
                onOpenAccountSettings = onOpenAccountSettings,
                onCheckSyncConfig = onCheckSyncConfig,
            )

        SettingsSection.CALENDARS ->
            CalendarsSection(
                calendars = calendars,
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                onToggleCalendar = onToggleCalendar,
                onSetCalendarsVisible = onSetCalendarsVisible,
                onCalendarCreate = onCalendarCreate,
                onCalendarUpdate = onCalendarUpdate,
                onCalendarDelete = onCalendarDelete,
                onServerCalendarCreate = onServerCalendarCreate,
                onServerCalendarUpdate = onServerCalendarUpdate,
                onServerCalendarDelete = onServerCalendarDelete,
                onOpenBackup = onOpenBackup,
                onOpenCalDavSettings = onOpenCalDavSettings,
            )

        SettingsSection.SPECIAL_DATES ->
            SpecialDatesSettingsSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                onSyncSpecialDates = onSyncSpecialDates,
                onRemindersChange = onSpecialDateRemindersChange,
            )

        SettingsSection.BACKUP ->
            BackupSettingsSection(
                allCalendars = calendars,
                writableCalendars = calendars.filter { it.mutable },
                defaultTargetCalendarId = writableCalendarId,
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onCopyEvents = onCopyEvents,
            )

        SettingsSection.OPEN_SOURCE_LICENSES -> OpenSourceLicensesSection()
    }
}

@Composable
private fun AppearanceSection(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    detectedUiScale: Float? = null,
) {
    val systemModeSelected = preferences.appearanceMode == AppearanceMode.SYSTEM
    val autoScaleLabel =
        detectedUiScale?.let { "Automatic (${formatScalePercent(it)})" } ?: DisplayScaleOption.AUTO.label

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SettingsDropdownRow(
                title = "Theme",
                subtitle = "Whether the app is light or dark. The choice applies immediately.",
                selectedLabel = preferences.appearanceMode.label,
                shape = groupedRowShape(0, 4),
            ) { dismiss ->
                AppearanceMode.entries.forEach { mode ->
                    SettingsDropdownItem(
                        label = mode.label,
                        selected = mode == preferences.appearanceMode,
                        onClick = {
                            dismiss()
                            onPreferencesChange(preferences.copy(appearanceMode = mode))
                        },
                    )
                }
            }
            SettingsDropdownRow(
                title = "Display scale",
                subtitle = "UI scaling for HiDPI and Wayland displays. Applies immediately.",
                selectedLabel =
                    if (preferences.displayScale == DisplayScaleOption.AUTO) {
                        autoScaleLabel
                    } else {
                        preferences.displayScale.label
                    },
                shape = groupedRowShape(1, 4),
            ) { dismiss ->
                DisplayScaleOption.entries.forEach { option ->
                    SettingsDropdownItem(
                        label = if (option == DisplayScaleOption.AUTO) autoScaleLabel else option.label,
                        selected = option == preferences.displayScale,
                        onClick = {
                            dismiss()
                            onPreferencesChange(preferences.copy(displayScale = option))
                        },
                    )
                }
            }
            SettingsSwitchRow(
                title = "Use GTK theme colors",
                subtitle =
                    if (systemModeSelected) {
                        "Reads the GTK palette when Theme is set to System (GTK)."
                    } else {
                        "Available when Theme is set to System (GTK)."
                    },
                checked = preferences.followGtkPalette,
                enabled = systemModeSelected,
                shape = groupedRowShape(2, 4),
                onCheckedChange = { enabled ->
                    onPreferencesChange(preferences.copy(followGtkPalette = enabled))
                },
            )
            SettingsSwitchRow(
                title = "Harmonise calendar colours",
                subtitle =
                    "Keep each calendar's hue but even out its brightness, so every event stays legible " +
                        "and the colours sit together. Turn off to show the raw colours from the calendar source.",
                checked = preferences.harmoniseCalendarColors,
                shape = groupedRowShape(3, 4),
                onCheckedChange = { enabled ->
                    onPreferencesChange(preferences.copy(harmoniseCalendarColors = enabled))
                },
            )
        }
        var fontImportMessage by remember { mutableStateOf<String?>(null) }
        var importingFontRole by remember { mutableStateOf<FontRole?>(null) }
        val scope = rememberCoroutineScope()
        Column(verticalArrangement = Arrangement.spacedBy(CalendulaTokens.GroupedGap)) {
            listOf("Headings font" to FontRole.BRAND, "Body font" to FontRole.PLAIN).forEachIndexed {
                index,
                (title, role),
                ->
                val selectedFont =
                    if (role == FontRole.BRAND) preferences.headingFont else preferences.bodyFont
                val selectedStamp =
                    if (role == FontRole.BRAND) preferences.headingFontStamp else preferences.bodyFontStamp
                val storedCustomFamily = remember(role, selectedStamp) { customFontFamily(role) }
                SettingsDropdownRow(
                    title = title,
                    subtitle =
                        when {
                            importingFontRole == role -> "Choosing font file…"
                            index == 0 -> "Page headings"
                            else -> "Event details and lists"
                        },
                    selectedLabel = selectedFont.label,
                    shape = groupedRowShape(index, 2),
                ) { dismiss ->
                    AppFont.entries.forEach { font ->
                        val isCustom = font == AppFont.CUSTOM
                        val previewFamily =
                            when {
                                isCustom -> storedCustomFamily ?: CalendulaFontFamily
                                else -> font.fontFamily()
                            }
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text =
                                        if (isCustom && selectedFont != AppFont.CUSTOM) {
                                            "Choose file…"
                                        } else {
                                            font.label
                                        },
                                    style = MaterialTheme.typography.pickerOption,
                                )
                            },
                            leadingIcon = {
                                Text(
                                    "Ag",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontFamily = previewFamily,
                                )
                            },
                            trailingIcon =
                                if (selectedFont == font) {
                                    { Icon(Icons.Default.Check, null) }
                                } else {
                                    null
                                },
                            onClick = {
                                dismiss()
                                if (isCustom) {
                                    if (importingFontRole != null) return@DropdownMenuItem
                                    fontImportMessage = null
                                    scope.launch {
                                        importingFontRole = role
                                        try {
                                            val path =
                                                withContext(Dispatchers.IO) {
                                                    XdgFilePortal.openFile(
                                                        title = if (index == 0) "Choose headings font" else "Choose body font",
                                                        initialDirectory = Path.of(System.getProperty("user.home")),
                                                    )
                                                }
                                            if (path != null) {
                                                val imported =
                                                    withContext(Dispatchers.IO) {
                                                        CustomFontStore.import(role, path)
                                                    }
                                                if (imported) {
                                                    onPreferencesChange(
                                                        if (role == FontRole.BRAND) {
                                                            preferences.copy(
                                                                headingFont = AppFont.CUSTOM,
                                                                headingFontStamp = preferences.headingFontStamp + 1,
                                                            )
                                                        } else {
                                                            preferences.copy(
                                                                bodyFont = AppFont.CUSTOM,
                                                                bodyFontStamp = preferences.bodyFontStamp + 1,
                                                            )
                                                        },
                                                    )
                                                } else {
                                                    fontImportMessage =
                                                        "Couldn't read that file as a font."
                                                }
                                            }
                                        } catch (_: Exception) {
                                            fontImportMessage = "Could not open the file chooser."
                                        } finally {
                                            importingFontRole = null
                                        }
                                    }
                                } else {
                                    onPreferencesChange(
                                        if (role == FontRole.BRAND) {
                                            preferences.copy(headingFont = font)
                                        } else {
                                            preferences.copy(bodyFont = font)
                                        },
                                    )
                                }
                            },
                        )
                    }
                }
            }
            fontImportMessage?.let { message ->
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ViewsSection(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    onOpenAgendaRangePicker: () -> Unit,
    onOpenMonthStylePicker: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("All views")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsDropdownRow(
                    title = "Default view",
                    subtitle = "The view Kalend opens on when you start it.",
                    selectedLabel = preferences.defaultView.label(preferences.multiDayViewDays),
                    shape = groupedRowShape(0, 5),
                ) { dismiss ->
                    CalendarView.entries.forEach { view ->
                        SettingsDropdownItem(
                            label = view.label(preferences.multiDayViewDays),
                            selected = view == preferences.defaultView,
                            onClick = {
                                dismiss()
                                onPreferencesChange(preferences.copy(defaultView = view))
                            },
                        )
                    }
                }
                SettingsDropdownRow(
                    title = "Week starts on",
                    subtitle = "The day every week begins on, in all views.",
                    selectedLabel = preferences.weekStart.label,
                    shape = groupedRowShape(1, 5),
                ) { dismiss ->
                    WeekStartOption.entries.forEach { option ->
                        SettingsDropdownItem(
                            label = option.label,
                            selected = option == preferences.weekStart,
                            onClick = {
                                dismiss()
                                onPreferencesChange(preferences.copy(weekStart = option))
                            },
                        )
                    }
                }
                SettingsDropdownRow(
                    title = "Time format",
                    subtitle = "How times are written throughout the app. Automatic follows your system setting.",
                    selectedLabel = preferences.timeFormat.label,
                    shape = groupedRowShape(2, 5),
                ) { dismiss ->
                    TimeFormatOption.entries.forEach { option ->
                        SettingsDropdownItem(
                            label = option.label,
                            selected = option == preferences.timeFormat,
                            onClick = {
                                dismiss()
                                onPreferencesChange(preferences.copy(timeFormat = option))
                            },
                        )
                    }
                }
                SettingsSwitchRow(
                    title = "Today button in toolbar",
                    subtitle = "Show a jump-to-today button in the toolbar instead of a floating button",
                    checked = preferences.toolbarToday,
                    onCheckedChange = { onPreferencesChange(preferences.copy(toolbarToday = it)) },
                    shape = groupedRowShape(3, 5),
                )
                SettingsSwitchRow(
                    title = "Dim completed events",
                    subtitle = "Fade events that have already ended in month and week view",
                    checked = preferences.dimCompletedEvents,
                    onCheckedChange = { onPreferencesChange(preferences.copy(dimCompletedEvents = it)) },
                    shape = groupedRowShape(4, 5),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Events")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsDropdownRow(
                    "Tapping an event opens",
                    "Events you can't edit always open the details.",
                    if (preferences.tapOpensEditor) "Edit form" else "Details",
                    groupedRowShape(0, 3),
                ) { dismiss ->
                    listOf("Details", "Edit form").forEachIndexed { index, label ->
                        SettingsDropdownItem(label, preferences.tapOpensEditor == (index == 1)) {
                            dismiss()
                            onPreferencesChange(preferences.copy(tapOpensEditor = index == 1))
                        }
                    }
                }
                SettingsSwitchRow(
                    title = "Drag to reschedule",
                    subtitle = "Move an event by dragging it to another day or time",
                    checked = preferences.dragToReschedule,
                    shape = groupedRowShape(1, 3),
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(dragToReschedule = enabled))
                    },
                )
                SettingsSwitchRow(
                    title = "Quick add bar",
                    subtitle = "Type a new event in one line with @date and +calendar",
                    checked = preferences.quickAddBar,
                    shape = groupedRowShape(2, 3),
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(quickAddBar = enabled))
                    },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Month view")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsActionRow(
                    title = "Month view style",
                    subtitle = "${preferences.monthViewStyle.label} — ${preferences.monthViewStyle.summary}",
                    shape = groupedRowShape(0, 3),
                    onClick = onOpenMonthStylePicker,
                )
                SettingsSwitchRow(
                    title = "Week numbers",
                    subtitle = "Show calendar-week numbers in month view",
                    checked = preferences.showWeekNumbers,
                    shape = groupedRowShape(1, 3),
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(showWeekNumbers = enabled))
                    },
                )
                SettingsSwitchRow(
                    title = "Start times",
                    subtitle = "Show event start times in month cells when they fit",
                    checked = preferences.showMonthStartTimes,
                    shape = groupedRowShape(2, 3),
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(showMonthStartTimes = enabled))
                    },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val hours = preferences.timelineHours
            val use24Hour = LocalUse24HourFormat.current
            val locale = LocalFormatLocale.current

            fun hourLabel(hour: Int): String = if (hour >= 24 && use24Hour) "24:00" else formatClockHour(hour % 24, use24Hour, locale)
            val rowCount = if (hours.enabled) 6 else 4
            SectionLabel("Week & day")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsDropdownRow(
                    title = "Multi-day view",
                    subtitle = "How many days the multi-day view shows side by side. Today opens in the first column.",
                    selectedLabel = "${preferences.multiDayViewDays} days",
                    shape = groupedRowShape(0, rowCount),
                ) { dismiss ->
                    (2..7).forEach { count ->
                        SettingsDropdownItem(
                            label = "$count days",
                            selected = count == preferences.multiDayViewDays,
                            onClick = {
                                dismiss()
                                onPreferencesChange(preferences.copy(multiDayViewDays = count))
                            },
                        )
                    }
                }
                SettingsDropdownRow(
                    title = "Hour height",
                    subtitle =
                        if (hours.enabled) {
                            "Set by Visible hours"
                        } else {
                            "How much vertical space one hour takes in week and day view. Both views share this setting."
                        },
                    selectedLabel = preferences.timelineScale.label,
                    shape = groupedRowShape(1, rowCount),
                    enabled = !hours.enabled,
                ) { dismiss ->
                    val options =
                        TimelineScale.presets +
                            listOfNotNull(preferences.timelineScale as? TimelineScale.Custom)
                    options.forEach { scale ->
                        SettingsDropdownItem(
                            label = scale.label,
                            summary = scale.summary,
                            selected = scale == preferences.timelineScale,
                            onClick = {
                                dismiss()
                                onPreferencesChange(preferences.copy(timelineScale = scale))
                            },
                        )
                    }
                }
                SettingsSwitchRow(
                    title = "Visible hours",
                    subtitle =
                        if (hours.enabled) {
                            "${hourLabel(hours.startHour)} – ${hourLabel(hours.endHour)} fills the screen when a view opens"
                        } else {
                            "Fit a range of hours to the screen when week, multi-day or day view opens"
                        },
                    checked = hours.enabled,
                    shape = groupedRowShape(2, rowCount),
                    onCheckedChange = { enabled ->
                        onPreferencesChange(
                            preferences.copy(
                                timelineHours =
                                    TimelineHours.of(
                                        enabled = enabled,
                                        startHour = hours.startHour,
                                        endHour = hours.endHour,
                                    ),
                            ),
                        )
                    },
                )
                if (hours.enabled) {
                    SettingsDropdownRow(
                        title = "From",
                        subtitle =
                            "The hour at the top of the screen when week, multi-day or day view opens. " +
                                "Earlier hours are still a scroll away.",
                        selectedLabel = hourLabel(hours.startHour),
                        shape = groupedRowShape(3, rowCount),
                    ) { dismiss ->
                        TimelineHours.startOptions(hours.endHour).forEach { start ->
                            SettingsDropdownItem(
                                label = hourLabel(start),
                                selected = start == hours.startHour,
                                onClick = {
                                    dismiss()
                                    onPreferencesChange(
                                        preferences.copy(
                                            timelineHours =
                                                TimelineHours.of(
                                                    enabled = hours.enabled,
                                                    startHour = start,
                                                    endHour = hours.endHour,
                                                ),
                                        ),
                                    )
                                },
                            )
                        }
                    }
                    SettingsDropdownRow(
                        title = "Until",
                        subtitle =
                            "The hour at the bottom of the screen when a view opens. " +
                                "Later hours are still a scroll away, and pinching zooms until the view is opened again.",
                        selectedLabel = hourLabel(hours.endHour),
                        shape = groupedRowShape(4, rowCount),
                    ) { dismiss ->
                        TimelineHours.endOptions(hours.startHour).forEach { end ->
                            SettingsDropdownItem(
                                label = hourLabel(end),
                                selected = end == hours.endHour,
                                onClick = {
                                    dismiss()
                                    onPreferencesChange(
                                        preferences.copy(
                                            timelineHours =
                                                TimelineHours.of(
                                                    enabled = hours.enabled,
                                                    startHour = hours.startHour,
                                                    endHour = end,
                                                ),
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
                SettingsSwitchRow(
                    title = "Hour grid",
                    subtitle = "Seat each hour in its own cell in week and day view",
                    checked = preferences.showHourGrid,
                    shape = groupedRowShape(if (hours.enabled) 5 else 3, rowCount),
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(showHourGrid = enabled))
                    },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Agenda")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsActionRow("Agenda range", preferences.agendaRange.label(), groupedRowShape(0, 3), onClick = onOpenAgendaRangePicker)
                SettingsDropdownRow(
                    title = "Past events",
                    subtitle = "What the agenda does with events that have already ended.",
                    selectedLabel = preferences.pastEventDisplay.label,
                    shape = groupedRowShape(1, 3),
                ) { dismiss ->
                    PastEventDisplay.entries.forEach { display ->
                        SettingsDropdownItem(
                            label = display.label,
                            selected = display == preferences.pastEventDisplay,
                            onClick = {
                                dismiss()
                                onPreferencesChange(preferences.copy(pastEventDisplay = display))
                            },
                        )
                    }
                }
                SettingsSwitchRow(
                    title = "Range bar",
                    subtitle =
                        "Show a bar at the top of the agenda naming the dates shown, with a button to switch the range for the session",
                    checked = preferences.agendaRangeBar,
                    onCheckedChange = { onPreferencesChange(preferences.copy(agendaRangeBar = it)) },
                    shape = groupedRowShape(2, 3),
                )
            }
        }
    }
}

@Composable
private fun EventFormSection(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    calendars: List<CalendarItem>,
) {
    val writableCalendars = calendars.filter { it.mutable }
    val selectedCalendar =
        writableCalendars.firstOrNull { it.id == preferences.defaultCalendarId }
    var editingTemplateId by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Fields shown by default — everything else sits behind \"More fields\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedInk,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MoreFieldKind.entries.forEachIndexed { index, field ->
                    SettingsSwitchRow(
                        title = field.title,
                        checked =
                            when (field) {
                                MoreFieldKind.LOCATION -> preferences.showLocation
                                MoreFieldKind.DESCRIPTION -> preferences.showDescription
                                else -> field in preferences.defaultFormFields
                            },
                        shape = groupedRowShape(index, MoreFieldKind.entries.size),
                        leading = { SettingsRowIcon(field.icon) },
                        onCheckedChange = { enabled ->
                            val fields =
                                if (enabled) {
                                    preferences.defaultFormFields + field
                                } else {
                                    preferences.defaultFormFields - field
                                }
                            onPreferencesChange(
                                when (field) {
                                    MoreFieldKind.LOCATION -> preferences.copy(showLocation = enabled)
                                    MoreFieldKind.DESCRIPTION -> preferences.copy(showDescription = enabled)
                                    else -> preferences.copy(defaultFormFields = fields)
                                },
                            )
                        },
                    )
                }
            }
        }

        SettingsDropdownRow(
            title = "Default calendar",
            subtitle = selectedCalendar?.name ?: "Automatic",
            selectedLabel = selectedCalendar?.name ?: "Automatic",
            shape = groupedRowShape(0, 1),
            leading = {
                if (selectedCalendar != null) {
                    CalendarColorChip(
                        color = selectedCalendar.color,
                        size = 24.dp,
                        glyphSize = 14.dp,
                    )
                } else {
                    SettingsRowIcon(Icons.Default.CalendarMonth)
                }
            },
        ) { dismiss ->
            SettingsDropdownItem(
                label = "Automatic",
                selected = selectedCalendar == null,
                onClick = {
                    dismiss()
                    onPreferencesChange(preferences.copy(defaultCalendarId = null))
                },
            )
            writableCalendars.forEach { calendar ->
                DropdownMenuItem(
                    leadingIcon = {
                        CalendarColorChip(
                            color = calendar.color,
                            size = 24.dp,
                            glyphSize = 14.dp,
                        )
                    },
                    text = {
                        Column {
                            Text(
                                calendar.name,
                                style = MaterialTheme.typography.pickerOption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                calendar.owner,
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    trailingIcon =
                        if (calendar.id == selectedCalendar?.id) {
                            {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                    onClick = {
                        dismiss()
                        onPreferencesChange(
                            preferences.copy(defaultCalendarId = calendar.id),
                        )
                    },
                )
            }
        }

        SettingsSwitchRow(
            title = "Focus title on new event",
            subtitle = "When you start a new event, place the cursor in the title field and open the keyboard right away.",
            checked = preferences.autofocusEventTitle,
            shape = groupedRowShape(0, 1),
            leading = { SettingsRowIcon(Icons.Default.Keyboard) },
            onCheckedChange = { enabled ->
                onPreferencesChange(preferences.copy(autofocusEventTitle = enabled))
            },
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Templates",
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
            )
            Text(
                "Save a template from the event editor's template button. Applying one to a new event starts it over with the template's fields; on an existing event it replaces only those fields.",
                style = MaterialTheme.typography.bodySmall,
                color = MutedInk,
            )
            SettingsSwitchRow(
                title = "Templates in the + menu",
                subtitle = "For a new event, + offers your pinned or most recently used templates next to a blank event.",
                checked = preferences.templatePickerOnNewEvent,
                onCheckedChange = { enabled ->
                    onPreferencesChange(preferences.copy(templatePickerOnNewEvent = enabled))
                },
                shape = groupedRowShape(0, 1),
                leading = { SettingsRowIcon(TemplateIcon) },
            )
            if (preferences.eventTemplates.isEmpty()) {
                Surface(
                    shape = groupedRowShape(0, 1),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "No templates yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                        modifier = Modifier.padding(horizontal = CalendulaTokens.GroupedInset, vertical = 16.dp),
                    )
                }
            } else {
                val pinnedCount = preferences.eventTemplates.count { it.pinned }
                if (preferences.templatePickerOnNewEvent) {
                    Text(
                        "Pin up to $MAX_MENU_TEMPLATES templates for the + menu. While none are pinned, it offers the most recently used ones.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    preferences.eventTemplates.forEachIndexed { index, template ->
                        val canPin = template.pinned || pinnedCount < MAX_MENU_TEMPLATES
                        Surface(
                            onClick = { editingTemplateId = template.id },
                            shape = groupedRowShape(index, preferences.eventTemplates.size),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = CalendulaTokens.ListRowMinHeight)
                                        .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                TemplateLeading(template, calendars)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        template.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = Ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        templateFieldsLine(template),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedInk,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (preferences.templatePickerOnNewEvent) {
                                    Switch(
                                        checked = template.pinned,
                                        onCheckedChange = { pinned ->
                                            onPreferencesChange(
                                                preferences.copy(
                                                    eventTemplates =
                                                        preferences.eventTemplates.withPinned(template.id, pinned),
                                                ),
                                            )
                                        },
                                        enabled = canPin,
                                        modifier =
                                            Modifier.semantics {
                                                contentDescription = "Pin ${template.name}"
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        var perCalendarExpanded by remember { mutableStateOf(false) }
        val bottomRowCount = 3 + if (perCalendarExpanded) writableCalendars.size else 0
        var bottomRow = 0
        Column(verticalArrangement = Arrangement.spacedBy(CalendulaTokens.GroupedGap)) {
            SettingsDropdownRow(
                title = "Default duration",
                subtitle = formatDurationLabel(preferences.defaultEventDurationMinutes),
                selectedLabel = formatDurationLabel(preferences.defaultEventDurationMinutes),
                shape = groupedRowShape(bottomRow++, bottomRowCount),
                leading = { SettingsRowIcon(Icons.Default.Schedule) },
            ) { dismiss ->
                eventDurationOptions.forEach { minutes ->
                    SettingsDropdownItem(
                        label = formatDurationLabel(minutes),
                        selected = minutes == preferences.defaultEventDurationMinutes,
                        onClick = {
                            dismiss()
                            onPreferencesChange(
                                preferences.copy(defaultEventDurationMinutes = minutes),
                            )
                        },
                    )
                }
            }
            MorphPressSurface(
                onClick = { if (writableCalendars.isNotEmpty()) perCalendarExpanded = !perCalendarExpanded },
                enabled = writableCalendars.isNotEmpty(),
                shape = groupedRowShape(bottomRow++, bottomRowCount),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = CalendulaTokens.ListRowMinHeight)
                            .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp)
                            .alpha(if (writableCalendars.isNotEmpty()) 1f else 0.5f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Per-calendar duration",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Ink,
                        )
                        Text(
                            "Give a calendar its own default length — e.g. 8 hours for work shifts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedInk,
                        )
                    }
                    NotificationPickerExpandTrailing(perCalendarExpanded)
                }
            }
            if (perCalendarExpanded) {
                writableCalendars.forEach { calendar ->
                    val duration = preferences.perCalendarEventDuration[calendar.id]
                    val fallback = "Default (${formatDurationLabel(preferences.defaultEventDurationMinutes)})"
                    SettingsDropdownRow(
                        title = calendar.name,
                        subtitle = calendar.owner,
                        selectedLabel = duration?.let(::formatDurationLabel) ?: fallback,
                        shape = groupedRowShape(bottomRow++, bottomRowCount),
                        leading = { CalendarColorChip(color = calendar.color) },
                    ) { dismiss ->
                        (listOf(null) + eventDurationOptions).forEach { minutes ->
                            SettingsDropdownItem(
                                label =
                                    minutes?.let(
                                        ::formatDurationLabel,
                                    ) ?: fallback,
                                selected = minutes == duration,
                                onClick = {
                                    dismiss()
                                    val overrides = preferences.perCalendarEventDuration
                                    onPreferencesChange(
                                        preferences.copy(
                                            perCalendarEventDuration =
                                                if (minutes ==
                                                    null
                                                ) {
                                                    overrides - calendar.id
                                                } else {
                                                    overrides + (calendar.id to minutes)
                                                },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                }
            }
            SettingsSwitchRow(
                title = "Allow colors on unsupported calendars",
                subtitle =
                    "Some calendars (e.g. certain CalDAV) publish no color set; a custom event color may be dropped " +
                        "or overwritten on their next sync. That's a limitation of those calendars, not something Kalend can fix.",
                checked = preferences.allowColorOnUnsupportedCalendars,
                shape = groupedRowShape(bottomRow++, bottomRowCount),
                onCheckedChange = { enabled ->
                    onPreferencesChange(preferences.copy(allowColorOnUnsupportedCalendars = enabled))
                },
            )
        }
    }

    preferences.eventTemplates.firstOrNull { it.id == editingTemplateId }?.let { template ->
        TemplateEditorDialog(
            values = template,
            offered = TemplateField.entries.filter { it in template.fields },
            initialName = template.name,
            initialFields = template.fields,
            calendars = calendars,
            existing = preferences.eventTemplates,
            onSave = { name, fields ->
                val updated = template.copy(name = name, fields = fields).normalized()
                onPreferencesChange(
                    preferences.copy(
                        eventTemplates = preferences.eventTemplates.withTemplate(updated),
                    ),
                )
                editingTemplateId = null
            },
            onClose = { editingTemplateId = null },
            onDelete = {
                onPreferencesChange(
                    preferences.copy(
                        eventTemplates = preferences.eventTemplates.filterNot { it.id == template.id },
                        recentTemplateIds = preferences.recentTemplateIds - template.id,
                    ),
                )
                editingTemplateId = null
            },
        )
    }
}

@Composable
private fun AccountsSettingsSection(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    accountConfiguration: CalDavAccountConfiguration,
    lastSyncMillis: Long,
    connectionStatus: String,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onCheckSyncConfig: () -> Unit,
) {
    val hasAccount = accountConfiguration.username.isNotBlank() || accountConfiguration.hasSavedPassword
    val accountHost = formatCalDavHost(accountConfiguration.serviceUrl)
    val syncSubtitle =
        when {
            syncing -> "Syncing…"
            lastSyncMillis > 0L -> formatRelativeTimeShort(lastSyncMillis)
            else -> connectionStatus
        }
    val accountSubtitle =
        if (accountConfiguration.username.isNotBlank()) {
            "${accountConfiguration.username} · $syncSubtitle"
        } else {
            syncSubtitle
        }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (hasAccount) {
            MorphPressSurface(
                onClick = onOpenAccountSettings,
                shape = groupedRowShape(0, 1),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            accountHost,
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            accountSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onSync,
                        enabled = !syncing,
                    ) {
                        if (syncing) {
                            ExpressiveLoadingIndicator(
                                modifier = Modifier.size(26.dp),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        } else {
                            Icon(
                                Icons.Default.Sync,
                                contentDescription = "Sync now",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SettingsDropdownRow(
                title = "Sync automatically",
                subtitle = preferences.autoSyncInterval.label,
                selectedLabel = preferences.autoSyncInterval.label,
                shape = groupedRowShape(0, 2),
            ) { dismiss ->
                AutoSyncInterval.entries.forEach { interval ->
                    SettingsDropdownItem(
                        label = interval.label,
                        selected = interval == preferences.autoSyncInterval,
                        onClick = {
                            dismiss()
                            onPreferencesChange(preferences.copy(autoSyncInterval = interval))
                        },
                    )
                }
            }
            SettingsActionRow(
                title = "Check sync config",
                subtitle = "Verify server discovery, credentials, and calendars",
                enabled = !syncing,
                shape = groupedRowShape(1, 2),
                onClick = onCheckSyncConfig,
            )
        }

        MorphPressSurface(
            onClick = onOpenAccountSettings,
            shape = groupedRowShape(0, 1),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = CalendulaTokens.ListRowMinHeight)
                        .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    if (hasAccount) "Add an account" else "Add a CalDAV account",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                )
            }
        }
    }
}

internal fun formatCalDavHost(serviceUrl: String): String =
    runCatching {
        val uri = java.net.URI(serviceUrl.trim())
        uri.host?.takeIf(String::isNotBlank)
    }.getOrNull() ?: serviceUrl.trim().ifBlank { "CalDAV" }

internal fun formatCalDavOwner(configuration: CalDavAccountConfiguration): String {
    val uri = runCatching { java.net.URI(configuration.serviceUrl.trim()) }.getOrNull()
    val host = uri?.host?.takeIf(String::isNotBlank)
    val port = uri?.port ?: -1
    val defaultPort =
        when (uri?.scheme?.lowercase()) {
            "https" -> 443
            "http" -> 80
            else -> -1
        }
    val hostWithPort =
        when {
            host == null -> null
            port > 0 && port != defaultPort -> "$host:$port"
            else -> host
        }
    val user = configuration.username.trim().takeIf(String::isNotEmpty)
    return when {
        user != null && hostWithPort != null -> "$user@$hostWithPort"
        hostWithPort != null -> hostWithPort
        user != null -> user
        else -> "CalDAV"
    }
}

private fun formatRelativeTimeShort(
    timestampMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
): String {
    val elapsed = (nowMillis - timestampMillis).coerceAtLeast(0L)
    val minutes = elapsed / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "just now"
        minutes < 60L -> "$minutes minute${if (minutes == 1L) "" else "s"} ago"
        hours < 24L -> "$hours hour${if (hours == 1L) "" else "s"} ago"
        else -> "$days day${if (days == 1L) "" else "s"} ago"
    }
}

@Composable
private fun CalDavSettingsPage(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    connectionStatus: String,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onCheckSyncConfig: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    RegisterOverlayDismiss(visible = true, onDismiss = onBack)
    SettingsPageScaffold(
        title = "CalDAV account settings",
        onBack = onBack,
        modifier = modifier,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Surface(
                        shape = groupedRowShape(0, 4),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            SettingsRowIcon(Icons.Outlined.Cloud)
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    "CalDAV sync",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Ink,
                                )
                                Text(
                                    connectionStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedInk,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FilledTonalButton(
                                onClick = onSync,
                                enabled = !syncing,
                                shape = MaterialTheme.shapes.large,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                if (syncing) {
                                    ExpressiveLoadingIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Syncing…")
                                } else {
                                    Icon(
                                        Icons.Default.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sync now")
                                }
                            }
                        }
                    }
                    SettingsDropdownRow(
                        title = "Auto-sync interval",
                        subtitle = "How often Kalend syncs in the background",
                        selectedLabel = preferences.autoSyncInterval.label,
                        shape = groupedRowShape(1, 4),
                        leading = { SettingsRowIcon(Icons.Default.Autorenew) },
                    ) { dismiss ->
                        AutoSyncInterval.entries.forEach { interval ->
                            SettingsDropdownItem(
                                label = interval.label,
                                selected = interval == preferences.autoSyncInterval,
                                onClick = {
                                    dismiss()
                                    onPreferencesChange(preferences.copy(autoSyncInterval = interval))
                                },
                            )
                        }
                    }
                    SettingsActionRow(
                        title = "CalDAV account",
                        subtitle = "Server URL, username, and keyring password",
                        shape = groupedRowShape(2, 4),
                        leading = { SettingsRowIcon(Icons.Default.Settings) },
                        onClick = onOpenAccountSettings,
                    )
                    SettingsActionRow(
                        title = "Check sync config",
                        subtitle = "Verify server discovery, credentials, and calendars",
                        enabled = !syncing,
                        shape = groupedRowShape(3, 4),
                        leading = { SettingsRowIcon(Icons.AutoMirrored.Filled.FactCheck) },
                        onClick = onCheckSyncConfig,
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarsSection(
    calendars: List<CalendarItem>,
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onCalendarCreate: (String, Color, String) -> Unit,
    onCalendarUpdate: (String, String, Color, String) -> Unit,
    onCalendarDelete: (String) -> Unit,
    onServerCalendarCreate: (suspend (String, Color, String) -> Unit)?,
    onServerCalendarUpdate: (suspend (String, String, Color, String) -> Unit)?,
    onServerCalendarDelete: (suspend (String) -> Unit)?,
    onOpenBackup: () -> Unit,
    onOpenCalDavSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val localCalendars = calendars.filter { it.isLocal }
    val syncedCalendars = calendars.filterNot { it.isLocal }
    var creatingServer by remember { mutableStateOf(false) }
    var editingServer by remember { mutableStateOf<CalendarItem?>(null) }
    var deletingServer by remember { mutableStateOf<CalendarItem?>(null) }
    var serverBusy by remember { mutableStateOf(false) }
    var serverError by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CalendarGroupsSection(
            groups = preferences.calendarGroups,
            calendars = calendars,
            onSave = { id, name, members ->
                onPreferencesChange(
                    preferences.copy(
                        calendarGroups = preferences.calendarGroups.withGroup(id, name, members),
                    ),
                )
            },
            onDelete = { id ->
                onPreferencesChange(
                    preferences.copy(calendarGroups = preferences.calendarGroups.withoutGroup(id)),
                )
            },
        )
        Text(
            "Turn a calendar off to hide it on this computer. Nothing is deleted, no other device is affected, " +
                "and you can turn it back on here anytime.",
            style = MaterialTheme.typography.bodySmall,
            color = MutedInk,
        )
        LocalCalendarsSection(
            calendars = localCalendars,
            onToggleCalendar = onToggleCalendar,
            onSetCalendarsVisible = onSetCalendarsVisible,
            onCalendarCreate = onCalendarCreate,
            onCalendarUpdate = onCalendarUpdate,
            onCalendarDelete = onCalendarDelete,
        )
        SettingsActionRow(
            title = "Backup & restore",
            subtitle = "Export, import, automatic backup",
            shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
            leading = { SettingsRowIcon(Icons.Outlined.CloudUpload) },
            onClick = onOpenBackup,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionLabel("Synced calendars")
            Text(
                "These come from your CalDAV account. Turning one off only hides it in Kalend; " +
                    "editing or deleting a writable calendar updates it on the server.",
                style = MaterialTheme.typography.bodySmall,
                color = MutedInk,
            )
        }
        if (syncedCalendars.isEmpty()) {
            SettingsActionRow(
                title = "Accounts & CalDAV sync",
                subtitle = "Connect a CalDAV server to sync calendars across devices",
                shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
                leading = { CategoryIcon(Icons.Outlined.Cloud, ChipAccent.Neutral) },
                onClick = onOpenCalDavSettings,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                syncedCalendars.groupBy(CalendarItem::owner).forEach { (owner, items) ->
                    key(owner) {
                        CalendarAccountGroup(
                            owner = owner,
                            items = items,
                            onToggleCalendar = onToggleCalendar,
                            onSetCalendarsVisible = onSetCalendarsVisible,
                            onOpenCalDavSettings = onOpenCalDavSettings,
                            onCreateOnServer =
                                onServerCalendarCreate?.let {
                                    {
                                        serverError = null
                                        creatingServer = true
                                    }
                                },
                            onEditOnServer =
                                onServerCalendarUpdate?.let {
                                    { calendar ->
                                        serverError = null
                                        editingServer = calendar
                                    }
                                },
                        )
                    }
                }
            }
        }
    }

    val activeServerEditor = editingServer
    if (creatingServer || activeServerEditor != null) {
        LocalCalendarEditorDialog(
            calendar = activeServerEditor,
            titleOverride = if (activeServerEditor == null) "New CalDAV calendar" else "Edit CalDAV calendar",
            busy = serverBusy,
            errorText = serverError,
            onDismiss = {
                if (!serverBusy) {
                    creatingServer = false
                    editingServer = null
                    serverError = null
                }
            },
            onSave = { name, color, description ->
                if (!serverBusy) {
                    scope.launch {
                        serverBusy = true
                        serverError = null
                        val result =
                            runCatching {
                                if (activeServerEditor == null) {
                                    onServerCalendarCreate?.invoke(name, color, description)
                                } else {
                                    onServerCalendarUpdate?.invoke(activeServerEditor.id, name, color, description)
                                }
                            }
                        serverBusy = false
                        result
                            .onSuccess {
                                creatingServer = false
                                editingServer = null
                            }.onFailure { failure ->
                                serverError = failure.message ?: "Could not update the calendar on the server."
                            }
                    }
                }
            },
            onDelete =
                if (activeServerEditor != null && onServerCalendarDelete != null) {
                    {
                        if (!serverBusy) {
                            editingServer = null
                            deletingServer = activeServerEditor
                            serverError = null
                        }
                    }
                } else {
                    null
                },
        )
    }

    deletingServer?.let { calendar ->
        AlertDialog(
            onDismissRequest = { if (!serverBusy) deletingServer = null },
            title = { Text("Delete calendar from server?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "\"${calendar.name}\" and all of its events will be permanently deleted from the " +
                            "CalDAV server and from this computer.",
                    )
                    serverError?.let { error ->
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !serverBusy,
                    onClick = {
                        scope.launch {
                            serverBusy = true
                            serverError = null
                            val result = runCatching { onServerCalendarDelete?.invoke(calendar.id) }
                            serverBusy = false
                            result
                                .onSuccess { deletingServer = null }
                                .onFailure { failure ->
                                    serverError = failure.message ?: "Could not delete the calendar on the server."
                                }
                        }
                    },
                ) {
                    Text(if (serverBusy) "Deleting…" else "Delete")
                }
            },
            dismissButton = {
                TextButton(enabled = !serverBusy, onClick = { deletingServer = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun LocalCalendarsSection(
    calendars: List<CalendarItem>,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onCalendarCreate: (String, Color, String) -> Unit,
    onCalendarUpdate: (String, String, Color, String) -> Unit,
    onCalendarDelete: (String) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CalendarItem?>(null) }
    var deleting by remember { mutableStateOf<CalendarItem?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    val anyVisible = calendars.any { it.visible }
    val totalRows = 1 + calendars.size.coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Surface(
                shape = groupedRowShape(0, totalRows),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Your calendars",
                        style = MaterialTheme.typography.titleSmall,
                        color = Ink,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Manage local calendars",
                    )
                }
                CalendulaDropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("New calendar") },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            creating = true
                        },
                    )
                    if (calendars.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text(if (anyVisible) "Hide all" else "Show all") },
                            leadingIcon = {
                                Icon(
                                    if (anyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onSetCalendarsVisible(calendars.map { it.id }, !anyVisible)
                            },
                        )
                    }
                }
            }
        }
        if (calendars.isEmpty()) {
            MorphPressSurface(
                onClick = { creating = true },
                shape = groupedRowShape(1, totalRows),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = CalendulaTokens.ListRowMinHeight)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        "New local calendar",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Ink,
                    )
                }
            }
        } else {
            calendars.forEachIndexed { index, calendar ->
                SettingsCalendarSwitchRow(
                    calendar = calendar,
                    shape = groupedRowShape(index + 1, totalRows),
                    onToggle = { onToggleCalendar(calendar.id) },
                    onEdit = { editing = calendar },
                )
            }
        }
    }

    val activeEditor = editing
    if (creating || activeEditor != null) {
        LocalCalendarEditorDialog(
            calendar = activeEditor,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { name, color, description ->
                if (activeEditor == null) {
                    onCalendarCreate(name, color, description)
                } else {
                    onCalendarUpdate(activeEditor.id, name, color, description)
                }
                creating = false
                editing = null
            },
            onDelete =
                activeEditor?.let { calendar ->
                    {
                        editing = null
                        deleting = calendar
                    }
                },
        )
    }

    deleting?.let { calendar ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete calendar?") },
            text = {
                Text("\"${calendar.name}\" and all of its events will be permanently removed from this device.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCalendarDelete(calendar.id)
                        deleting = null
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
internal fun LocalCalendarEditorDialog(
    calendar: CalendarItem?,
    onDismiss: () -> Unit,
    onSave: (String, Color, String) -> Unit,
    onDelete: (() -> Unit)?,
    titleOverride: String? = null,
    busy: Boolean = false,
    errorText: String? = null,
) {
    var name by remember(calendar?.id) { mutableStateOf(calendar?.name.orEmpty()) }
    var description by remember(calendar?.id) { mutableStateOf(calendar?.description.orEmpty()) }
    var color by remember(calendar?.id) {
        mutableStateOf(calendar?.color ?: CalendulaCalendarPalette.all.first())
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(titleOverride ?: if (calendar == null) "New calendar" else "Edit calendar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                errorText?.let { error ->
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    enabled = !busy,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Color",
                    style = MaterialTheme.typography.labelLarge,
                    color = Ink,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendulaCalendarPalette.all.chunked(6).forEach { rowColors ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowColors.forEach { swatch ->
                                val selected =
                                    (swatch.toArgb() and 0xFFFFFF) == (color.toArgb() and 0xFFFFFF)
                                Box(
                                    modifier =
                                        Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .clickable(enabled = !busy) { color = swatch },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("Add a description") },
                    enabled = !busy,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank(),
                onClick = { onSave(name.trim(), color, description.trim()) },
            ) {
                Text(
                    when {
                        busy -> "Saving…"
                        calendar == null -> "Create"
                        else -> "Save"
                    },
                )
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(enabled = !busy, onClick = onDelete) {
                        Text("Delete")
                    }
                }
                TextButton(enabled = !busy, onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
    )
}

@Composable
private fun CalendarAccountGroup(
    owner: String,
    items: List<CalendarItem>,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onOpenCalDavSettings: () -> Unit,
    onCreateOnServer: (() -> Unit)? = null,
    onEditOnServer: ((CalendarItem) -> Unit)? = null,
) {
    var menuExpanded by remember(owner) { mutableStateOf(false) }
    var collapsed by remember(owner) { mutableStateOf(false) }
    val anyVisible = items.any { it.visible }
    val readOnlyCount = items.count { !it.mutable }
    val summary =
        "${items.size} calendar${if (items.size == 1) "" else "s"}" +
            when {
                readOnlyCount == items.size -> " · read-only"
                readOnlyCount > 0 -> " · $readOnlyCount read-only"
                else -> ""
            }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.fillMaxWidth()) {
            MorphPressSurface(
                onClick = { collapsed = !collapsed },
                shape = groupedRowShape(0, if (collapsed) 1 else items.size + 1),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = CalendulaTokens.ListRowMinHeight)
                            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CategoryIcon(icon = Icons.Outlined.Cloud, accent = ChipAccent.Neutral)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            owner,
                            style = MaterialTheme.typography.titleSmall,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Box(Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Manage $owner calendars",
                    )
                }
                CalendulaDropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(if (anyVisible) "Disable all" else "Enable all") },
                        leadingIcon = {
                            Icon(
                                if (anyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onSetCalendarsVisible(items.map { it.id }, !anyVisible)
                        },
                    )
                    if (onCreateOnServer != null) {
                        DropdownMenuItem(
                            text = { Text("New calendar on server") },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onCreateOnServer()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Manage account") },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Cloud,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onOpenCalDavSettings()
                        },
                    )
                }
            }
        }
        AnimatedVisibility(visible = !collapsed) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items.forEachIndexed { index, calendar ->
                    SettingsCalendarSwitchRow(
                        calendar = calendar,
                        shape = groupedRowShape(index + 1, items.size + 1),
                        onToggle = { onToggleCalendar(calendar.id) },
                        onEdit =
                            if (calendar.mutable && onEditOnServer != null) {
                                { onEditOnServer(calendar) }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCalendarSwitchRow(
    calendar: CalendarItem,
    shape: Shape,
    onToggle: () -> Unit,
    onEdit: (() -> Unit)? = null,
) {
    MorphPressSurface(
        onClick = onToggle,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CalendulaTokens.ListRowMinHeight)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CalendarColorChip(
                color = calendar.color,
                size = CalendulaTokens.CalendarChipSize,
                glyphSize = CalendulaTokens.CalendarGlyphSize,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    calendar.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!calendar.mutable) {
                    Text(
                        "Read-only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                        maxLines = 1,
                    )
                }
            }
            if (!calendar.mutable) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = "Read-only calendar",
                    tint = MutedInk,
                    modifier = Modifier.size(16.dp),
                )
            }
            if (onEdit != null) {
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Default.EditCalendar,
                        contentDescription = "Edit ${calendar.name}",
                    )
                }
            }
            Switch(
                checked = calendar.visible,
                onCheckedChange = { onToggle() },
            )
        }
    }
}

@Composable
internal fun SettingsRowIcon(icon: ImageVector) {
    Icon(
        icon,
        contentDescription = null,
        tint = MutedInk,
        modifier = Modifier.size(24.dp),
    )
}

@Composable
private fun SettingsDropdownRow(
    title: String,
    subtitle: String? = null,
    selectedLabel: String,
    shape: Shape,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    menuContent: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    MorphPressSurface(
        onClick = { if (enabled) expanded = true },
        enabled = enabled,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(
                        min = CalendulaTokens.ListRowMinHeight,
                    ).padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp)
                    .alpha(if (enabled) 1f else 0.5f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Ink,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedInk,
                        maxLines = if (enabled) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (enabled) {
                Box {
                    FilledTonalButton(
                        onClick = { expanded = true },
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.widthIn(max = 154.dp).height(40.dp),
                    ) {
                        Text(
                            selectedLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    CalendulaDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                    ) {
                        menuContent { expanded = false }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDropdownItem(
    label: String,
    selected: Boolean,
    summary: String? = null,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.pickerOption)
                if (!summary.isNullOrBlank()) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                    )
                }
            }
        },
        trailingIcon =
            if (selected) {
                {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                null
            },
        onClick = onClick,
    )
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        enabled = enabled,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CalendulaTokens.ListRowMinHeight)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 11.dp)
                    .alpha(if (enabled) 1f else 0.5f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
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
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
            )
        }
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    subtitle: String? = null,
    shape: Shape,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    MorphPressSurface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = CalendulaTokens.ListRowMinHeight)
                    .padding(horizontal = CalendulaTokens.GroupedInset, vertical = 12.dp)
                    .alpha(if (enabled) 1f else 0.5f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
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
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MutedInk,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

internal fun formatDurationLabel(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    val hoursPart = if (hours == 1) "1 hour" else "$hours hours"
    val minutesPart = if (rest == 1) "1 minute" else "$rest minutes"
    return when {
        hours == 0 -> minutesPart
        rest == 0 -> hoursPart
        else -> "$hoursPart $minutesPart"
    }
}
