package de.neonhealth.ui.start

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import de.neonhealth.AppContainer
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")
private val dateFormat = DateTimeFormatter.ofPattern("dd.MM")
private val cyan = Color(0xFF00EDFA)
private val pink = Color(0xFFFA4766)
private val white = Color(0xFFF4FAFF)

/** Eigenständige Anzeige in der App. Die Koordinaten beziehen sich auf das Band-Display. */
@Composable
fun CoreHackerDial(app: AppContainer, tick: Long, modifier: Modifier, demo: Boolean = false) {
    val data by app.store.data.collectAsState()
    val live by app.live.collectAsState()
    val infoFlow = remember(app) { app.hooks.bandInfo }
    val band by infoFlow.collectAsState()
    val connection by app.bandStatus.collectAsState()
    val time = Instant.ofEpochMilli(tick).atZone(ZoneId.systemDefault())
    val date = time.toLocalDate().toString()
    val day = remember(data, date) { data.healthDays.lastOrNull { it.date == date } }
    val samples = day?.hrSamples.orEmpty()
    val heart = displayedPulse(live?.takeIf { it.freshAt(tick) }, samples)
    val battery = if (demo) 80 else band.battery.takeIf {
        connection == de.neonhealth.platform.BandStatus.CONNECTED && it in 0..100
    }
    val hour = if (demo) "10:08" else time.format(clockFormat)
    val steps = if (demo) "7645" else day?.steps?.toString() ?: "–"
    val bpm = if (demo) "97" else heart?.bpm?.toString() ?: "–"
    val calories = if (demo) "328" else day?.kcal?.toInt()?.toString() ?: "–"
    val km = if (demo) "3.66" else day?.distanceM?.let { String.format(Locale.GERMAN, "%.2f", it / 1000) } ?: "–"
    val measure = rememberTextMeasurer(cacheSize = 32)
    Canvas(modifier.aspectRatio(196f / 374f).semantics {
        contentDescription = "Core Hacker, $hour, $steps Schritte, Puls $bpm, $calories kcal, $km km"
    }) {
        scale(size.width / 196f, size.height / 374f, Offset.Zero) {
            fun label(s: String, x: Int, y: Int, font: Int, color: Color = white, bold: Boolean = false) {
                val layout = measure.measure(AnnotatedString(s), style = TextStyle(
                    fontSize = font.sp, color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
                ), density = Density(1f), softWrap = false)
                drawText(layout, topLeft = Offset(x - layout.size.width / 2f, y - layout.size.height / 2f))
            }
            fun frame(x: Int, y: Int, w: Int, h: Int, cut: Int, tone: Color = cyan) {
                val a = x.toFloat(); val b = y.toFloat(); val r = a + w; val d = b + h
                val p = Path().apply {
                    moveTo(a + cut, b); lineTo(r - cut, b); lineTo(r, b + cut)
                    lineTo(r, d - cut); lineTo(r - cut, d); lineTo(a + cut, d)
                    lineTo(a, d - cut); lineTo(a, b + cut); close()
                }
                drawPath(p, Color(0xFF031126))
                drawPath(p, tone.copy(alpha = .5f), style = Stroke(1f))
            }
            drawRoundRect(Color(0xFF020C1C), size = Size(196f,374f), cornerRadius = CornerRadius(19f))
            frame(11,28,173,51,17)
            for (sign in listOf(-1, 1)) {
                drawPath(Path().apply {
                    moveTo(98f,19f); lineTo(98f + 24*sign,4f); lineTo(98f + 16*sign,14f)
                    lineTo(98f + 10*sign,13f); lineTo(98f,22f); close()
                }, cyan)
            }
            label("☀",33,52,24,Color(0xFFFFCF57))
            label(if (demo) "24°C" else "–°C",73,48,17)
            label(if (demo) "SNY DT" else "Wetter",73,65,10)
            label(if (demo) "10-18" else time.format(dateFormat),146,48,17,cyan)
            label(if (demo) "FRI" else listOf("MO","DI","MI","DO","FR","SA","SO")[time.dayOfWeek.value-1],146,66,13)
            frame(6,84,184,68,22)
            label(hour,87,115,46,white,true)
            label(if (demo) "36" else time.second.toString().padStart(2,'0'),164,126,17,cyan,true)
            repeat(10) { i ->
                val x = 43f+i*11
                drawLine(if (i < (if (demo) 6 else time.second / 6)) cyan else Color(0xFF164457),
                    Offset(x,151f), Offset(x+5,145f), 6f)
            }
            frame(7,159,87,98,12)
            frame(102,159,87,98,12)
            drawCircle(cyan, 2.5f, Offset(55f,170f))
            drawPath(Path().apply {
                moveTo(42f,177f); lineTo(46f,173f); lineTo(53f,175f); lineTo(58f,180f); lineTo(62f,176f)
                moveTo(53f,175f); lineTo(48f,182f); lineTo(54f,185f); lineTo(51f,191f)
                moveTo(48f,182f); lineTo(43f,188f); lineTo(38f,185f)
            },cyan,style=Stroke(2.5f,cap=StrokeCap.Round))
            label("♥",146,181,20,pink)
            label(steps,50,203,18)
            label(bpm,146,203,18)
            label(if (demo) "Steps" else "Schritte",50,219,11,pink)
            label("Bpm",146,219,11,pink)
            val values = if (demo) listOf(75,77,74,78,91,73,80,74,76,97) else samples.takeLast(15).map { it.bpm }
            val peak = values.maxOrNull() ?: 0
            val low = values.minOrNull() ?: 0
            fun point(i: Int) = Offset(112f + i*65f/(values.size-1).coerceAtLeast(1),
                247f - 18f*(values[i]-low)/(peak-low).coerceAtLeast(1))
            for (i in 1 until values.size) drawLine(pink, point(i-1), point(i),1.3f)
            repeat(17) { i ->
                val x = 18f+i*4
                drawLine(if (i*10000 < (steps.toLongOrNull() ?: 0)*17) cyan else Color(0xFF164457),
                    Offset(x,246f),Offset(x,235f),2f)
            }
            frame(7,263,87,92,14)
            drawCircle(Color(0xFF193950),31f,Offset(50f,309f),style=Stroke(4f))
            if (battery != null) drawArc(cyan,-90f,battery*3.6f,false,Offset(19f,278f),Size(62f,62f),style=Stroke(4f))
            label("ϟ",50,300,17,cyan,true)
            label(battery?.let { "$it%" } ?: "–",50,318,15)
            frame(100,263,89,37,8)
            frame(100,304,89,45,9)
            drawPath(Path().apply {
                moveTo(116f,291f); quadraticBezierTo(108f,286f,116f,277f); lineTo(117f,282f)
                lineTo(120f,273f); quadraticBezierTo(132f,290f,116f,291f)
            },Color(0xFFFF8B27))
            label(calories,151,276,15)
            label("Kcal",145,291,10,pink)
            drawCircle(cyan,6f,Offset(173f,322f),style=Stroke(2f))
            drawCircle(cyan,2f,Offset(173f,322f))
            label(km,134,320,16)
            label("Km",145,337,10,pink)
            label("▲",98,360,9,cyan)
        }
    }
}
