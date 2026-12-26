package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID
import java.util.prefs.Preferences

class CalendarGroupsTest {
    private fun calendar(
        id: String,
        name: String,
        owner: String = "me@example.org",
    ) = CalendarItem(id, name, CalendulaCalendarPalette.Blue, owner)

    private val work = calendar("1", "Work")
    private val team = calendar("2", "Team", owner = "dav")
    private val sports = calendar("3", "Sports")

    @Test
    fun `groups survive storage with members included`() {
        val groups =
            emptyList<CalendarGroup>()
                .withGroup("a", "Meet-ups", listOf(work, team))
                .withGroup("b", "Fun \"quoted\", odd\u001Fname", listOf(sports))

        val encoded = encodeCalendarGroups(groups)
        val decoded = decodeCalendarGroups(encoded)

        assertEquals(groups, decoded)
        assertEquals(listOf("me@example.org", "dav"), decoded[0].members.map { it.owner })
    }

    @Test
    fun `no groups store nothing`() {
        assertNull(encodeCalendarGroups(emptyList()))
        assertTrue(decodeCalendarGroups(null).isEmpty())
    }

    @Test
    fun `unreadable value reads as no groups and a broken entry is skipped`() {
        assertTrue(decodeCalendarGroups("not json").isEmpty())
        assertTrue(decodeCalendarGroups("""{"id":"a"}""").isEmpty())
        val stored =
            """[{"id":"a","name":"A","members":[{"calendar_id":"x"},""" +
                """{"calendar_id":"1","account_name":"me@example.org","display_name":"Work"}]},{"name":"no id"}]"""

        val decoded = decodeCalendarGroups(stored)

        assertEquals(1, decoded.size)
        assertEquals(
            listOf(CalendarGroupRef("1", "me@example.org", "Work")),
            decoded.single().members,
        )
    }

    @Test
    fun `saving replaces same id keeps order and deduplicates members`() {
        val groups =
            emptyList<CalendarGroup>()
                .withGroup("a", "A", listOf(work))
                .withGroup("b", "B", listOf(team))
                .withGroup("a", "Renamed", listOf(work, sports, sports))

        assertEquals(listOf("Renamed", "B"), groups.map { it.name })
        assertEquals(listOf(work, sports), groups[0].resolve(listOf(work, team, sports)))
    }

    @Test
    fun `missing calendar drops out and empty group stays`() {
        val groups =
            emptyList<CalendarGroup>()
                .withGroup("a", "A", listOf(work, team))
                .withGroup("b", "B", listOf(sports))
        val now = listOf(work)

        assertEquals(listOf(work), groups[0].resolve(now))
        assertTrue(groups[1].resolve(now).isEmpty())
        val saved = groups.withGroup("a", "A", groups[0].resolve(now))
        assertEquals(listOf("1"), saved[0].members.map { it.calendarId })
        assertTrue(groups.withoutGroup("b").none { it.id == "b" })
    }

    @Test
    fun `members are found by owner and name when ids changed`() {
        val group = emptyList<CalendarGroup>().withGroup("a", "A", listOf(work, team)).single()
        val otherDevice = listOf(calendar("40", "Team", owner = "dav"), calendar("41", "Work"))

        assertEquals(listOf("41", "40"), group.resolve(otherDevice).map { it.id })
    }

    @Test
    fun `group visibility has on off mixed and tapping rule`() {
        assertEquals(GroupVisibility.ON, groupVisibility(listOf("a", "b"), emptySet()))
        assertEquals(GroupVisibility.OFF, groupVisibility(listOf("a", "b"), setOf("a", "b")))
        assertEquals(GroupVisibility.MIXED, groupVisibility(listOf("a", "b"), setOf("a")))
        assertEquals(GroupVisibility.OFF, groupVisibility(emptyList(), emptySet()))
        assertEquals(false, GroupVisibility.ON.nextVisible())
        assertEquals(true, GroupVisibility.OFF.nextVisible())
        assertEquals(true, GroupVisibility.MIXED.nextVisible())
    }

    @Test
    fun `groups round trip through preferences and old prefs start empty`() {
        val node = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")
        try {
            val store = DesktopPreferencesStore(node)
            assertTrue(store.load().calendarGroups.isEmpty())
            val expected =
                CalendulaPreferences(
                    calendarGroups = emptyList<CalendarGroup>().withGroup("a", "Work stuff", listOf(work, team)),
                )
            store.save(expected)
            assertEquals(expected, store.load())
            store.save(expected.copy(calendarGroups = emptyList()))
            assertEquals(emptyList<CalendarGroup>(), store.load().calendarGroups)
        } finally {
            node.removeNode()
            node.flush()
        }
    }
}
