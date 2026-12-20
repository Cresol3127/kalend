package de.cresol.calendula

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.domain.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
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
        subtitle = "Theme, colours, GTK palette",
        icon = Icons.Default.Palette,
        accent = ChipAccent.Secondary,
    ),
    VIEWS(
        title = "Views",
        subtitle = "Default view, week start, clock and agenda",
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
        subtitle = "CalDAV sync, reminders and Quickshell",
        icon = Icons.Default.Notifications,
        accent = ChipAccent.Primary,
    ),
    CALENDARS(
        title = "Calendars",
        subtitle = "Manage synced calendars and visibility",
        icon = Icons.Default.CalendarMonth,
        accent = ChipAccent.Tertiary,
    ),
    OPEN_SOURCE_LICENSES(
        title = "Open source licenses",
        subtitle = "The projects Calendula Desktop is built on",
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
    writableCalendarId: String?,
    onExportBackup: suspend () -> String?,
    onImportBackup: suspend (List<CalendarEvent>, String) -> BackupRestoreResult,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialSection: SettingsSection? = null,
) {
    var selectedSection by remember(initialSection) { mutableStateOf<SettingsSection?>(initialSection) }
    var showAgendaRangePicker by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    val slideSpec = rememberCalendarSlideSpec()
    val fadeSpec = rememberCalendarFadeSpec()

    if (showBackup) {
        BackupScreen(
            writableCalendars = calendars.filter { it.mutable },
            defaultTargetCalendarId = writableCalendarId,
            preferences = preferences,
            onPreferencesChange = onPreferencesChange,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            onBack = { showBackup = false },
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
                description = "Default span shown when you open Agenda.",
                selected = preferences.agendaRange,
                weekStart = preferences.weekStartDay(),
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
                            onOpenBackup = { showBackup = true },
                            onOpenAgendaRangePicker = { showAgendaRangePicker = true },
                        )
                    } else {
                        val activeSection = selectedSection ?: SettingsSection.APPEARANCE
                        Column(Modifier.fillMaxSize()) {
                            SettingsBackArrowRow(onClose = onClose)
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                WideSettingsLayout(
                                    activeSection = activeSection,
                                    onSelectSection = { selectedSection = it },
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
                                    onOpenBackup = { showBackup = true },
                                    onOpenAgendaRangePicker = { showAgendaRangePicker = true },
                                )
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
private fun WideSettingsLayout(
    activeSection: SettingsSection,
    onSelectSection: (SettingsSection) -> Unit,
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
    onOpenBackup: () -> Unit,
    onOpenAgendaRangePicker: () -> Unit,
) {
    val effectsSpec = rememberCalendarFadeSpec()
    val slideSpec = rememberCalendarSlideSpec()
    val railScrollState = rememberScrollState()
    val detailScrollState = rememberScrollState()

    LaunchedEffect(activeSection) {
        detailScrollState.scrollTo(0)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier =
                Modifier
                    .widthIn(max = 1080.dp)
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Box(Modifier.width(304.dp).fillMaxHeight()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(railScrollState)
                            .padding(top = 4.dp, bottom = 24.dp, end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    SettingsCollapsingTitle(
                        title = "Settings",
                        scrollState = railScrollState,
                    )
                    SettingsHubContent(
                        selectedSection = activeSection,
                        onSelectSection = onSelectSection,
                        onOpenBackup = onOpenBackup,
                    )
                }
                CalendulaVerticalScrollbar(
                    adapter = rememberScrollbarAdapter(railScrollState),
                    modifier =
                        Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 2.dp, top = 4.dp, bottom = 4.dp),
                )
            }

            Box(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxHeight()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(detailScrollState)
                            .padding(top = 4.dp, bottom = 24.dp, end = 10.dp),
                ) {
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
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                onOpenBackup = onOpenBackup,
                                onOpenAgendaRangePicker = onOpenAgendaRangePicker,
                            )
                        }
                    }
                }
                CalendulaVerticalScrollbar(
                    adapter = rememberScrollbarAdapter(detailScrollState),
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
    onOpenBackup: () -> Unit,
    onOpenAgendaRangePicker: () -> Unit,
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
                    onOpenBackup = onOpenBackup,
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
                    onOpenBackup = onOpenBackup,
                    onOpenAgendaRangePicker = onOpenAgendaRangePicker,
                )
            }
        }
    }
}

