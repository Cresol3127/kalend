package de.cresol.calendula.core.quickadd

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

class QuickAddSyntaxTest {
    private val today = LocalDate.of(2026, 11, 27)

    private data class TestList(
        val id: Long,
        override val name: String,
    ) : QuickAddList

    private val work = TestList(1, "Work")
    private val errands = TestList(2, "Errands")
    private val household = TestList(3, "Shared household")
    private val shopping = TestList(4, "Shopping")
    private val workshop = TestList(5, "Workshop")
    private val lists = listOf(work, errands, household, shopping, workshop)
    private val german = ShortDateFormat(dayFirst = true, separator = '.')
    private val us = ShortDateFormat(dayFirst = false, separator = '/')

    private fun parse(
        input: String,
        on: LocalDate = today,
        weekStart: DayOfWeek = DayOfWeek.MONDAY,
        shortDate: ShortDateFormat = german,
        keywords: QuickAddKeywords = QuickAddKeywords.English,
        lists: List<TestList> = this.lists,
        now: LocalTime = LocalTime.of(10, 0),
    ) = QuickAddSyntax.parse(input, QuickAddContext(on, weekStart, keywords, shortDate, lists, now))

    private fun due(
        input: String,
        on: LocalDate = today,
        shortDate: ShortDateFormat = german,
    ) = parse(input, on, shortDate = shortDate).due

    @Test
    fun `plain text and tokens only at word starts`() {
        assertEquals(QuickAddParse<TestList>(title = "Buy milk"), parse("  Buy milk "))
        val result = parse("Call bob @tomorrow")
        assertEquals("Call bob", result.title)
        assertEquals(QuickDue(today.plusDays(1)), result.due)
        assertEquals(listOf(QuickToken(9, 18, QuickToken.Kind.DATE)), result.tokens)
        assertNull(parse("Mail bob@example.com").due)
        assertNull(parse("x@today").due)
        assertNull(parse("Read C++ book").list)
        assertEquals(QuickDue(today), parse("Tab\t@today").due)
        assertEquals(emptyList<QuickToken>(), parse("@").tokens)
        assertEquals("a @ b + c", parse("a @ b + c").title)
        assertEquals("Buy milk please", parse("Buy milk @today please").title)
    }

    @Test
    fun `the last valid date and list win and earlier ones stay text`() {
        val result = parse("a @today b @tomorrow +work c +errands")
        assertEquals(QuickDue(today.plusDays(1)), result.due)
        assertEquals(errands, result.list)
        assertEquals("a @today b +work c", result.title)
        assertEquals(
            listOf(
                QuickToken(11, 20, QuickToken.Kind.DATE),
                QuickToken(29, 37, QuickToken.Kind.LIST),
            ),
            result.tokens,
        )
        val laterInvalid = parse("a @tomorrow +work b @someday +garden")
        assertEquals(QuickDue(today.plusDays(1)), laterInvalid.due)
        assertEquals(work, laterInvalid.list)
        assertEquals("a b @someday +garden", laterInvalid.title)
        assertEquals("a @someday", parse("a @someday @today").title)
    }

    @Test
    fun `relative dates, weekdays, next week and ISO dates`() {
        assertEquals(QuickDue(today), due("@TODAY"))
        assertEquals(QuickDue(today.plusDays(1)), due("@Tomorrow"))
        assertEquals(LocalDate.of(2026, 11, 30), parse("@nextweek", weekStart = DayOfWeek.MONDAY).due?.date)
        assertEquals(LocalDate.of(2026, 11, 29), parse("@nextweek", weekStart = DayOfWeek.SUNDAY).due?.date)
        assertEquals(LocalDate.of(2026, 12, 7), parse("@nextweek", on = LocalDate.of(2026, 11, 30)).due?.date)
        assertEquals(LocalDate.of(2026, 12, 4), due("@fri")?.date)
        assertEquals(LocalDate.of(2026, 12, 4), due("@friday")?.date)
        assertEquals(LocalDate.of(2026, 11, 28), due("@sat")?.date)
        assertNull(due("@frid"))
        assertEquals(LocalDate.of(2026, 11, 30), due("@3d")?.date)
        assertEquals(LocalDate.of(2026, 12, 11), due("@2w")?.date)
        assertEquals(LocalDate.of(2026, 12, 27), due("@1m")?.date)
        assertEquals(LocalDate.of(2027, 2, 28), due("@1m", on = LocalDate.of(2027, 1, 31))?.date)
        assertNull(due("@3x"))
        assertNull(due("@1000d"))
        assertNull(due("@d"))
        assertEquals(LocalDate.of(2026, 11, 20), due("@2026-11-20")?.date)
        assertNull(due("@2026-02-30"))
        assertNull(due("@2026-1-5"))
    }

