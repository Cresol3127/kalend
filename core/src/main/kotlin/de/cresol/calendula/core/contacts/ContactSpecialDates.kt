package de.cresol.calendula.core.contacts

import java.time.LocalDate

/**
 * The kinds of contact "special date" Calendula mirrors into local calendars.
 * Each kind gets its own local calendar, so it inherits per-calendar colour,
 * visibility and reminder defaults for free.
 */
enum class SpecialDateType {
    Birthday,
    Anniversary,

    /** Everything else — a contact date that is neither a birthday nor an anniversary. */
    Custom,
}

/**
 * One dated event read from a local contact source (a vCard file). The
 * [lookupKey] is the stable contact identity used to reconcile the mirror
 * without duplicating; [year] is null when the source stored the date without
 * one (`--MM-dd`), in which case age can't be shown.
 */
data class ContactSpecialDate(
    val lookupKey: String,
    val displayName: String,
    val type: SpecialDateType,
    val month: Int,
    val day: Int,
    val year: Int?,
    /** The contact's custom label for a [SpecialDateType.Custom] date, if any. */
    val label: String? = null,
)

/** The parsed month/day (+ optional year) of a contact date. */
data class ContactDateParts(
    val year: Int?,
    val month: Int,
    val day: Int,
)

/**
 * A fixed leap year to validate and anchor year-less dates against, so that a
 * `--02-29` birthday is representable (and, once anchored, only recurs in leap
 * years — matching how a yearly Feb-29 series expands).
 */
const val YEARLESS_ANCHOR_YEAR = 1972

/** Prefix of every managed event UID, separating mirrored events from user-created ones. */
const val MANAGED_UID_PREFIX = "contact-"

/**
 * Raw iCalendar property used to store a per-occurrence `{age}` title template
 * on desktop. The value is `<sourceYear>:<template>`.
 */
const val AGE_TITLE_PROPERTY = "X-CALENDULA-AGE-TITLE"

/**
 * Parse a contact date value into its calendar parts, or null if it isn't a
 * usable date. Handles `yyyy-MM-dd`, year-less `--MM-dd` / `--MMdd`, `MM-dd`
 * and compact `yyyyMMdd`. Impossible days (e.g. `1999-02-29`) are rejected.
 */
fun parseContactEventDate(raw: String?): ContactDateParts? {
    val s = raw?.trim().orEmpty()
    if (s.isEmpty()) return null

    if (s.startsWith("--")) {
        val (m, d) = parseMonthDay(s.substring(2)) ?: return null
        return validated(null, m, d)
    }

    if (s.contains('-')) {
        val parts = s.split('-').filter { it.isNotEmpty() }
        return when (parts.size) {
            3 ->
                if (s.startsWith('-')) {
                    null
                } else {
                    validated(
                        year = parts[0].toIntOrNull() ?: return null,
                        month = parts[1].toIntOrNull() ?: return null,
                        day = parts[2].toIntOrNull() ?: return null,
                    )
                }

            2 ->
                validated(
                    year = null,
                    month = parts[0].toIntOrNull() ?: return null,
                    day = parts[1].toIntOrNull() ?: return null,
                )

            else -> null
        }
    }

    if (s.length == 8 && s.all { it.isDigit() }) {
        return validated(
            year = s.substring(0, 4).toInt(),
            month = s.substring(4, 6).toInt(),
            day = s.substring(6, 8).toInt(),
        )
    }

    return null
}

private fun parseMonthDay(rest: String): Pair<Int, Int>? {
    if (rest.contains('-')) {
        val p = rest.split('-').filter { it.isNotEmpty() }
        if (p.size != 2) return null
        return (p[0].toIntOrNull() ?: return null) to (p[1].toIntOrNull() ?: return null)
    }
    if (rest.length == 4 && rest.all { it.isDigit() }) {
        return rest.substring(0, 2).toInt() to rest.substring(2, 4).toInt()
    }
    return null
}