@Composable
private fun SettingsHubContent(
    selectedSection: SettingsSection?,
    onSelectSection: (SettingsSection) -> Unit,
    onOpenBackup: () -> Unit,
) {
    val language =
        remember {
            Locale.getDefault().displayName.replaceFirstChar { it.titlecase(Locale.getDefault()) }
        }
    val version =
        remember {
            CalendarView::class.java.`package`?.implementationVersion ?: "0.1.0-dev"
        }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SettingsAppCard(shape = groupedRowShape(0, 2))
            SettingsHubRow(
                title = "Support development",
                subtitle = "Links will appear once the desktop repository is public.",
                icon = Icons.Default.Favorite,
                accent = ChipAccent.Primary,
                shape = groupedRowShape(1, 2),
                enabled = false,
                onClick = null,
            )
        }

        SettingsHubGroup(label = "Look & behaviour") {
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
                shape = groupedRowShape(0, 2),
                onClick = { onSelectSection(SettingsSection.CALENDARS) },
            )
            SettingsHubRow(
                title = "Backup & restore",
                subtitle = "Export, import, automatic backup",
                icon = Icons.Outlined.CloudUpload,
                accent = ChipAccent.Secondary,
                shape = groupedRowShape(1, 2),
                onClick = onOpenBackup,
            )
        }

        SettingsHubGroup(label = "App") {
            SettingsHubRow(
                title = "App language",
                subtitle = "English interface · system locale: $language",
                icon = Icons.Default.Language,
                accent = ChipAccent.Tertiary,
                shape = groupedRowShape(0, 2),
                onClick = null,
            )
            SettingsHubRow(
                title = "Report a problem",
                subtitle = "Issue tracker will be linked once the desktop repository is public.",
                icon = Icons.Default.BugReport,
                accent = ChipAccent.Neutral,
                shape = groupedRowShape(1, 2),
                enabled = false,
                onClick = null,
            )
        }

        SettingsHubGroup(label = "About") {
            SettingsHubRow(
                title = "Source",
                subtitle = "Desktop source repository is not published yet.",
                icon = Icons.Default.Code,
                accent = ChipAccent.Neutral,
                shape = groupedRowShape(0, 4),
                enabled = false,
                onClick = null,
            )
            SettingsHubRow(
                title = "License",
                subtitle = "Published together with the desktop repository.",
                icon = Icons.Default.Gavel,
                accent = ChipAccent.Neutral,
                shape = groupedRowShape(1, 4),
                enabled = false,
                onClick = null,
            )
            SettingsHubSectionRow(
                section = SettingsSection.OPEN_SOURCE_LICENSES,
                selected = selectedSection == SettingsSection.OPEN_SOURCE_LICENSES,
                shape = groupedRowShape(2, 4),
                onClick = { onSelectSection(SettingsSection.OPEN_SOURCE_LICENSES) },
            )
            SettingsHubRow(
                title = "Privacy policy",
                subtitle = "Published together with the desktop repository.",
                icon = Icons.Default.Security,
                accent = ChipAccent.Neutral,
                shape = groupedRowShape(3, 4),
                enabled = false,
                onClick = null,
            )
        }

        Text(
            "Version $version",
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
                            .getResourceAsStream("calendula.png")
                            ?.use { ImageIO.read(it) }
                            ?.toComposeImageBitmap()
                            ?.let(::BitmapPainter)
                    }.getOrNull()
                }
        }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF5C6B7A)),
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
                    "Calendula Desktop",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    color = Ink,
                )
                Text(
                    "Cresol",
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
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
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
    onClick: (() -> Unit)? = null,
) {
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
            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
        } else {
            MutedInk
        }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .alpha(if (enabled) 1f else 0.5f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CategoryIcon(icon = icon, accent = accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (onClick != null && enabled) {
        MorphPressSurface(
            onClick = onClick,
            shape = shape,
            containerColor = containerColor,
            pressedContainerColor =
                if (selected) {
                    containerColor
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
            modifier = Modifier.fillMaxWidth(),
        ) {
            rowContent()
        }
    } else {
        Surface(
            shape = shape,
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
) {
    val scheme = MaterialTheme.colorScheme
    val (background, iconColor) =
        when (accent) {
            ChipAccent.Neutral -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
            ChipAccent.Primary -> scheme.primaryContainer to scheme.onPrimaryContainer
            ChipAccent.Secondary -> scheme.secondaryContainer to scheme.onSecondaryContainer
            ChipAccent.Tertiary -> scheme.tertiaryContainer to scheme.onTertiaryContainer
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
    onOpenBackup: () -> Unit,
    onOpenAgendaRangePicker: () -> Unit,
) {
    when (section) {
        SettingsSection.APPEARANCE ->
            AppearanceSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
            )

        SettingsSection.VIEWS ->
            ViewsSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                onOpenAgendaRangePicker = onOpenAgendaRangePicker,
            )

        SettingsSection.EVENT_FORM ->
            EventFormSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                calendars = calendars,
            )

        SettingsSection.SYNC_AND_NOTIFICATIONS ->
            SyncAndNotificationsSection(
                preferences = preferences,
                onPreferencesChange = onPreferencesChange,
                connectionStatus = connectionStatus,
                syncing = syncing,
                onSync = onSync,
                onOpenAccountSettings = onOpenAccountSettings,
                onCheckSyncConfig = onCheckSyncConfig,
            )

        SettingsSection.CALENDARS ->
            CalendarsSection(
                calendars = calendars,
                onToggleCalendar = onToggleCalendar,
                onSetCalendarsVisible = onSetCalendarsVisible,
                onOpenAccountSettings = onOpenAccountSettings,
                onOpenBackup = onOpenBackup,
            )

        SettingsSection.OPEN_SOURCE_LICENSES -> OpenSourceLicensesSection()
    }
}

@Composable
private fun AppearanceSection(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
) {
    val systemModeSelected = preferences.appearanceMode == AppearanceMode.SYSTEM

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("Theme & colour")
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SettingsDropdownRow(
                title = "Theme mode",
                subtitle = "System (GTK) reads the GTK palette from your desktop.",
                selectedLabel = preferences.appearanceMode.label,
                shape = groupedRowShape(0, 2),
                leading = { SettingsRowIcon(Icons.Default.DarkMode) },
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
            SettingsSwitchRow(
                title = "Use GTK theme colors",
                subtitle =
                    if (systemModeSelected) {
                        "Reads the GTK palette when Theme mode is set to System (GTK)."
                    } else {
                        "Available when Theme mode is set to System (GTK)."
                    },
                checked = preferences.followGtkPalette,
                enabled = systemModeSelected,
                shape = groupedRowShape(1, 2),
                leading = { SettingsRowIcon(Icons.Default.ColorLens) },
                onCheckedChange = { enabled ->
                    onPreferencesChange(preferences.copy(followGtkPalette = enabled))
                },
            )
        }
        SettingsSwitchRow(
            title = "Harmonise calendar colours",
            subtitle = "Blend event colours gently with the active theme",
            checked = preferences.harmoniseCalendarColors,
            shape = groupedRowShape(0, 1),
            leading = { SettingsRowIcon(Icons.Default.ColorLens) },
            onCheckedChange = { enabled ->
                onPreferencesChange(preferences.copy(harmoniseCalendarColors = enabled))
            },
        )
    }
}

@Composable
private fun ViewsSection(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    onOpenAgendaRangePicker: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Calendar views")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsDropdownRow(
                    title = "Default view",
                    subtitle = "View opened when Calendula Desktop launches",
                    selectedLabel = preferences.defaultView.label(preferences.multiDayViewDays),
                    shape = groupedRowShape(0, 3),
                    leading = { SettingsRowIcon(Icons.Default.CalendarViewWeek) },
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
                    subtitle = "First column shown in Week and Month views",
                    selectedLabel = preferences.weekStart.label,
                    shape = groupedRowShape(1, 3),
                    leading = { SettingsRowIcon(Icons.Default.DateRange) },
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
                    subtitle = "Clock format across timelines and details",
                    selectedLabel = preferences.timeFormat.label,
                    shape = groupedRowShape(2, 3),
                    leading = { SettingsRowIcon(Icons.Default.Schedule) },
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
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Month view")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsDropdownRow(
                    title = "Month view style",
                    subtitle = "Full-page grid or grid with a day panel",
                    selectedLabel = preferences.monthViewStyle.label,
                    shape = groupedRowShape(0, 3),
                    leading = { SettingsRowIcon(Icons.Default.CalendarMonth) },
                ) { dismiss ->
                    MonthViewStyle.entries.forEach { style ->
                        SettingsDropdownItem(
                            label = style.label,
                            selected = style == preferences.monthViewStyle,
                            onClick = {
                                dismiss()
                                onPreferencesChange(preferences.copy(monthViewStyle = style))
                            },
                        )
                    }
                }
                SettingsSwitchRow(
                    title = "Week numbers",
                    subtitle = "Show calendar-week numbers beside the month grid",
                    checked = preferences.showWeekNumbers,
                    shape = groupedRowShape(1, 3),
                    leading = { SettingsRowIcon(Icons.Default.DateRange) },
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(showWeekNumbers = enabled))
                    },
                )
                SettingsSwitchRow(
                    title = "Start times",
                    subtitle = "Show event start times in month cells when they fit",
                    checked = preferences.showMonthStartTimes,
                    shape = groupedRowShape(2, 3),
                    leading = { SettingsRowIcon(Icons.Default.Schedule) },
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(showMonthStartTimes = enabled))
                    },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Week & day")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsDropdownRow(
                    title = "Days shown",
                    subtitle = "Number of days shown side by side",
                    selectedLabel = "${preferences.multiDayViewDays} days",
                    shape = groupedRowShape(0, 3),
                    leading = { SettingsRowIcon(Icons.Default.DateRange) },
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
                    subtitle = "Scale the week and day timelines",
                    selectedLabel = preferences.timelineScale.label,
                    shape = groupedRowShape(1, 3),
                    leading = { SettingsRowIcon(Icons.Default.Schedule) },
                ) { dismiss ->
                    TimelineScale.entries.forEach { scale ->
                        SettingsDropdownItem(
                            label = scale.label,
                            selected = scale == preferences.timelineScale,
                            onClick = {
                                dismiss()
                                onPreferencesChange(preferences.copy(timelineScale = scale))
                            },
                        )
                    }
                }
                SettingsSwitchRow(
                    title = "Hour grid",
                    subtitle = "Draw a subtle line at each hour",
                    checked = preferences.showHourGrid,
                    shape = groupedRowShape(2, 3),
                    leading = { SettingsRowIcon(Icons.Default.CalendarViewWeek) },
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(showHourGrid = enabled))
                    },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Events & agenda")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsSwitchRow(
                    title = "Tapping an event opens the editor",
                    subtitle = "Turn off to open event details first",
                    checked = preferences.tapOpensEditor,
                    shape = groupedRowShape(0, 5),
                    leading = { SettingsRowIcon(Icons.Default.EditCalendar) },
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(tapOpensEditor = enabled))
                    },
                )
                SettingsSwitchRow(
                    title = "Dim completed events",
                    subtitle = "Fade events that have already ended in Month, Week, and Day views",
                    checked = preferences.dimCompletedEvents,
                    shape = groupedRowShape(1, 5),
                    leading = { SettingsRowIcon(Icons.Default.CalendarMonth) },
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(dimCompletedEvents = enabled))
                    },
                )
                SettingsDropdownRow(
                    title = "Past events",
                    subtitle = "How Agenda displays events that have already ended",
                    selectedLabel = preferences.pastEventDisplay.label,
                    shape = groupedRowShape(2, 5),
                    leading = { SettingsRowIcon(Icons.Default.ViewAgenda) },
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
                    title = "Drag to reschedule",
                    subtitle =
                        "Hold and drag timed events in Day, " +
                            "${CalendarView.MULTI_DAY.label(preferences.multiDayViewDays).lowercase()}, and Week views",
                    checked = preferences.dragToReschedule,
                    shape = groupedRowShape(3, 5),
                    leading = { SettingsRowIcon(Icons.Default.DragIndicator) },
                    onCheckedChange = { enabled ->
                        onPreferencesChange(preferences.copy(dragToReschedule = enabled))
                    },
                )
                SettingsActionRow(
                    title = "Agenda range",
                    subtitle = preferences.agendaRange.label(),
                    shape = groupedRowShape(4, 5),
                    leading = { SettingsRowIcon(Icons.Default.ViewAgenda) },
                    onClick = onOpenAgendaRangePicker,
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

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("New event defaults")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsDropdownRow(
                    title = "Default event duration",
                    subtitle = "Initial length for new timed events",
                    selectedLabel = formatDurationLabel(preferences.defaultEventDurationMinutes),
                    shape = groupedRowShape(0, 2),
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
                SettingsDropdownRow(
                    title = "Default calendar",
                    subtitle = "Calendar pre-selected when creating events",
                    selectedLabel = selectedCalendar?.name ?: "Automatic",
                    shape = groupedRowShape(1, 2),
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
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Fields shown by default")
            Text(
                "Choose optional fields to open automatically on new events. Their values remain editable.",
                style = MaterialTheme.typography.bodySmall,
                color = MutedInk,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MoreFieldKind.entries.forEachIndexed { index, field ->
                    SettingsSwitchRow(
                        title = field.title,
                        checked = field in preferences.defaultFormFields,
                        shape = groupedRowShape(index, MoreFieldKind.entries.size),
                        leading = { SettingsRowIcon(field.icon) },
                        onCheckedChange = { enabled ->
                            val fields =
                                if (enabled) {
                                    preferences.defaultFormFields + field
                                } else {
                                    preferences.defaultFormFields - field
                                }
                            onPreferencesChange(preferences.copy(defaultFormFields = fields))
                        },
                    )
                }
            }
            SettingsSwitchRow(
                title = "Focus the title field",
                subtitle = "Place the cursor in the title when creating an event",
                checked = preferences.autofocusEventTitle,
                shape = groupedRowShape(0, 1),
                leading = { SettingsRowIcon(Icons.Default.EditCalendar) },
                onCheckedChange = { enabled ->
                    onPreferencesChange(preferences.copy(autofocusEventTitle = enabled))
                },
            )
        }
    }
}

