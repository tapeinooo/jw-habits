package app.jwhabits.widget

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.unit.ColorProvider
import app.jwhabits.JwHabitsApp
import app.jwhabits.R
import app.jwhabits.domain.Lamp
import app.jwhabits.ui.Tab
import app.jwhabits.ui.flameRes
import kotlinx.coroutines.flow.first
import java.time.YearMonth

/**
 * 「今日の3つ」ウィジェット（1行）。
 * 左：聖書通読の次の章（シルバー）、中：今使っている資料の次（紺）、右：今月の奉仕時間とレッスンの数（透明）。
 * ラベルは出さず中身だけ。通読と研究は、まだの日は赤い点、済んだら「ともしび」の炎（続けているほど大きい）。背景の濃さは設定画面で。タップでそれぞれのタブを開く。
 */
class DailyWidget : GlanceAppWidget() {
    data class Data(
        val bibleDone: Boolean,
        val bibleBook: String,
        val bibleNumber: String,
        val studyDone: Boolean,
        val studyText: String,
        val studyNumber: String,
        val serviceMinutes: Long,
        val lessons: Int,
        val alphaBible: Float = 1f,
        val alphaStudy: Float = 1f,
        val alphaService: Float = 0f,
        val textScale: Float = 1f,
        val bibleOil: Int = 0,
        val studyOil: Int = 0,
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = WidgetData.app(context)
        val initial = load(app)
        provideContent {
            val d = rememberWidgetData(initial) { load(app) }
            CompositionLocalProvider(LocalTextScale provides d.textScale) {
            Row(
                modifier = GlanceModifier.fillMaxSize().padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tile(
                    done = d.bibleDone, bg = SILVER, fg = SILVER_INK, alpha = d.alphaBible,
                    big = d.bibleNumber, small = d.bibleBook, oil = d.bibleOil,
                    onClick = WidgetIntents.openApp(context, Tab.BIBLE.name),
                )
                Spacer(GlanceModifier.width(8.dp))
                Tile(
                    done = d.studyDone, bg = NAVY, fg = NAVY_INK, alpha = d.alphaStudy,
                    big = d.studyNumber, small = d.studyText, oil = d.studyOil,
                    onClick = WidgetIntents.openApp(context, Tab.STUDY.name),
                )
                Spacer(GlanceModifier.width(8.dp))
                Column(
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                        .background(ColorProvider(Color.Black.copy(alpha = d.alphaService))).cornerRadius(18.dp)
                        .padding(horizontal = 6.dp)
                        .clickable(WidgetIntents.openApp(context, Tab.SERVICE.name)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    T(hm(d.serviceMinutes), 30, WHITE, gravity = Gravity.CENTER_HORIZONTAL)
                    T("${d.lessons}件", 18, WHITE, gravity = Gravity.CENTER_HORIZONTAL)
                }
            }
            }
        }
    }

    private suspend fun load(app: JwHabitsApp): Data {
        val marks = WidgetData.todayMarks(app)
        val bible = WidgetData.bibleNext(app)
        val study = WidgetData.studyNext(app)
        val today = app.clock.today()
        val ym = YearMonth.from(today)
        val bibleOil = Lamp.bible(app.calendar.bibleChapters.first(), today)
        val studyOil = Lamp.study(app.calendar.studyDates.first(), today)
        val timer = WidgetData.timer(app)
        val lessons = app.db.serviceDao().getMonth(ym.toString())?.bibleStudies ?: 0
        val (bBook, bNum) = when {
            bible == null -> "" to ""
            bible.allDone -> "完読" to "✓"
            else -> splitNumber(bible.label)
        }
        val (sText, sNum) = when {
            study == null -> "資料を選ぶ" to ""
            study.allDone -> "完了" to "✓"
            study.countless -> study.material.title to ""
            else -> splitNumber(shortLabel(study.label))
        }
        return Data(
            marks.bible, bBook, bNum, marks.study, sText, sNum, timer.monthMinutes, lessons,
            WidgetStyle.get(app, WidgetStyle.Tile.BIBLE) / 100f,
            WidgetStyle.get(app, WidgetStyle.Tile.STUDY) / 100f,
            WidgetStyle.get(app, WidgetStyle.Tile.SERVICE) / 100f,
            WidgetStyle.textScale(app) / 100f,
            bibleOil, studyOil,
        )
    }

    companion object {
        private val siBook = Regex("""^聖書の\d+番目の書 ― (.+)$""")
        private val trailingNumber = Regex("""^(.*?)\s*(\d+)章?$""")

        /** 1行に収まるよう短くする（「聖書の3番目の書 ― レビ記」→「レビ記」）。 */
        fun shortLabel(label: String): String = siBook.matchEntire(label)?.groupValues?.get(1) ?: label

        /** 「創世記 4章」→（創世記, 4）、「研究 12」→（研究, 12）。番号がなければ（全体, ""）。 */
        fun splitNumber(label: String): Pair<String, String> =
            trailingNumber.matchEntire(label)?.let { it.groupValues[1] to it.groupValues[2] } ?: (label to "")

        /** 52時間30分 → "52:30"。 */
        fun hm(minutes: Long): String = "%d:%02d".format(minutes / 60, minutes % 60)

        private val SILVER = Color(0xFFC9CED6)
        private val SILVER_INK = Color(0xFF17202B)
        private val NAVY = Color(0xFF1C2E4A)
        private val NAVY_INK = Color(0xFFFFFFFF)
        private val WHITE = Color(0xFFFFFFFF)
    }
}

/** 文字の大きさの倍率（設定画面の「文字の大きさ」）。 */
private val LocalTextScale = compositionLocalOf { 1f }

/**
 * 文字。sp でも dp でもなく px で指定する（ランチャーがフォント倍率や表示サイズを拾い損ねても大きさが変わらないように）。
 * Glance の Text は sp しか使えないので、RemoteViews の TextView を直接使う。
 */
@Composable
private fun T(text: String, size: Int, color: Color, maxLines: Int = 1, gravity: Int = Gravity.START) {
    val ctx = LocalContext.current
    val scale = LocalTextScale.current
    val rv = RemoteViews(ctx.packageName, R.layout.widget_text).apply {
        setTextViewText(R.id.widget_text, text)
        // px で渡す：ランチャーが「表示サイズ」の倍率を拾い損ねても、文字の大きさが変わらないように。
        // px の値はこのアプリ側の（正しい）表示サイズで計算する。
        val px = size * scale * ctx.resources.displayMetrics.density
        setTextViewTextSize(R.id.widget_text, TypedValue.COMPLEX_UNIT_PX, px)
        setTextColor(R.id.widget_text, color.toArgb())
        setInt(R.id.widget_text, "setMaxLines", maxLines)
        setInt(R.id.widget_text, "setGravity", gravity or Gravity.CENTER_VERTICAL)
    }
    // 埋め込んだ View は大きさを決めないと高さいっぱいに広がるので、行の高さを明示する
    val h = (size * scale * 1.3f * maxLines).dp
    AndroidRemoteViews(rv, modifier = GlanceModifier.fillMaxWidth().height(h))
}

/**
 * 背景は設定した濃さのまま（済んでも薄くしない）。
 * まだ：右上に赤い点で注意。済んだ：右上にともしびの炎。文字は透過しない。
 * 番号があれば大きく、名前は上に小さく。番号がなければ名前を大きく。
 */
@Composable
private fun RowScope.Tile(
    done: Boolean, bg: Color, fg: Color, alpha: Float, big: String, small: String, oil: Int, onClick: Action,
) {
    // 文字は透過させない。背景が薄いときだけ壁紙の上で読める白にする
    val ink = if (alpha < 0.4f) Color.White else fg
    Box(
        modifier = GlanceModifier.defaultWeight().fillMaxHeight()
            .background(ColorProvider(bg.copy(alpha = alpha))).cornerRadius(18.dp)
            .clickable(onClick),
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (big.isNotEmpty()) {
                T(small, 16, ink)
                T(big, 32, ink)
            } else {
                T(small, 24, ink, maxLines = 2)
            }
        }
        Box(GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.TopEnd) {
            if (done) {
                Image(
                    provider = ImageProvider(flameRes(oil)), contentDescription = "済んだ ともしび ${Lamp.label(oil)}",
                    modifier = GlanceModifier.size((28 * LocalTextScale.current).dp),
                )
            } else {
                T("●", 16, ALERT, gravity = Gravity.END)
            }
        }
    }
}

private val ALERT = Color(0xFFFF4D4F)

class DailyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyWidget()
}
