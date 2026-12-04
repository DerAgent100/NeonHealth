package de.neonhealth.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.model.SleepStage
import de.neonhealth.ui.theme.Neon
import de.neonhealth.ui.theme.NumFont
import java.time.LocalDate
import java.time.YearMonth

/** Achsenbeschriftung unter einem Diagramm (gleichmäßig verteilt). */
@Composable
fun AxisLabels(labels: List<String>, modifier: Modifier = Modifier) {
    if (labels.isEmpty()) return
    Row(modifier.fillMaxWidth().padding(top = 4.dp)) {
        labels.forEach { Text(it, Modifier.weight(1f), fontSize = 10.sp, color = Neon.c.muted, textAlign = TextAlign.Center, maxLines = 1) }
    }
}

@Composable
fun EdgeLabels(left: String, right: String) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(left, fontSize = 10.sp, color = Neon.c.muted)
        Spacer(Modifier.weight(1f))
        Text(right, fontSize = 10.sp, color = Neon.c.muted)
    }
}

private fun DrawScope.linePath(values: List<Float?>, min: Float, max: Float, top: Float = 4f, bottom: Float = 4f): List<Path> {
    val paths = mutableListOf<Path>()
    var cur: Path? = null
    val n = values.size
    val span = (max - min).takeIf { it > 0f } ?: 1f
    values.forEachIndexed { i, v ->
        if (v == null) { cur = null; return@forEachIndexed }
        val x = if (n == 1) size.width / 2 else i * size.width / (n - 1)
        val y = top + (1 - (v - min) / span) * (size.height - top - bottom)
        if (cur == null) { cur = Path().also { it.moveTo(x, y); paths += it } } else cur!!.lineTo(x, y)
    }
    return paths
}