    @Test
    fun `locale short forms and year rollover`() {
        assertEquals(LocalDate.of(2026, 11, 28), due("@28.11.")?.date)
        assertEquals(LocalDate.of(2026, 11, 28), due("@28.11")?.date)
        assertEquals(today, due("@27.11.")?.date)
        assertEquals(LocalDate.of(2027, 11, 20), due("@20.11.")?.date)
        assertEquals(LocalDate.of(2027, 1, 1), due("@1.1.")?.date)
        assertEquals(LocalDate.of(2026, 11, 20), due("@20.11.26")?.date)
        assertEquals(LocalDate.of(2028, 11, 20), due("@20.11.2028")?.date)
        assertNull(due("@31.2."))
        assertNull(due("@20.13."))
        assertNull(due("@11/20"))
        assertEquals(LocalDate.of(2027, 11, 20), due("@11/20", shortDate = us)?.date)
        assertEquals(LocalDate.of(2026, 12, 1), due("@12/1", shortDate = us)?.date)
        assertEquals(LocalDate.of(2027, 12, 1), due("@12/1/27", shortDate = us)?.date)
        val swedish = ShortDateFormat(dayFirst = false, separator = '-', yearFirst = true)
        assertEquals(LocalDate.of(2026, 12, 1), due("@12-01", shortDate = swedish)?.date)
        assertEquals(LocalDate.of(2026, 12, 1), due("@26-12-01", shortDate = swedish)?.date)
        assertEquals(LocalDate.of(2027, 1, 5), due("@2027-1-5", shortDate = swedish)?.date)
        assertEquals(swedish, ShortDateFormat.of(Locale.forLanguageTag("sv-SE")))
        assertEquals(ShortDateFormat(dayFirst = true, separator = '.'), ShortDateFormat.of(Locale.GERMANY))
        assertEquals(ShortDateFormat(dayFirst = false, separator = '/'), ShortDateFormat.of(Locale.US))
        assertEquals(ShortDateFormat(dayFirst = true, separator = '-'), ShortDateFormat.of(Locale.forLanguageTag("nl-NL")))
        assertNull(due("@29.2."))
        assertEquals(LocalDate.of(2028, 2, 29), due("@29.2.", on = LocalDate.of(2027, 3, 1))?.date)
    }

