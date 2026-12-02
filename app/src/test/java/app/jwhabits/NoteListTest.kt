package app.jwhabits

import app.jwhabits.domain.NoteFilter
import app.jwhabits.domain.NoteItem
import app.jwhabits.domain.NoteList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class NoteListTest {
    private fun n(id: Long, habit: Long, date: String, title: String, text: String, updated: Long = 0) =
        NoteItem(id, 1, habit, 1, 0, LocalDate.parse(date), title, text, updated)

    private val items = listOf(
        n(1, 1, "2026-11-30", "ヨナ書 1章", "逃げても神は追ってくる"),
        n(2, 2, "2026-12-02", "研究 12", "Jehovah is Close"),
        n(3, 1, "2026-12-02", "詩編 23章", "羊飼い", updated = 5),
        n(4, 1, "2026-10-15", "創世記 1章", "はじめに"),
        n(5, 2, "2026-12-02", "研究 3", "羊の声", updated = 9),
    )

    @Test fun filterByHabit() {
        assertEquals(5, NoteList.filter(items, NoteFilter.ALL, "").size)
        assertEquals(listOf(1L, 3L, 4L), NoteList.filter(items, NoteFilter.BIBLE, "").map { it.id })
        assertEquals(listOf(2L, 5L), NoteList.filter(items, NoteFilter.STUDY, "").map { it.id })
    }

    @Test fun searchIsCaseInsensitiveContains() {
        assertEquals(listOf(2L), NoteList.filter(items, NoteFilter.ALL, "jehovah").map { it.id })
        assertEquals(listOf(3L, 5L), NoteList.filter(items, NoteFilter.ALL, " 羊 ").map { it.id })
        assertEquals(listOf(5L), NoteList.filter(items, NoteFilter.STUDY, "羊").map { it.id })
        assertEquals(listOf(1L), NoteList.filter(items, NoteFilter.ALL, "ヨナ").map { it.id }) // 題名にも一致
        assertEquals(0, NoteList.filter(items, NoteFilter.ALL, "zzz").size)
    }

    @Test fun groupsByMonthNewestFirst() {
        val g = NoteList.groupByMonth(items)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 10)), g.map { it.month })
        // 同じ日は更新が新しい順、次に id の大きい順
        assertEquals(listOf(5L, 3L, 2L), g[0].items.map { it.id })
    }

    @Test fun labels() {
        assertEquals("12/2（水）", NoteList.dayLabel(LocalDate.of(2026, 12, 2)))
        assertEquals("2026年12月", NoteList.monthLabel(YearMonth.of(2026, 12)))
        assertEquals("12月2日", NoteList.shortJa(LocalDate.of(2026, 12, 2)))
        assertEquals("2025/3/4", NoteList.slashDate(LocalDate.of(2025, 3, 4)))
    }

    @Test fun normalizeTrimsAndCaps() {
        assertEquals("", NoteList.normalize("   "))
        assertEquals("a b", NoteList.normalize("  a b \n"))
        assertEquals(60, NoteList.normalize("あ".repeat(100)).length)
    }

    @Test fun snackbarSuffix() {
        assertNull(NoteList.snackbarSuffix(null))
        assertNull(NoteList.snackbarSuffix("  "))
        assertEquals(" ・ 前回：短い", NoteList.snackbarSuffix("短い"))
        assertEquals(" ・ 前回：" + "あ".repeat(24) + "…", NoteList.snackbarSuffix("あ".repeat(30)))
    }
}