private fun validated(
    year: Int?,
    month: Int,
    day: Int,
): ContactDateParts? {
    if (month !in 1..12 || day !in 1..31) return null
    val checkYear = year ?: YEARLESS_ANCHOR_YEAR
    return runCatching { LocalDate.of(checkYear, month, day) }
        .map { ContactDateParts(year, month, day) }
        .getOrNull()
}

/**
 * The deterministic UID that ties a mirrored event to its source contact date.
 * Stable across syncs and namespaced by type so the same contact's birthday and
 * anniversary never collide. A [discriminator] keeps multiple custom dates on
 * one contact distinct.
 */
fun managedEventUid(
    type: SpecialDateType,
    lookupKey: String,
    discriminator: String? = null,
): String {
    val disc = discriminator?.takeIf { it.isNotBlank() }?.let { ":$it" }.orEmpty()
    return "$MANAGED_UID_PREFIX${type.name.lowercase()}:$lookupKey$disc@calendula"
}

/** The reconciliation key for this date's mirrored event. */
fun ContactSpecialDate.managedUid(): String = managedEventUid(type, lookupKey, customDiscriminator())

private fun ContactSpecialDate.customDiscriminator(): String? =
    if (type == SpecialDateType.Custom) {
        label?.trim()?.lowercase()?.ifBlank { null } ?: "%02d-%02d".format(month, day)
    } else {
        null
    }

/**
 * The all-day date the recurring `FREQ=YEARLY` series is anchored at: the real
 * date when the year is known, otherwise the month/day on the fixed leap anchor
 * year so a `--02-29` date stays representable and stable.
 */
fun ContactSpecialDate.anchorDate(): LocalDate = LocalDate.of(year ?: YEARLESS_ANCHOR_YEAR, month, day)

/**
 * A title still holding `{age}`, and the year the age counts from. Stored on the
 * managed event and resolved whenever the calendar reads the event's title.
 */
data class AgeTitle(
    val template: String,
    val sourceYear: Int,
) {
    fun render(occurrenceYear: Int): String = tidyTitle(template.replace(AGE, (occurrenceYear - sourceYear).toString()))

    fun encode(): String = "$sourceYear:$template"

    companion object {
        fun decode(raw: String?): AgeTitle? {
            val sep = raw?.indexOf(':') ?: return null
            if (sep <= 0) return null
            val year = raw.substring(0, sep).toIntOrNull() ?: return null
            return AgeTitle(raw.substring(sep + 1), year)
        }
    }
}

/**
 * Render a title [template] for a contact: `{name}`, `{label}` (the contact's
 * own label, else the type name), `{year}` and `{age}`. The stored title leaves
 * `{age}` empty so other calendar clients never see a stale age; see
 * [specialDateAgeTitle].
 */
fun renderSpecialDateTitle(
    template: String,
    name: String,
    year: Int?,
    label: String = "",
): String = tidyTitle(fillTemplate(template, name, label, year, age = ""))

/**
 * The title Calendula shows instead of the stored one, with `{age}` worked out
 * per occurrence. Null when there is no age to show (no `{age}` in [template],
 * or [year] unknown).
 */
fun specialDateAgeTitle(
    template: String,
    name: String,
    year: Int?,
    label: String = "",
): AgeTitle? {
    if (year == null || AGE !in template) return null
    return AgeTitle(fillTemplate(template, name, label, year, age = AGE), year)
}

private const val AGE = "{age}"
private val PLACEHOLDER = Regex("""\{(name|label|year|age)\}""")

private fun fillTemplate(
    template: String,
    name: String,
    label: String,
    year: Int?,
    age: String,
): String =
    PLACEHOLDER.replace(template) { match ->
        when (match.groupValues[1]) {
            "name" -> name
            "label" -> label
            "year" -> year?.toString().orEmpty()
            else -> age
        }
    }

