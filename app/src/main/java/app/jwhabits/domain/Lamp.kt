package app.jwhabits.domain

import java.time.LocalDate

/**
 * 「ともしび」：油のあるランプ。油は0〜[MAX]（日分）。
 * 保存はせず、記録からいつも計算し直す。
 */
object Lamp {
    const val MAX = 7
    const val BIBLE_DAILY_MAX = 3
    const val STUDY_GAIN = 3

    /**
     * 最初の記録の日から今日まで順にたどる。記録のある日は増え、ない過去の日は1減る。
     * 今日はまだ終わっていないので、記録がなくても減らさない。今日より先の記録は見ない。
     */
    fun oil(gains: Map<LocalDate, Int>, today: LocalDate): Int {
        var day = gains.keys.filter { !it.isAfter(today) }.minOrNull() ?: return 0
        var oil = 0
        while (!day.isAfter(today)) {
            val gain = gains[day]
            if (gain != null) oil = minOf(MAX, oil + gain)
            else if (day.isBefore(today)) oil = maxOf(0, oil - 1)
            day = day.plusDays(1)
        }
        return oil
    }

    /** 通読：その日の章の数（多くても[BIBLE_DAILY_MAX]）だけ増える。 */
    fun bible(chapters: Map<LocalDate, Int>, today: LocalDate): Int =
        oil(chapters.mapValues { minOf(it.value, BIBLE_DAILY_MAX) }, today)

    /** 研究：「研究した」日は[STUDY_GAIN]増える。 */
    fun study(days: Set<LocalDate>, today: LocalDate): Int =
        oil(days.associateWith { STUDY_GAIN }, today)

    /** 炎の大きさ（0＝種火、1＝小、2＝中、3＝明るい）。 */
    fun level(oil: Int): Int = when {
        oil <= 0 -> 0
        oil <= 2 -> 1
        oil <= 5 -> 2
        else -> 3
    }

    fun label(oil: Int): String = if (oil <= 0) "種火" else "あと${oil}日分"
}