/** Einfache Linie (z. B. Puls-Verlauf). */
@Composable
fun Sparkline(values: List<Float?>, color: Color, modifier: Modifier = Modifier.fillMaxWidth().height(50.dp), width: Dp = 2.5.dp) {
    val present = values.filterNotNull()
    Canvas(modifier) {
        if (present.isEmpty()) return@Canvas
        val mn = present.min() - 2f; val mx = present.max() + 2f
        linePath(values, mn, mx).forEach {
            drawPath(it, color, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Mehrere Linien mit eigener Skalierung (Vergleich zweier Werte). */
@Composable
fun CompareChart(a: List<Float?>, b: List<Float?>, colorA: Color, colorB: Color, modifier: Modifier = Modifier.fillMaxWidth().height(130.dp)) {
    val c = Neon.c
    Canvas(modifier) {
        for (i in 0..2) {
            val y = 6f + i * (size.height - 12f) / 2
            drawLine(c.track, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        listOf(a to colorA, b to colorB).forEach { (vals, col) ->
            val p = vals.filterNotNull()
            if (p.size < 2) return@forEach
            linePath(vals, p.min(), p.max(), 8f, 8f).forEach {
                drawPath(it, col, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Balken (optional gestapelt), mit Ziel-Linie. */
@Composable
fun BarChart(
    stacks: List<List<Float>>,
    colors: List<Color>,
    modifier: Modifier = Modifier.fillMaxWidth().height(150.dp),
    goal: Float? = null,
    highlightLast: Boolean = false,
    highlightColor: Color? = null,
) {
    val c = Neon.c
    Canvas(modifier) {
        val n = stacks.size
        if (n == 0) return@Canvas
        val maxV = maxOf(stacks.maxOf { it.sum() }, goal ?: 0f, 1f) * 1.08f
        val slot = size.width / n
        val bw = (slot * 0.62f).coerceAtMost(40.dp.toPx())
        if (goal != null) {
            val y = size.height - goal / maxV * size.height
            drawLine(c.muted, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        }
        stacks.forEachIndexed { i, st ->
            var y = size.height
            val x = i * slot + (slot - bw) / 2
            st.forEachIndexed { j, v ->
                if (v <= 0f) return@forEachIndexed
                val h = v / maxV * size.height
                y -= h
                val col = if (highlightLast && i == n - 1 && st.size == 1) (highlightColor ?: c.accent2) else colors[j % colors.size]
                drawRoundRect(col, Offset(x, y + 1f), Size(bw, (h - 2f).coerceAtLeast(1f)), CornerRadius(3.dp.toPx()))
            }
        }
    }
}

/** Schlafverlauf einer Nacht als Stufenlinie. */
@Composable
fun Hypnogram(stages: List<SleepStage>, modifier: Modifier = Modifier.fillMaxWidth().height(130.dp)) {
    val c = Neon.c
    Row(modifier) {
        Column(Modifier.fillMaxHeight().padding(end = 6.dp), verticalArrangement = Arrangement.SpaceEvenly) {
            listOf("Wach", "REM", "Leicht", "Tief").forEach { Text(it, fontSize = 10.sp, color = c.muted) }
        }
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            if (stages.isEmpty()) return@Canvas
            val start = stages.first().start.toFloat(); val end = stages.last().end.toFloat()
            val span = (end - start).coerceAtLeast(1f)
            val row = size.height / 4
            fun level(stage: Int) = when (stage) { 0 -> 0; 3 -> 1; 1 -> 2; else -> 3 }
            for (i in 0..3) drawLine(c.track, Offset(0f, row * i + row / 2), Offset(size.width, row * i + row / 2), 1.dp.toPx())
            val path = Path()
            stages.forEachIndexed { i, s ->
                val x1 = (s.start - start) / span * size.width
                val x2 = (s.end - start) / span * size.width
                val y = row * level(s.stage) + row / 2
                if (i == 0) path.moveTo(x1, y) else path.lineTo(x1, y)
                path.lineTo(x2, y)
            }
            drawPath(path, c.accent2, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))
        }
    }
}

/** Monatskalender, jeder Tag eingefärbt nach Score. */
@Composable
fun CalendarHeat(month: YearMonth, scoreFor: (LocalDate) -> Int?) {
    val c = Neon.c
    fun col(s: Int?): Color = when {
        s == null -> c.track
        s < 60 -> Color(0xFF3B3B5C)
        s < 75 -> c.deep
        s < 85 -> c.accent
        else -> c.good
    }
    val first = month.atDay(1)
    val offset = first.dayOfWeek.value - 1
    val cells = List(offset) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column {
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "D", "M", "D", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), fontSize = 10.sp, color = c.muted, textAlign = TextAlign.Center)
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp)).background(if (d == null) Color.Transparent else col(scoreFor(d))),
                        contentAlignment = Alignment.Center) {
                        if (d != null) {
                            val s = scoreFor(d)
                            Text("${d.dayOfMonth}", fontSize = 10.sp, fontFamily = NumFont,
                                color = if (s == null || s < 60) c.muted else Color(0xFF07070D))
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LegendItem(Color(0xFF3B3B5C), "< 60"); LegendItem(c.deep, "60–74"); LegendItem(c.accent, "75–84"); LegendItem(c.good, "85+")
        }
    }
}

@Composable
fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(5.dp))
        Text(text, fontSize = 11.sp, color = Neon.c.muted)
    }
}

/** Phasen-Leiste einer Nacht (kleine Kachel). */
@Composable
fun SleepBar(stages: List<SleepStage>, modifier: Modifier = Modifier.fillMaxWidth().height(10.dp)) {
    val c = Neon.c
    Canvas(modifier.clip(RoundedCornerShape(5.dp))) {
        if (stages.isEmpty()) { drawRect(c.track); return@Canvas }
        val start = stages.first().start.toFloat(); val span = (stages.last().end - stages.first().start).toFloat().coerceAtLeast(1f)
        stages.forEach { s ->
            val col = when (s.stage) { 0 -> c.wake; 2 -> c.deep; 3 -> c.rem; else -> c.light }
            val x = (s.start - start) / span * size.width
            val w = (s.end - s.start) / span * size.width
            drawRect(col, Offset(x, 0f), Size((w - 1.5f).coerceAtLeast(1f), size.height))
        }
    }
}