    @Test
    fun `times, ranges and past lone times`() {
        assertEquals(QuickDue(today.plusDays(1), LocalTime.of(9, 0)), due("@tomorrow@9"))
        assertEquals(QuickDue(LocalDate.of(2026, 12, 4), LocalTime.of(14, 30)), due("@fri@14:30"))
        assertEquals(QuickDue(LocalDate.of(2026, 11, 30), LocalTime.of(14, 0)), due("@3d@2pm"))
        assertEquals(LocalTime.of(14, 30), due("@today@2:30PM")?.time)
        assertEquals(LocalTime.MIDNIGHT, due("@today@12am")?.time)
        assertEquals(LocalTime.NOON, due("@today@12pm")?.time)
        assertEquals(LocalTime.of(14, 30), due("@today@14h30")?.time)
        assertEquals(QuickDue(today, LocalTime.of(14, 30)), due("@14:30"))
        assertEquals(QuickDue(today.plusDays(1), LocalTime.of(9, 0)), due("@9"))
        assertEquals(QuickDue(today.plusDays(1), LocalTime.of(10, 0)), due("@10"))
        assertEquals(QuickDue(today, LocalTime.of(10, 1)), due("@10:01"))
        listOf("@today@24", "@today@13pm", "@today@0am", "@today@9:60", "@today@", "@today@9:5", "@today@noon", "@today@9@10")
            .forEach { token ->
                val result = parse("Ring $token")
                assertNull(result.due)
                assertEquals("Ring $token", result.title)
            }
        assertNull(due("@14.30"))
        assertNull(due("@25"))
        assertEquals(QuickDue(today, LocalTime.of(14, 0), LocalTime.of(15, 0)), due("Meet @14-15"))
        assertEquals(QuickDue(today.plusDays(7), LocalTime.of(9, 30), LocalTime.of(11, 0)), due("Meet @fri@9:30-11"))
        assertEquals(QuickDue(today.plusDays(1), LocalTime.of(9, 0), LocalTime.of(14, 0)), due("Meet @9am-2pm"))
        assertNull(due("Meet @14-"))
        assertNull(due("Meet @14-xx"))
        val dashed = ShortDateFormat(dayFirst = true, separator = '-')
        assertNull(due("Trip @12-11", shortDate = dashed)?.time)
        assertEquals(LocalTime.of(15, 0), due("Meet @14-15", shortDate = dashed)?.endTime)
    }

    @Test
    fun `calendar and list names match exactly, by unique prefix or quoted`() {
        assertEquals(errands, parse("Stamps +ERRANDS").list)
        assertEquals("Stamps", parse("Stamps +Errands").title)
        assertEquals(work, parse("+work").list)
        assertEquals(workshop, parse("+works").list)
        assertEquals(errands, parse("+err").list)
        assertEquals(household, parse("+shared").list)
        assertEquals(household, parse("+sharedhousehold").list)
        assertNull(parse("+e").list)
        assertNull(parse("+sh").list)
        assertNull(parse("+wor").list)
        assertNull(parse("Call +garden").list)
        val twins = listOf(TestList(10, "Inbox"), TestList(11, "inbox"))
        assertNull(parse("+inbox", lists = twins).list)
        assertNull(parse("+\"Inbox\"", lists = twins).list)
        val result = parse("Fix tap +\"shared household\" @tomorrow")
        assertEquals(household, result.list)
        assertEquals("Fix tap", result.title)
        assertEquals(QuickToken(8, 27, QuickToken.Kind.LIST), result.tokens.first())
        assertNull(parse("+\"Shared\" x").list)
        assertNull(parse("+\"Shared household x").list)
        assertNull(parse("+\"Shared household\"x").list)
        assertNull(parse("+\"\"").list)
    }

    @Test
    fun `translated keywords and collision detection`() {
        val germanWords =
            QuickAddKeywords.English +
                QuickAddKeywords.fromTranslations { name ->
                    mapOf(
                        QuickAddKeywords.TOMORROW to "morgen",
                        QuickAddKeywords.weekdayName(DayOfWeek.FRIDAY) to "freitag, fr",
                        QuickAddKeywords.DAYS to "t",
                    )[name]
                }
        assertEquals(today.plusDays(1), parse("@morgen", keywords = germanWords).due?.date)
        assertEquals(LocalDate.of(2026, 12, 4), parse("@Fr", keywords = germanWords).due?.date)
        assertEquals(LocalDate.of(2026, 11, 30), parse("@3t", keywords = germanWords).due?.date)
        assertEquals(today.plusDays(1), parse("@tomorrow", keywords = germanWords).due?.date)
        assertEquals(listOf("morgen", "x"), QuickAddKeywords.words(" Morgen , ,next week,x ").toList())
        assertEquals(emptySet<String>(), QuickAddKeywords.English.collisions())
        val clash =
            QuickAddKeywords.English +
                QuickAddKeywords.fromTranslations { name ->
                    mapOf(QuickAddKeywords.TODAY to "mon", QuickAddKeywords.WEEKS to "m")[name]
                }
        assertEquals(setOf("mon", "m"), clash.collisions())
    }
}
