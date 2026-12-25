package app.jwhabits.ui

import app.jwhabits.R
import app.jwhabits.domain.Lamp

/** 油の量に合った炎の絵。今日の画面とウィジェットで共通。 */
fun flameRes(oil: Int): Int = when (Lamp.level(oil)) {
    0 -> R.drawable.ic_flame_0
    1 -> R.drawable.ic_flame_1
    2 -> R.drawable.ic_flame_2
    else -> R.drawable.ic_flame_3
}
