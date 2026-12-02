package app.jwhabits.domain

import app.jwhabits.data.AppDatabase
import java.time.LocalDate
import java.time.YearMonth

/** 一覧に出す1件。資料・単位の名前まで解決済み。 */
data class NoteItem(
    val id: Long,
    val materialId: Long,
    val habitId: Long,
    val round: Int,
    val unitIndex: Int?,
    val date: LocalDate,
    /** 「ヨナ書 1章」「研究 12」。数を決めない資料は資料の題名 */
    val title: String,
    val text: String,
    val updatedAt: Long = 0,
)

/** 一覧の絞り込み。habitId が null なら全部。 */
enum class NoteFilter(val label: String, val habitId: Long?) {
    ALL("すべて", null),
    BIBLE("聖書通読", AppDatabase.HABIT_BIBLE_READING),
    STUDY("個人研究", AppDatabase.HABIT_STUDY),
}

data class NoteMonth(val month: YearMonth, val items: List<NoteItem>)

/** 「ひとこと」の決まりと、一覧の絞り込み・検索・月ごとのまとめ（画面に依存しない）。 */
object NoteList {
    const val MAX_LENGTH = 60

    /** 前後の空白を除いて 60 字まで。空なら保存せず削除の扱い。 */
    fun normalize(text: String): String = text.trim().take(MAX_LENGTH)

    fun filter(items: List<NoteItem>, filter: NoteFilter, query: String): List<NoteItem> {
        val q = query.trim()
        return items.filter { n ->
            (filter.habitId == null || n.habitId == filter.habitId) &&
                (q.isEmpty() || n.text.contains(q, ignoreCase = true) || n.title.contains(q, ignoreCase = true))
        }
    }

    /** 新しい順に並べ、月ごとにまとめる（月も新しい順）。 */
    fun groupByMonth(items: List<NoteItem>): List<NoteMonth> =
        items.sortedWith(compareByDescending<NoteItem> { it.date }.thenByDescending { it.updatedAt }.thenByDescending { it.id })
            .groupBy { YearMonth.from(it.date) }
            .map { (m, list) -> NoteMonth(m, list) }

    private const val WEEKDAYS = "月火水木金土日"

    /** 「12/2（火）」 */
    fun dayLabel(d: LocalDate): String = "${d.monthValue}/${d.dayOfMonth}（${WEEKDAYS[d.dayOfWeek.value - 1]}）"

    /** 「2026年12月」 */
    fun monthLabel(m: YearMonth): String = "${m.year}年${m.monthValue}月"

    /** 「12月2日」（数を決めない資料のメモの題に付ける） */
    fun shortJa(d: LocalDate): String = "${d.monthValue}月${d.dayOfMonth}日"

    /** 「2025/3/4」 */
    fun slashDate(d: LocalDate): String = "${d.year}/${d.monthValue}/${d.dayOfMonth}"

    /** スナックバーに足す「前回：…」。長いときは切る。 */
    fun snackbarSuffix(previous: String?, max: Int = 24): String? {
        val t = previous?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return " ・ 前回：" + if (t.length > max) t.take(max) + "…" else t
    }
}