private fun tidyTitle(title: String): String =
    title
        .replace(Regex("""\(\s*\)|\[\s*]"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()

/**
 * Parse the special dates out of vCard 2.1/3.0/4.0 content (one or more cards).
 * Supported properties: `BDAY`, `ANNIVERSARY`, `X-ANNIVERSARY`, Apple-style
 * grouped `X-ABDATE` with `X-ABLABEL`, and `X-EVENT` for other dates.
 *
 * The parser is pure and read-only: unsupported properties are ignored and
 * malformed dates are skipped. When a card has a `UID`, that is the stable
 * lookup key; otherwise a normalised display name is used.
 */
fun parseVCardSpecialDates(content: String): List<ContactSpecialDate> {
    val result = ArrayList<ContactSpecialDate>()
    val seenUids = HashSet<String>()
    val usedLookupKeys = HashMap<String, Int>()

    for (card in parseVCardProperties(content)) {
        val fn =
            card
                .firstOrNull { it.name == "FN" }
                ?.value
                ?.let(::unescapeVCardText)
                ?.trim()
        val structured = card.firstOrNull { it.name == "N" }?.value?.let(::vCardStructuredName)
        val displayName =
            (fn?.takeIf(String::isNotEmpty) ?: structured?.takeIf(String::isNotEmpty))
                .orEmpty()
                .replace('\n', ' ')
                .replace('\r', ' ')
                .trim()
        val uid =
            card
                .firstOrNull { it.name == "UID" }
                ?.value
                ?.trim()
                ?.takeIf(String::isNotEmpty)
        val labelsByGroup = HashMap<String, String>()
        card.filter { it.name == "X-ABLABEL" }.forEach { property ->
            val label =
                property.value
                    .let(::unescapeVCardText)
                    .trim()
                    .takeIf(String::isNotEmpty)
            if (label != null) labelsByGroup[property.group] = label
        }

        val parsedDates =
            card.mapNotNull { property ->
                val rawLabel =
                    when (property.name) {
                        "BDAY" -> null
                        "ANNIVERSARY", "X-ANNIVERSARY" -> null
                        "X-ABDATE", "X-EVENT" -> labelsByGroup[property.group]
                        else -> return@mapNotNull null
                    }
                val dateValue =
                    property.value
                        .trim()
                        .substringBefore('T')
                        .trim()
                val parts = parseContactEventDate(dateValue) ?: return@mapNotNull null
                val cleanedLabel = cleanAppleLabel(rawLabel)
                val type =
                    when (property.name) {
                        "BDAY" -> SpecialDateType.Birthday
                        "ANNIVERSARY", "X-ANNIVERSARY" -> SpecialDateType.Anniversary
                        else ->
                            when (cleanedLabel?.lowercase()) {
                                "birthday" -> SpecialDateType.Birthday
                                "anniversary" -> SpecialDateType.Anniversary
                                else -> SpecialDateType.Custom
                            }
                    }
                val label =
                    if (type == SpecialDateType.Custom) {
                        cleanedLabel?.takeIf(String::isNotBlank)
                    } else {
                        null
                    }
                Triple(type, label, parts)
            }
        if (parsedDates.isEmpty()) continue

        val baseKey = uid ?: "name:${displayName.lowercase().ifBlank { "unknown" }}"
        val occurrence = (usedLookupKeys[baseKey] ?: 0) + 1
        usedLookupKeys[baseKey] = occurrence
        val lookupKey = if (uid != null || occurrence == 1) baseKey else "$baseKey#$occurrence"

        for ((type, label, parts) in parsedDates) {
            val date =
                ContactSpecialDate(
                    lookupKey = lookupKey,
                    displayName = displayName,
                    type = type,
                    month = parts.month,
                    day = parts.day,
                    year = parts.year,
                    label = label,
                )
            if (seenUids.add(date.managedUid())) result += date
        }
    }
    return result
}

private data class VCardProperty(
    val group: String,
    val name: String,
    val value: String,
)

private fun parseVCardProperties(content: String): List<List<VCardProperty>> {
    val cards = ArrayList<List<VCardProperty>>()
    var current: MutableList<VCardProperty>? = null
    val unfolded = ArrayList<String>()
    for (rawLine in content.lineSequence()) {
        val line = rawLine.trimEnd('\r')
        if (line.startsWith(' ') || line.startsWith('\t')) {
            if (unfolded.isNotEmpty()) {
                unfolded[unfolded.lastIndex] = unfolded.last().orEmpty() + line.substring(1)
            }
        } else {
            unfolded += line
        }
    }
    for (line in unfolded) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        if (trimmed.equals("BEGIN:VCARD", ignoreCase = true)) {
            current = ArrayList()
            continue
        }
        if (trimmed.equals("END:VCARD", ignoreCase = true)) {
            current?.let { cards += it }
            current = null
            continue
        }
        val active = current ?: continue
        val colon = indexOfUnquoted(trimmed, ':')
        if (colon <= 0) continue
        val head = trimmed.substring(0, colon)
        val value = trimmed.substring(colon + 1)
        val tokens = splitUnquoted(head, ';')
        val lead = tokens.firstOrNull()?.trim().orEmpty()
        if (lead.isEmpty()) continue
        val dot = lead.lastIndexOf('.')
        val group = if (dot >= 0) lead.substring(0, dot).uppercase() else ""
        val name = (if (dot >= 0) lead.substring(dot + 1) else lead).uppercase()
        active += VCardProperty(group, name, value)
    }
    return cards
}

private fun indexOfUnquoted(
    text: String,
    needle: Char,
): Int {
    var quoted = false
    text.forEachIndexed { index, char ->
        if (char == '"') quoted = !quoted
        if (char == needle && !quoted) return index
    }
    return -1
}

private fun splitUnquoted(
    text: String,
    separator: Char,
): List<String> {
    val parts = ArrayList<String>()
    val current = StringBuilder()
    var quoted = false
    for (char in text) {
        when {
            char == '"' -> {
                quoted = !quoted
                current.append(char)
            }

            char == separator && !quoted -> {
                parts += current.toString()
                current.clear()
            }

            else -> current.append(char)
        }
    }
    parts += current.toString()
    return parts
}

private fun unescapeVCardText(raw: String): String {
    if ('\\' !in raw) return raw
    val out = StringBuilder(raw.length)
    var index = 0
    while (index < raw.length) {
        val char = raw[index]
        if (char == '\\' && index + 1 < raw.length) {
            when (val next = raw[index + 1]) {
                'n', 'N' -> out.append('\n')
                ',', ';', '\\' -> out.append(next)
                ':' -> out.append(':')
                else -> {
                    out.append(next)
                }
            }
            index += 2
        } else {
            out.append(char)
            index++
        }
    }
    return out.toString()
}

private fun vCardStructuredName(raw: String): String? {
    val components = raw.split(';').map { unescapeVCardText(it).trim() }
    if (components.isEmpty()) return null
    val family = components.getOrNull(0).orEmpty()
    val given = components.getOrNull(1).orEmpty()
    val additional = components.getOrNull(2).orEmpty()
    val prefixes = components.getOrNull(3).orEmpty()
    val suffixes = components.getOrNull(4).orEmpty()
    return listOf(prefixes, given, additional, family, suffixes)
        .filter(String::isNotBlank)
        .joinToString(" ")
        .takeIf(String::isNotBlank)
}

private const val APPLE_LABEL_PREFIX = "_\$!<"
private const val APPLE_LABEL_SUFFIX = ">!\$_"

private fun cleanAppleLabel(raw: String?): String? {
    val value = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
    if (value.startsWith(APPLE_LABEL_PREFIX) && value.endsWith(APPLE_LABEL_SUFFIX)) {
        return value
            .removePrefix(APPLE_LABEL_PREFIX)
            .removeSuffix(APPLE_LABEL_SUFFIX)
            .trim()
            .takeIf(String::isNotEmpty) ?: value
    }
    return value
}