@Composable
private fun SyncAndNotificationsSection(
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    connectionStatus: String,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpenAccountSettings: () -> Unit,
    onCheckSyncConfig: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("CalDAV sync")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Surface(
                    shape = groupedRowShape(0, 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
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
                                style = MaterialTheme.typography.titleMedium,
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
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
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
                    subtitle = "How often Calendula Desktop syncs in the background",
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

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Notifications")
            SettingsSwitchRow(
                title = "Notify Quickshell after sync",
                subtitle = "Emit a calendar-changed notification when events sync",
                checked = preferences.notifyQuickshell,
                shape = groupedRowShape(0, 1),
                leading = { SettingsRowIcon(Icons.Default.Notifications) },
                onCheckedChange = { enabled ->
                    onPreferencesChange(preferences.copy(notifyQuickshell = enabled))
                },
            )
        }
    }
}

@Composable
private fun CalendarsSection(
    calendars: List<CalendarItem>,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onOpenAccountSettings: () -> Unit,
    onOpenBackup: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "Turn a calendar off to hide it on this device — its events disappear from the app and it stops reminding you. Nothing is deleted, no other device is affected, and you can turn it back on here anytime.",
            style = MaterialTheme.typography.bodyMedium,
            color = MutedInk,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (calendars.isEmpty()) {
            GroupedCard {
                Text(
                    "No calendars loaded yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedInk,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionLabel("Synced calendars")
                    Text(
                        "These come from accounts on your device. Turning one off only hides it in Calendula Desktop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                calendars.groupBy(CalendarItem::owner).forEach { (owner, items) ->
                    key(owner) {
                        CalendarAccountGroup(
                            owner = owner,
                            items = items,
                            onToggleCalendar = onToggleCalendar,
                            onSetCalendarsVisible = onSetCalendarsVisible,
                            onOpenAccountSettings = onOpenAccountSettings,
                        )
                    }
                }
                if (calendars.any { !it.mutable }) {
                    Text(
                        "Calendars with a lock icon are read-only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
        SettingsActionRow(
            title = "Backup & restore",
            subtitle = "Export, import, automatic backup",
            shape = RoundedCornerShape(CalendulaTokens.GroupedCorner),
            leading = { CategoryIcon(Icons.Outlined.Cloud, ChipAccent.Neutral) },
            onClick = onOpenBackup,
        )
    }
}

@Composable
private fun CalendarAccountGroup(
    owner: String,
    items: List<CalendarItem>,
    onToggleCalendar: (String) -> Unit,
    onSetCalendarsVisible: (Collection<String>, Boolean) -> Unit,
    onOpenAccountSettings: () -> Unit,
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
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CategoryIcon(icon = Icons.Outlined.Cloud, accent = ChipAccent.Neutral)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "$owner · CalDAV",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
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
                    DropdownMenuItem(
                        text = { Text("CalDAV account settings") },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Cloud,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onOpenAccountSettings()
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
) {
    MorphPressSurface(
        onClick = onToggle,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CalendarColorChip(
                color = calendar.color,
                size = CalendulaTokens.CalendarChipSize,
                glyphSize = CalendulaTokens.CalendarGlyphSize,
            )
            Text(
                calendar.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Normal,
                color = MutedInk,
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
            Switch(
                checked = calendar.visible,
                onCheckedChange = { onToggle() },
            )
        }
    }
}

@Composable
private fun SettingsRowIcon(icon: ImageVector) {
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
    leading: (@Composable () -> Unit)? = null,
    menuContent: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    MorphPressSurface(
        onClick = { expanded = true },
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (leading != null) {
                leading()
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                    )
                }
            }
            Box {
                FilledTonalButton(
                    onClick = { expanded = true },
                    shape = RoundedCornerShape(16.dp),
                    colors =
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = Ink,
                        ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp),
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

@Composable
private fun SettingsDropdownItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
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
private fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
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
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedInk,
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun SettingsActionRow(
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
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        pressedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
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
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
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

private fun formatDurationLabel(minutes: Int): String {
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
