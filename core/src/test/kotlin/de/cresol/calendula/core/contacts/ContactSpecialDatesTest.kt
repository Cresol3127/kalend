package de.cresol.calendula.core.contacts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ContactSpecialDatesTest {
    @Test
    fun `contact dates parse all common shapes and reject impossible days`() {
        assertEquals(ContactDateParts(1990, 5, 3), parseContactEventDate("1990-05-03"))
        assertEquals(ContactDateParts(null, 5, 3), parseContactEventDate("--05-03"))
        assertEquals(ContactDateParts(null, 5, 3), parseContactEventDate("--0503"))
        assertEquals(ContactDateParts(null, 5, 3), parseContactEventDate("05-03"))
        assertEquals(ContactDateParts(1990, 5, 3), parseContactEventDate("19900503"))
        assertEquals(ContactDateParts(null, 2, 29), parseContactEventDate("--02-29"))
        assertNull(parseContactEventDate("1999-02-29"))
        assertNull(parseContactEventDate("not a date"))
        assertNull(parseContactEventDate(""))
    }

    @Test
    fun `managed UIDs are deterministic and custom dates get distinct discriminators`() {
        val birthday =
            ContactSpecialDate("uid-1", "Jane", SpecialDateType.Birthday, 5, 3, 1990)
        val anniversary =
            ContactSpecialDate("uid-1", "Jane", SpecialDateType.Anniversary, 6, 1, 2010)
        val wedding =
            ContactSpecialDate("uid-1", "Jane", SpecialDateType.Custom, 6, 1, null, "Wedding")
        val graduation =
            ContactSpecialDate("uid-1", "Jane", SpecialDateType.Custom, 7, 1, null, "Graduation")

        assertEquals("contact-birthday:uid-1@calendula", birthday.managedUid())
        assertEquals("contact-anniversary:uid-1@calendula", anniversary.managedUid())
        assertEquals("contact-custom:uid-1:wedding@calendula", wedding.managedUid())
        assertEquals("contact-custom:uid-1:graduation@calendula", graduation.managedUid())
    }

    @Test
    fun `yearless dates anchor at the leap year and titles omit unknown years`() {
        val date = ContactSpecialDate("uid", "Jane", SpecialDateType.Birthday, 2, 29, null)
        assertEquals(LocalDate.of(1972, 2, 29), date.anchorDate())
        assertEquals("Jane's birthday", renderSpecialDateTitle("{name}'s birthday ({year})", "Jane", null))
        assertEquals("Jane's birthday (1990)", renderSpecialDateTitle("{name}'s birthday ({year})", "Jane", 1990))
        assertEquals("Jane", renderSpecialDateTitle("{name} ({year})", "Jane", null))
    }

    @Test
    fun `age title renders per occurrence year and does not rewrite placeholders in names`() {
        val title = specialDateAgeTitle("{name}'s birthday ({year}, {age})", "Jane", 1990)!!
        assertEquals("Jane's birthday (1990, 36)", title.render(2026))
        assertEquals("Jane's birthday (1990, 38)", title.render(2028))
        val encoded = title.encode()
        assertEquals("Jane's birthday (1990, {age})", AgeTitle.decode(encoded)?.template)
        assertEquals(1990, AgeTitle.decode(encoded)?.sourceYear)
        assertNull(specialDateAgeTitle("{name}'s birthday", "Jane", 1990))
        assertNull(specialDateAgeTitle("{name} {age}", "Jane", null))
        val literal = specialDateAgeTitle("{name} {age}", "A {year} person", 2000)!!
        assertEquals("A {year} person 26", literal.render(2026))
    }

    @Test
    fun `vCard parser reads birthdays anniversaries and labelled custom dates`() {
        val vcard =
            """
            BEGIN:VCARD
            VERSION:4.0
            UID:contact-jane
            FN:Jane Doe
            BDAY;VALUE=DATE:19900503
            ANNIVERSARY:--06-01
            item1.X-ABDATE;VALUE=DATE:20200615
            item1.X-ABLABEL:_${'$'}!<Anniversary>!${'$'}_
            item2.X-ABDATE;VALUE=DATE:--09-20
            item2.X-ABLABEL:Graduation
            END:VCARD
            """.trimIndent()

        val dates = parseVCardSpecialDates(vcard)

        assertEquals(3, dates.size)
        assertEquals(
            ContactSpecialDate("contact-jane", "Jane Doe", SpecialDateType.Birthday, 5, 3, 1990),
            dates[0],
        )
        assertEquals(
            ContactSpecialDate("contact-jane", "Jane Doe", SpecialDateType.Anniversary, 6, 1, null),
            dates[1],
        )
        assertEquals(
            ContactSpecialDate(
                "contact-jane",
                "Jane Doe",
                SpecialDateType.Custom,
                9,
                20,
                null,
                "Graduation",
            ),
            dates[2],
        )
    }

    @Test
    fun `vCard parser unfolds lines handles escaping and ignores malformed dates`() {
        val vcard =
            listOf(
                "BEGIN:VCARD",
                "VERSION:3.0",
                "FN:Ada Lovelace\\, Count",
                " ess",
                "BDAY;VALUE=DATE:1815-",
                " 12-10",
                "X-ABDATE;VALUE=DATE:1999-02-29",
                "X-EVENT;VALUE=DATE:1850-01-01",
                "END:VCARD",
                "BEGIN:VCARD",
                "VERSION:3.0",
                "N:Lovelace;Ada;;;",
                "BDAY:--12-10",
                "END:VCARD",
            ).joinToString("\r\n")

        val dates = parseVCardSpecialDates(vcard)

        assertEquals(3, dates.size)
        assertEquals("Ada Lovelace, Countess", dates[0].displayName)
        assertEquals(1815, dates[0].year)
        assertEquals(12, dates[0].month)
        assertEquals(10, dates[0].day)
        assertEquals(SpecialDateType.Custom, dates[1].type)
        assertEquals(1850, dates[1].year)
        assertEquals(SpecialDateType.Birthday, dates[2].type)
        assertEquals("Ada Lovelace", dates[2].displayName)
        assertNull(dates[2].year)
        assertTrue(dates[0].lookupKey != dates[2].lookupKey)
    }

    @Test
    fun `vCard parser deduplicates exact duplicate dates and keeps distinct custom dates`() {
        val vcard =
            """
            BEGIN:VCARD
            VERSION:4.0
            UID:contact-1
            FN:Sam
            BDAY:1990-01-02
            BDAY:1990-01-02
            item1.X-ABDATE;VALUE=DATE:2010-05-06
            item1.X-ABLABEL:Wedding
            item2.X-ABDATE;VALUE=DATE:2012-07-08
            item2.X-ABLABEL:Graduation
            END:VCARD
            """.trimIndent()

        val dates = parseVCardSpecialDates(vcard)

        assertEquals(3, dates.size)
        assertEquals(1, dates.count { it.type == SpecialDateType.Birthday })
        assertEquals(
            setOf("Wedding", "Graduation"),
            dates.filter { it.type == SpecialDateType.Custom }.map { it.label }.toSet(),
        )
    }
}
