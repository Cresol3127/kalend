package de.cresol.calendula

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarViewDay
import androidx.compose.material.icons.filled.CalendarViewMonth
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path
import java.time.DayOfWeek
import javax.imageio.ImageIO

private val OnboardingMaxWidth = 560.dp
private val PreviewHeight = 280.dp
private val BrandBackground = Color(0xFF5C6B7A)

/** The first-launch wizard, mirroring the portable steps Calendula for Android ships. */
@Composable
internal fun OnboardingScreen(
    plan: OnboardingPlan,
    preferences: CalendulaPreferences,
    onPreferencesChange: (CalendulaPreferences) -> Unit,
    onCreateCalendar: (String, Color, String, (Boolean) -> Unit) -> Unit,
    onOpenCalDavSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val step = plan.current ?: return

    fun mark(answered: OnboardingStep) {
        onPreferencesChange(
            preferences.copy(onboardingAnswers = preferences.onboardingAnswers + answered),
        )
    }

    fun back() {
        val previous = plan.previous ?: return
        if (previous != OnboardingStep.DONE) {
            onPreferencesChange(
                preferences.copy(onboardingAnswers = preferences.onboardingAnswers - previous),
            )
        }
    }

    val weekStart = preferences.weekStartDay(LocalFormatLocale.current)

    Surface(
        modifier =
            modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                },
        color = MaterialTheme.colorScheme.background,
    ) {
        when (step) {
            OnboardingStep.CALENDARS ->
                CalendarsStep(
                    plan = plan,
                    onBack = ::back,
                    onCreateCalendar = onCreateCalendar,
                    onOpenCalDavSettings = onOpenCalDavSettings,
                    onSkip = { mark(OnboardingStep.CALENDARS) },
                    onContinue = { mark(OnboardingStep.CALENDARS) },
                )

            OnboardingStep.REMINDERS ->
                RemindersStep(
                    plan = plan,
                    onBack = ::back,
                    onEnable = {
                        onPreferencesChange(
                            preferences.copy(
                                remindersEnabled = true,
                                onboardingAnswers = preferences.onboardingAnswers + OnboardingStep.REMINDERS,
                            ),
                        )
                    },
                    onSkip = {
                        onPreferencesChange(
                            preferences.copy(
                                remindersEnabled = false,
                                onboardingAnswers = preferences.onboardingAnswers + OnboardingStep.REMINDERS,
                            ),
                        )
                    },
                )

            OnboardingStep.BACKUP ->
                BackupStep(
                    plan = plan,
                    onBack = ::back,
                    onEnable = { path ->
                        onPreferencesChange(
                            preferences.copy(
                                autoBackupEnabled = true,
                                autoBackupFolder = path.toAbsolutePath().toString(),
                                onboardingAnswers = preferences.onboardingAnswers + OnboardingStep.BACKUP,
                            ),
                        )
                    },
                    onSkip = { mark(OnboardingStep.BACKUP) },
                )

            OnboardingStep.VIEW ->
                ViewStep(
                    plan = plan,
                    preferences = preferences,
                    weekStart = weekStart,
                    onBack = ::back,
                    onSelect = { view -> onPreferencesChange(preferences.copy(defaultView = view)) },
                    onContinue = { mark(OnboardingStep.VIEW) },
                )

            OnboardingStep.MONTH_STYLE ->
                MonthStyleStep(
                    plan = plan,
                    preferences = preferences,
                    weekStart = weekStart,
                    onBack = ::back,
                    onSelect = { style -> onPreferencesChange(preferences.copy(monthViewStyle = style)) },
                    onContinue = { mark(OnboardingStep.MONTH_STYLE) },
                )

            OnboardingStep.DONE ->
                DoneStep(
                    plan = plan,
                    onBack = ::back,
                    onOpenCalendar = {
                        onPreferencesChange(preferences.copy(onboardingDoneShown = true))
                    },
                )
        }
    }
}

@Composable
private fun OnboardingScaffold(
    plan: OnboardingPlan,
    onBack: () -> Unit,
    hero: @Composable () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    topSpacing: Dp = 48.dp,
    headline: String? = null,
    supporting: String? = null,
    body: @Composable ColumnScope.() -> Unit = {},
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.fillMaxHeight().widthIn(max = OnboardingMaxWidth).fillMaxWidth(),
        ) {
            if (plan.showsProgress || plan.canGoBack) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (plan.canGoBack) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        }
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (plan.showsProgress) {
                            OnboardingProgress(
                                step = plan.index,
                                total = plan.total,
                                label = "Step ${plan.index} of ${plan.total}",
                            )
                        }
                    }
                    Spacer(Modifier.size(48.dp))
                }
            }
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(topSpacing))
                hero()
                Spacer(Modifier.height(32.dp))
                if (headline != null) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                    )
                }
                if (headline != null && supporting != null) {
                    Spacer(Modifier.height(12.dp))
                }
                if (supporting != null) {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                body()
                Spacer(Modifier.height(24.dp))
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = actions,
            )
        }
    }
}

