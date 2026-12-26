package de.cresol.calendula

/**
 * A stable way to name one calendar across devices: the local id is a cache,
 * while owner and display name are what a restored settings file can match.
 */
internal data class CalendarGroupRef(
    val calendarId: String,
    val owner: String,
    val name: String,
)

/** A user-named set of calendars that can be shown or hidden together. */
internal data class CalendarGroup(
    val id: String,
    val name: String,
    val members: List<CalendarGroupRef>,
)

/** Resolves stored members against [calendars], by id first and then owner/name. */
internal fun CalendarGroup.resolve(calendars: List<CalendarItem>): List<CalendarItem> =
    members
        .mapNotNull { ref ->
            calendars.firstOrNull { it.id == ref.calendarId }
                ?: calendars.firstOrNull { it.owner == ref.owner && it.name == ref.name }
        }.distinctBy { it.id }

/**
 * Saves group [id] as [name] over the selected [calendars], preserving order
 * and dropping calendars that are no longer members. New groups are appended.
 */
internal fun List<CalendarGroup>.withGroup(
    id: String,
    name: String,
    calendars: List<CalendarItem>,
): List<CalendarGroup> {
    val group =
        CalendarGroup(
            id = id,
            name = name,
            members =
                calendars.distinctBy { it.id }.map { calendar ->
                    CalendarGroupRef(calendar.id, calendar.owner, calendar.name)
                },
        )
    return if (any { it.id == id }) map { if (it.id == id) group else it } else this + group
}

internal fun List<CalendarGroup>.withoutGroup(id: String): List<CalendarGroup> = filterNot { it.id == id }

/** The drawer header checkbox state for group members [calendarIds]. */
internal fun groupVisibility(
    calendarIds: Collection<String>,
    hidden: Set<String>,
): GroupVisibility {
    val shown = calendarIds.count { it !in hidden }
    return when {
        calendarIds.isEmpty() || shown == 0 -> GroupVisibility.OFF
        shown == calendarIds.size -> GroupVisibility.ON
        else -> GroupVisibility.MIXED
    }
}

internal enum class GroupVisibility {
    ON,
    OFF,
    MIXED,
    ;

    /** Tapping a fully shown group hides it; tapping any other state shows all. */
    fun nextVisible(): Boolean = this != ON
}

internal fun encodeCalendarGroups(groups: List<CalendarGroup>): String? {
    if (groups.isEmpty()) return null
    val array =
        PJsonArray(
            groups.map { group ->
                PJsonObject(
                    linkedMapOf(
                        "id" to PJsonString(group.id),
                        "name" to PJsonString(group.name),
                        "members" to
                            PJsonArray(
                                group.members.map { member ->
                                    PJsonObject(
                                        linkedMapOf(
                                            "calendar_id" to PJsonString(member.calendarId),
                                            "account_name" to PJsonString(member.owner),
                                            "display_name" to PJsonString(member.name),
                                        ),
                                    )
                                },
                            ),
                    ),
                )
            },
        )
    return PortableJson.encode(array)
}

internal fun decodeCalendarGroups(stored: String?): List<CalendarGroup> {
    if (stored.isNullOrBlank()) return emptyList()
    val array = PortableJson.parse(stored) as? PJsonArray ?: return emptyList()
    return array.values
        .mapNotNull { element ->
            val group = element as? PJsonObject ?: return@mapNotNull null
            val id = group.string("id")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val name = group.string("name")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val members =
                (group["members"] as? PJsonArray)?.values.orEmpty().mapNotNull { member ->
                    val ref = member as? PJsonObject ?: return@mapNotNull null
                    CalendarGroupRef(
                        calendarId = ref.string("calendar_id") ?: return@mapNotNull null,
                        owner = ref.string("account_name") ?: return@mapNotNull null,
                        name = ref.string("display_name") ?: return@mapNotNull null,
                    )
                }
            CalendarGroup(id, name, members)
        }.distinctBy { it.id }
}
