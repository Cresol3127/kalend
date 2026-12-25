package de.cresol.calendula

import de.cresol.calendula.core.contacts.AgeTitle
import de.cresol.calendula.core.contacts.ContactSpecialDate
import de.cresol.calendula.core.contacts.MANAGED_UID_PREFIX
import de.cresol.calendula.core.contacts.SpecialDateType
import de.cresol.calendula.core.contacts.anchorDate
import de.cresol.calendula.core.contacts.managedUid
import de.cresol.calendula.core.contacts.parseVCardSpecialDates
import de.cresol.calendula.core.contacts.renderSpecialDateTitle
import de.cresol.calendula.core.contacts.specialDateAgeTitle
import de.cresol.calendula.core.domain.CalendarEvent
import de.cresol.calendula.core.domain.EventAvailability
import de.cresol.calendula.core.domain.EventSchedule
import java.nio.file.Files
import java.nio.file.Path

internal const val SPECIAL_DATES_DESCRIPTION_PREFIX = "calendula:special-dates:"
internal val DEFAULT_SPECIAL_DATE_REMINDERS: List<Int> = listOf(0, 7 * 24 * 60)
private const val SPECIAL_DATE_YEARLY_RULE = "FREQ=YEARLY"

internal fun specialDateCalendarDescription(type: SpecialDateType): String = "$SPECIAL_DATES_DESCRIPTION_PREFIX${type.name}"

internal fun specialDateCalendarName(type: SpecialDateType): String =
    when (type) {
        SpecialDateType.Birthday -> "Birthdays"
        SpecialDateType.Anniversary -> "Anniversaries"
        SpecialDateType.Custom -> "Special dates"
    }

internal fun specialDateColorHex(type: SpecialDateType): String =
    when (type) {
        SpecialDateType.Birthday -> "#9455B8"
        SpecialDateType.Anniversary -> "#D7484A"
        SpecialDateType.Custom -> "#3C74C8"
    }

internal fun specialDateTypeLabel(type: SpecialDateType): String =
    when (type) {
        SpecialDateType.Birthday -> "Birthday"
        SpecialDateType.Anniversary -> "Anniversary"
        SpecialDateType.Custom -> "Other"
    }

internal fun specialDateTypeSettingLabel(type: SpecialDateType): String =
    when (type) {
        SpecialDateType.Birthday -> "Birthdays"
        SpecialDateType.Anniversary -> "Anniversaries"
        SpecialDateType.Custom -> "Other dates"
    }

internal fun defaultSpecialDateTitleTemplate(type: SpecialDateType): String =
    when (type) {
        SpecialDateType.Birthday -> "{name}'s birthday ({year})"
        SpecialDateType.Anniversary -> "{name}'s anniversary ({year})"
        SpecialDateType.Custom -> "{name}"
    }

internal fun resolveSpecialDateTitleTemplate(
    type: SpecialDateType,
    templates: Map<SpecialDateType, String>,
): String = templates[type]?.takeIf(String::isNotBlank) ?: defaultSpecialDateTitleTemplate(type)

internal data class SpecialDatesSyncOutcome(
    val preferences: CalendulaPreferences,
    val snapshot: CalendarSessionSnapshot,
    val syncedCount: Int,
    val error: String? = null,
)

private data class DesiredSpecialEvent(
    val uid: String,
    val title: String,
    val schedule: EventSchedule,
    val ageTitle: String?,
)

/**
 * Mirrors birthdays, anniversaries and other dates from local vCard files into
 * one local calendar per enabled type. The source files are only ever read;
 * managed events are reconciled by deterministic UID and keep any user edits to
 * fields the mirror does not own (location, notes, reminders, availability).
 */
