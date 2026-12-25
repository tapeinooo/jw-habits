package app.jwhabits

import app.jwhabits.domain.Lamp
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LampTest {
    // 2026-11-07 は土曜
    private val sat = LocalDate.of(2026, 11, 7)
    private val today = LocalDate.of(2026, 11, 13)
    private fun ago(back: Int) = today.minusDays(back.toLong())

    @Test fun noRecordsIsZero() {
        assertEquals(0, Lamp.bible(emptyMap(), today))
        assertEquals(0, Lamp.study(emptySet(), today))
    }

    @Test fun todayUnreadDoesNotReduce() {
        assertEquals(3, Lamp.bible(mapOf(ago(1) to 3), today))
    }

    @Test fun yesterdayUnreadReducesByOne() {
        assertEquals(2, Lamp.bible(mapOf(ago(2) to 3), today))
    }

    @Test fun weekendReadingLastsUntilFriday() {
        val read = mapOf(sat to 3, sat.plusDays(1) to 3)
        assertEquals(6, Lamp.bible(read, sat.plusDays(1)))
        assertEquals(1, Lamp.bible(read, sat.plusDays(7))) // 金曜まで読まず、次の土曜の朝
    }

    @Test fun studyTwiceAWeekNeverRunsOut() {
        val wed = sat.plusDays(4)
        val marks = (0L..5L).flatMap { listOf(wed.plusWeeks(it), wed.plusWeeks(it).plusDays(3)) }.toSet()
        val daily = (0L until 42L).map { Lamp.study(marks, wed.plusDays(it)) }
        assertTrue(daily.all { it > 0 })
        daily.drop(7).forEachIndexed { i, oil -> assertTrue(oil >= daily[i]) }
    }

    @Test fun cappedAtSeven() {
        assertEquals(7, Lamp.study(setOf(ago(2), ago(1), ago(0)), today))
    }

    @Test fun flooredAtZeroAfterLongGap() {
        assertEquals(0, Lamp.bible(mapOf(ago(30) to 3), today))
        assertEquals(1, Lamp.bible(mapOf(ago(30) to 3, today to 1), today))
    }

    @Test fun manyChaptersCountAsThree() {
        assertEquals(3, Lamp.bible(mapOf(today to 50), today))
    }

    @Test fun futureDatesAreIgnored() {
        assertEquals(0, Lamp.bible(mapOf(today.plusDays(1) to 3), today))
        assertEquals(1, Lamp.bible(mapOf(today to 1, today.plusDays(1) to 3), today))
    }

    @Test fun backDatedRecordChangesResult() {
        val before = mapOf(today to 1)
        assertEquals(1, Lamp.bible(before, today))
        assertEquals(2, Lamp.bible(before + (ago(1) to 1), today))
    }

    @Test fun levelBoundaries() {
        assertEquals(listOf(0, 1, 1, 2, 2, 3, 3), listOf(0, 1, 2, 3, 5, 6, 7).map(Lamp::level))
    }

    @Test fun labels() {
        assertEquals("種火", Lamp.label(0))
        assertEquals("あと3日分", Lamp.label(3))
    }
}