@Composable
private fun OnboardingProgress(
    step: Int,
    total: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(total) { index ->
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(
                                if (index < step) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                            ),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BenefitRow(
    icon: ImageVector,
    title: String,
    body: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SkipButton(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text)
    }
}

@Composable
private fun IconHero(icon: ImageVector) {
    Box(
        modifier =
            Modifier
                .size(128.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(56.dp),
        )
    }
}

@Composable
private fun BrandHero(done: Boolean = false) {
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
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier
                    .size(128.dp)
                    .clip(RoundedCornerShape(34.dp))
                    .background(BrandBackground),
            contentAlignment = Alignment.Center,
        ) {
            val painter = iconPainter
            if (painter != null) {
                Image(
                    painter = painter,
                    contentDescription = "Calendula",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = "Calendula",
                    tint = Color(0xFFFAF6F0),
                    modifier = Modifier.size(56.dp),
                )
            }
        }
        if (done) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(start = 84.dp, top = 84.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun PickableRow(
    title: String,
    checked: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leading?.invoke()
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (checked) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun CalendarsStep(
    plan: OnboardingPlan,
    onBack: () -> Unit,
    onCreateCalendar: (String, Color, String, (Boolean) -> Unit) -> Unit,
    onOpenCalDavSettings: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var createdName by remember { mutableStateOf<String?>(null) }

    val created = createdName
    if (created != null) {
        OnboardingScaffold(
            plan = plan,
            onBack = onBack,
            hero = { IconHero(Icons.Filled.CheckCircle) },
            headline = "“$created” is ready",
            supporting =
                "It lives on this computer and new events go into it unless you pick another calendar.",
            actions = {
                PrimaryButton(text = "Continue", onClick = onContinue)
            },
        ) {
            Spacer(Modifier.height(32.dp))
            BenefitRow(
                icon = Icons.Filled.Settings,
                title = "Room for more",
                body = "Settings → Calendars makes as many as you need, and renames or recolours the ones you have.",
            )
        }
        return
    }

    OnboardingScaffold(
        plan = plan,
        onBack = onBack,
        hero = { IconHero(Icons.Filled.CalendarMonth) },
        headline = "Somewhere to put your events",
        supporting =
            "There is no calendar on this computer yet. Calendula keeps events in a calendar on " +
                "this computer or one you sync, and it needs at least one.",
        actions = {
            PrimaryButton(
                text = "Create a calendar on this computer",
                onClick = {
                    failed = false
                    creating = true
                },
                enabled = !submitting,
            )
            SecondaryButton(
                text = "Sync with a CalDAV server",
                onClick = onOpenCalDavSettings,
                enabled = !submitting,
            )
            SkipButton(text = "Not now", onClick = onSkip)
        },
    ) {
        if (failed) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Couldn't create the calendar. Check that Calendula can write to its data folder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(32.dp))
        BenefitRow(
            icon = Icons.Filled.CalendarMonth,
            title = "Stays on this computer",
            body = "A calendar on this computer syncs nowhere, so back it up if the events matter.",
        )
        Spacer(Modifier.height(16.dp))
        BenefitRow(
            icon = Icons.Filled.Cloud,
            title = "Or sync from an account",
            body = "Calendula shows what your CalDAV account already syncs, once you add it in Settings.",
        )
    }

    if (creating) {
        LocalCalendarEditorDialog(
            calendar = null,
            onDismiss = { if (!submitting) creating = false },
            onSave = { name, color, description ->
                if (!submitting) {
                    submitting = true
                    failed = false
                    onCreateCalendar(name, color, description) { ok ->
                        submitting = false
                        if (ok) {
                            creating = false
                            createdName = name
                        } else {
                            failed = true
                        }
                    }
                }
            },
            onDelete = null,
        )
    }
}

@Composable
private fun RemindersStep(
    plan: OnboardingPlan,
    onBack: () -> Unit,
    onEnable: () -> Unit,
    onSkip: () -> Unit,
) {
    OnboardingScaffold(
        plan = plan,
        onBack = onBack,
        hero = { IconHero(Icons.Filled.Notifications) },
        headline = "Never miss an event",
        supporting =
            "Calendula reminds you itself — with desktop notifications and a reminder list — so you " +
                "don't have to remember to check.",
        actions = {
            PrimaryButton(text = "Turn on reminders", onClick = onEnable)
            SkipButton(text = "Not now", onClick = onSkip)
        },
    ) {
        Spacer(Modifier.height(32.dp))
        BenefitRow(
            icon = Icons.Filled.Notifications,
            title = "Reminders, delivered",
            body = "Every reminder on your events arrives as a notification, right on time.",
        )
        Spacer(Modifier.height(16.dp))
        BenefitRow(
            icon = Icons.Filled.ContentCopy,
            title = "Using a second calendar app?",
            body = "If another app also posts reminders, you'll see them twice — turn them off there or here.",
        )
    }
}

@Composable
private fun BackupStep(
    plan: OnboardingPlan,
    onBack: () -> Unit,
    onEnable: (Path) -> Unit,
    onSkip: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    OnboardingScaffold(
        plan = plan,
        onBack = onBack,
        hero = { IconHero(Icons.Filled.CloudOff) },
        headline = "Your events live only here",
        supporting =
            "Nothing on this computer syncs to an account, so losing it would lose your calendar. " +
                "Calendula can write a backup for you.",
        actions = {
            PrimaryButton(
                text = if (busy) "Choosing folder…" else "Choose folder and back up",
                enabled = !busy,
                onClick = {
                    if (busy) return@PrimaryButton
                    scope.launch {
                        busy = true
                        error = null
                        val chosen =
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    XdgFilePortal.chooseFolder(
                                        title = "Choose backup folder",
                                        initialDirectory =
                                            Path.of(System.getProperty("user.home")),
                                    )
                                }
                            }
                        busy = false
                        chosen
                            .onSuccess { path -> if (path != null) onEnable(path) }
                            .onFailure { failure ->
                                error = failure.message?.take(120) ?: "Couldn't choose that folder."
                            }
                    }
                },
            )
            SkipButton(text = "Not now", onClick = onSkip)
        },
    ) {
        error?.let { message ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(32.dp))
        BenefitRow(
            icon = Icons.Filled.FolderOpen,
            title = "A folder you choose",
            body = "Backups are plain .ics files — put them somewhere that syncs, or on a removable drive.",
        )
        Spacer(Modifier.height(16.dp))
        BenefitRow(
            icon = Icons.Filled.Schedule,
            title = "Once a day, by itself",
            body = "Calendula exports your local calendars in the background. Change how often in Settings.",
        )
    }
}

@Composable
private fun ViewStep(
    plan: OnboardingPlan,
    preferences: CalendulaPreferences,
    weekStart: DayOfWeek,
    onBack: () -> Unit,
    onSelect: (CalendarView) -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingScaffold(
        plan = plan,
        onBack = onBack,
        topSpacing = 8.dp,
        hero = {
            Text(
                text = "What should open first?",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        actions = {
            PrimaryButton(text = "Continue", onClick = onContinue)
        },
    ) {
        Spacer(Modifier.height(8.dp))
        ViewPreview(
            view = preferences.defaultView,
            preferences = preferences,
            weekStart = weekStart,
        )
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CalendarView.entries.forEachIndexed { index, view ->
                PickableRow(
                    title = view.label(preferences.multiDayViewDays),
                    checked = view == preferences.defaultView,
                    shape = groupedRowShape(index, CalendarView.entries.size),
                    leading = {
                        Icon(
                            imageVector = view.onboardingIcon(),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    onClick = { onSelect(view) },
                )
            }
        }
    }
}

@Composable
private fun MonthStyleStep(
    plan: OnboardingPlan,
    preferences: CalendulaPreferences,
    weekStart: DayOfWeek,
    onBack: () -> Unit,
    onSelect: (MonthViewStyle) -> Unit,
    onContinue: () -> Unit,
) {
    OnboardingScaffold(
        plan = plan,
        onBack = onBack,
        topSpacing = 8.dp,
        hero = {
            Text(
                text = "How should Month look?",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        actions = {
            PrimaryButton(text = "Continue", onClick = onContinue)
        },
    ) {
        Spacer(Modifier.height(8.dp))
        MonthStylePreview(
            style = preferences.monthViewStyle,
            weekStart = weekStart,
            showStartTimes = preferences.showMonthStartTimes,
            height = PreviewHeight,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = preferences.monthViewStyle.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            MonthViewStyle.entries.forEachIndexed { index, style ->
                PickableRow(
                    title = style.label,
                    checked = style == preferences.monthViewStyle,
                    shape = groupedRowShape(index, MonthViewStyle.entries.size),
                    onClick = { onSelect(style) },
                )
            }
        }
    }
}

@Composable
private fun DoneStep(
    plan: OnboardingPlan,
    onBack: () -> Unit,
    onOpenCalendar: () -> Unit,
) {
    OnboardingScaffold(
        plan = plan,
        onBack = onBack,
        hero = { BrandHero(done = true) },
        headline = "You're all set",
        supporting = "Your calendars are ready. Everything you just chose can be changed later in Settings.",
        actions = {
            PrimaryButton(text = "Open my calendar", onClick = onOpenCalendar)
        },
    ) {}
}

@Composable
private fun ViewPreview(
    view: CalendarView,
    preferences: CalendulaPreferences,
    weekStart: DayOfWeek,
) {
    if (view == CalendarView.MONTH) {
        MonthStylePreview(
            style = preferences.monthViewStyle,
            weekStart = weekStart,
            showStartTimes = preferences.showMonthStartTimes,
            height = PreviewHeight,
        )
    } else {
        SimpleViewPreview(
            view = view,
            weekStart = weekStart,
            multiDayDays = preferences.multiDayViewDays,
        )
    }
}

@Composable
private fun SimpleViewPreview(
    view: CalendarView,
    weekStart: DayOfWeek,
    multiDayDays: Int,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().height(PreviewHeight),
    ) {
        when (view) {
            CalendarView.AGENDA -> AgendaPreview()
            CalendarView.DAY,
            CalendarView.WEEK,
            CalendarView.MULTI_DAY,
            ->
                TimelinePreview(
                    days =
                        when (view) {
                            CalendarView.DAY -> 1
                            CalendarView.WEEK -> 7
                            else -> multiDayDays.coerceIn(1, 7)
                        },
                    weekStart = weekStart,
                )

            CalendarView.MONTH -> Unit
        }
    }
}

@Composable
private fun AgendaPreview() {
    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val locale = LocalFormatLocale.current
        val today = remember { java.time.LocalDate.now() }
        repeat(4) { offset ->
            val day = today.plusDays(offset.toLong())
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = formatMonthDay(day, locale),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.75f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                listOf(
                                    CalendulaCalendarPalette.Green,
                                    CalendulaCalendarPalette.Orange,
                                    CalendulaCalendarPalette.Blue,
                                    CalendulaCalendarPalette.Purple,
                                )[offset],
                            ),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.45f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelinePreview(
    days: Int,
    weekStart: DayOfWeek,
) {
    val locale = LocalFormatLocale.current
    val dayNames =
        remember(days, weekStart, locale) {
            List(days) { index ->
                formatWeekdayShort(weekStart.plus(index.toLong()), locale)
            }
        }
    Column(Modifier.fillMaxSize().padding(10.dp)) {
        Row(Modifier.fillMaxWidth()) {
            dayNames.forEach { label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            repeat(days) { index ->
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp, vertical = 4.dp),
                ) {
                    val firstTop = 18 + (index % 3) * 26
                    Box(
                        modifier =
                            Modifier
                                .padding(top = firstTop.dp)
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (index % 2 == 0) {
                                        CalendulaCalendarPalette.Green
                                    } else {
                                        CalendulaCalendarPalette.Blue
                                    },
                                ),
                    )
                    if (index % 2 == 0 || days <= 2) {
                        Box(
                            modifier =
                                Modifier
                                    .padding(top = 104.dp)
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(CalendulaCalendarPalette.Orange),
                        )
                    }
                    if (index % 3 == 1) {
                        Box(
                            modifier =
                                Modifier
                                    .padding(top = 154.dp)
                                    .fillMaxWidth()
                                    .height(24.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(CalendulaCalendarPalette.Purple),
                        )
                    }
                }
            }
        }
    }
}

private fun CalendarView.onboardingIcon(): ImageVector =
    when (this) {
        CalendarView.MONTH -> Icons.Filled.CalendarViewMonth
        CalendarView.WEEK -> Icons.Filled.CalendarViewWeek
        CalendarView.MULTI_DAY -> Icons.Filled.ViewColumn
        CalendarView.DAY -> Icons.Filled.CalendarViewDay
        CalendarView.AGENDA -> Icons.Filled.ViewAgenda
    }