internal class SpecialDatesSyncEngine(
    private val session: DesktopCalendarSession,
) {
    @Synchronized
    fun sync(
        preferences: CalendulaPreferences,
        nowMillis: Long = System.currentTimeMillis(),
    ): SpecialDatesSyncOutcome {
        if (!preferences.specialDatesEnabled) {
            return teardown(preferences)
        }

        var updated = preferences
        val snapshot = session.cachedSnapshot()
        val errors = ArrayList<String>()
        val dates = ArrayList<ContactSpecialDate>()
        for (rawPath in preferences.specialDatesVcardPaths) {
            try {
                val path = Path.of(rawPath)
                dates += parseVCardSpecialDates(Files.readString(path))
            } catch (failure: Exception) {
                val name =
                    runCatching { Path.of(rawPath).fileName?.toString() }
                        .getOrNull()
                        ?.takeIf(String::isNotBlank)
                        ?: rawPath
                errors += "Could not read $name"
            }
        }
        val desiredDates = dates.distinctBy { it.managedUid() }

        val localCalendars = snapshot.calendars.filter { it.isLocal }
        val overrides = HashMap(updated.perCalendarAllDayReminderOverride)
        val previousIds = updated.specialDatesCalendarIds
        val newIds = LinkedHashMap<SpecialDateType, String>()

        for (type in SpecialDateType.entries) {
            val existing =
                localCalendars.firstOrNull { it.id == previousIds[type] }
                    ?: localCalendars.firstOrNull { it.description == specialDateCalendarDescription(type) }
            if (type in updated.specialDatesTypes) {
                val calendar =
                    existing
                        ?: session.createLocalCalendar(
                            displayName = specialDateCalendarName(type),
                            colorHex = specialDateColorHex(type),
                            description = specialDateCalendarDescription(type),
                        )
                newIds[type] = calendar.id
                if (calendar.id !in overrides) {
                    overrides[calendar.id] = DEFAULT_SPECIAL_DATE_REMINDERS
                }
            } else if (existing != null) {
                session.deleteLocalCalendar(existing.id)
                overrides.remove(existing.id)
            }
        }
        updated =
            updated.copy(
                specialDatesCalendarIds = newIds,
                perCalendarAllDayReminderOverride = overrides,
            )

        var synced = 0
        for (type in SpecialDateType.entries) {
            val calendarId = newIds[type] ?: continue
            val template = resolveSpecialDateTitleTemplate(type, updated.specialDatesTitleTemplates)
            val desiredEvents =
                desiredDates
                    .filter { it.type == type }
                    .map { date ->
                        val year = if (updated.specialDatesShowYear) date.year else null
                        val label =
                            date.label?.trim()?.takeIf(String::isNotEmpty)
                                ?: specialDateTypeLabel(type)
                        val title = renderSpecialDateTitle(template, date.displayName, year, label)
                        val ageTitle = specialDateAgeTitle(template, date.displayName, year, label)?.encode()
                        val anchor = date.anchorDate()
                        DesiredSpecialEvent(
                            uid = date.managedUid(),
                            title = title,
                            schedule = EventSchedule.AllDay(anchor, anchor.plusDays(1)),
                            ageTitle = ageTitle,
                        )
                    }
            val existing =
                session
                    .cachedSnapshot()
                    .events
                    .filter { it.calendarId == calendarId && it.uid.startsWith(MANAGED_UID_PREFIX) }
            val desiredByUid = desiredEvents.associateBy { it.uid }
            val existingByUid = existing.filter { it.recurrenceId == null }.associateBy { it.uid }

            existing
                .map { it.uid }
                .distinct()
                .filter { it !in desiredByUid }
                .forEach { uid ->
                    val family = existing.filter { it.uid == uid }
                    val target = family.firstOrNull { it.recurrenceId == null } ?: family.first()
                    session.deleteEvent(target)
                    synced++
                }

            val reminderMinutes = overrides[calendarId] ?: updated.defaultAllDayReminder
            for (desired in desiredEvents) {
                val current = existingByUid[desired.uid]
                if (current == null) {
                    session.createEvent(
                        CalendarEvent(
                            uid = desired.uid,
                            calendarId = calendarId,
                            title = desired.title,
                            schedule = desired.schedule,
                            recurrenceRule = SPECIAL_DATE_YEARLY_RULE,
                            reminderMinutes = reminderMinutes,
                            availability = EventAvailability.FREE,
                            ageTitle = desired.ageTitle,
                        ),
                    )
                    synced++
                } else if (
                    current.title != desired.title ||
                    current.schedule != desired.schedule ||
                    current.recurrenceRule != SPECIAL_DATE_YEARLY_RULE ||
                    current.ageTitle != desired.ageTitle
                ) {
                    session.updateEvent(
                        current,
                        current.copy(
                            title = desired.title,
                            schedule = desired.schedule,
                            recurrenceRule = SPECIAL_DATE_YEARLY_RULE,
                            ageTitle = desired.ageTitle,
                        ),
                    )
                    synced++
                }
            }
        }

        val error = errors.takeIf { it.isNotEmpty() }?.joinToString("; ")
        updated =
            updated.copy(
                specialDatesLastRunMillis = nowMillis,
                specialDatesLastStatus = error,
            )
        return SpecialDatesSyncOutcome(
            preferences = updated,
            snapshot = session.cachedSnapshot(),
            syncedCount = synced,
            error = error,
        )
    }

    @Synchronized
    fun applyReminders(
        type: SpecialDateType,
        minutes: List<Int>,
        preferences: CalendulaPreferences,
    ): SpecialDatesSyncOutcome {
        val calendarId = preferences.specialDatesCalendarIds[type]
        val normalized = minutes.filter { it >= 0 }.distinct().sorted()
        if (calendarId == null) {
            return SpecialDatesSyncOutcome(preferences, session.cachedSnapshot(), 0)
        }
        val overrides =
            preferences.perCalendarAllDayReminderOverride + (calendarId to normalized)
        var updated = preferences.copy(perCalendarAllDayReminderOverride = overrides)
        var changed = 0
        session
            .cachedSnapshot()
            .events
            .filter { it.calendarId == calendarId && it.uid.startsWith(MANAGED_UID_PREFIX) }
            .filter { it.recurrenceId == null }
            .forEach { current ->
                if (current.reminderMinutes != normalized) {
                    session.updateEvent(current, current.copy(reminderMinutes = normalized))
                    changed++
                }
            }
        return SpecialDatesSyncOutcome(updated, session.cachedSnapshot(), changed)
    }

    private fun teardown(preferences: CalendulaPreferences): SpecialDatesSyncOutcome {
        val snapshot = session.cachedSnapshot()
        val managedDescriptions = SpecialDateType.entries.map(::specialDateCalendarDescription).toSet()
        val managedIds =
            snapshot.calendars
                .filter {
                    it.isLocal &&
                        (
                            it.id in preferences.specialDatesCalendarIds.values ||
                                it.description in managedDescriptions
                        )
                }.map { it.id }
                .toSet()
        if (managedIds.isNotEmpty()) {
            managedIds.forEach { id ->
                if (snapshot.calendars.any { it.id == id && it.isLocal }) {
                    session.deleteLocalCalendar(id)
                }
            }
        }
        if (managedIds.isEmpty() && preferences.specialDatesCalendarIds.isEmpty()) {
            return SpecialDatesSyncOutcome(preferences, snapshot, 0)
        }
        val cleanedOverrides =
            preferences.perCalendarAllDayReminderOverride.filterKeys { it !in managedIds }
        return SpecialDatesSyncOutcome(
            preferences =
                preferences.copy(
                    specialDatesCalendarIds = emptyMap(),
                    perCalendarAllDayReminderOverride = cleanedOverrides,
                ),
            snapshot = session.cachedSnapshot(),
            syncedCount = 0,
        )
    }
}

internal fun CalendarEvent.displayTitleForOccurrence(occurrenceDate: java.time.LocalDate): String =
    AgeTitle.decode(ageTitle)?.render(occurrenceDate.year) ?: title
