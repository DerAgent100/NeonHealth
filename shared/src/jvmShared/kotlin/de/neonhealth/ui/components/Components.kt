package de.neonhealth.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.neonhealth.ui.theme.Neon
import de.neonhealth.ui.theme.NumFont

val CardShape = RoundedCornerShape(10.dp)

@Composable
fun NeonCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    borderColor: Color? = null,
    background: Color? = null,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Neon.c
    Column(
        modifier
            .clip(CardShape)
            .background(background ?: c.card)
            .border(BorderStroke(1.dp, borderColor ?: c.border), CardShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color? = null) {
    Text(
        text.uppercase(), modifier = modifier, color = color ?: Neon.c.muted,
        fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.3.sp,
    )
}

@Composable
fun SectionTitle(text: String) {
    Label(text, Modifier.padding(start = 2.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
fun Num(text: String, size: TextUnit = 24.sp, color: Color? = null) {
    Text(text, fontFamily = NumFont, fontWeight = FontWeight.Bold, fontSize = size, color = color ?: Neon.c.text)
}

@Composable
fun UnitText(text: String) {
    Text(" $text", fontSize = 13.sp, color = Neon.c.muted)
}

/** Zahl + Einheit in einer Zeile. */
@Composable
fun ValueRow(value: String, unit: String = "", size: TextUnit = 24.sp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Num(value, size)
        if (unit.isNotEmpty()) Text(" $unit", fontSize = 13.sp, color = Neon.c.muted, modifier = Modifier.padding(bottom = 3.dp))
    }
}

@Composable
fun Sub(text: String, modifier: Modifier = Modifier, color: Color? = null, align: TextAlign? = null) {
    Text(text, modifier = modifier, fontSize = 12.sp, color = color ?: Neon.c.muted, lineHeight = 17.sp, textAlign = align)
}

@Composable
fun Body(text: String, modifier: Modifier = Modifier, color: Color? = null, weight: FontWeight? = null) {
    Text(text, modifier = modifier, fontSize = 14.sp, color = color ?: Neon.c.text, fontWeight = weight)
}

/** Kopfzeile mit Zurück-Knopf. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> kotlin.Unit = {}) {
    val c = Neon.c
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(c.card)
                    .border(1.dp, c.border, RoundedCornerShape(10.dp)).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Text("‹", color = c.text, fontSize = 20.sp) }
            Spacer(Modifier.width(10.dp))
        }
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.text, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Umschalter wie "Tag | Woche | Monat | Jahr". */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> kotlin.Unit, modifier: Modifier = Modifier) {
    val c = Neon.c
    Row(
        modifier.fillMaxWidth().clip(CardShape).background(c.card).border(1.dp, c.border, CardShape).padding(3.dp),
    ) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) c.accent else Color.Transparent)
                    .clickable { onSelect(o) }.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label(o), fontSize = 13.sp, color = if (on) c.onAccent else c.muted, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun NeonSwitch(checked: Boolean, onChange: (Boolean) -> kotlin.Unit) {
    val c = Neon.c
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAccent, checkedTrackColor = c.accent, checkedBorderColor = c.accent,
            uncheckedThumbColor = c.muted, uncheckedTrackColor = c.track, uncheckedBorderColor = c.border,
        ),
    )
}

@Composable
fun Chip(text: String, selected: Boolean = false, color: Color? = null, onClick: () -> kotlin.Unit) {
    val c = Neon.c
    val col = color ?: c.accent
    Box(
        Modifier.clip(RoundedCornerShape(999.dp))
            .background(if (selected) col.copy(alpha = 0.12f) else Color.Transparent)
            .border(1.dp, if (selected) col else c.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 7.dp),
    ) { Text(text, fontSize = 13.sp, color = if (selected) col else c.muted) }
}

/** Status-Plakette wie "● OSC aktiv". */
@Composable
fun StatusPill(text: String, color: Color? = null) {
    val c = Neon.c
    val col = color ?: c.accent
    Row(
        Modifier.clip(RoundedCornerShape(999.dp)).background(col.copy(alpha = 0.13f)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(col))
        Spacer(Modifier.width(6.dp))
        Text(text, fontSize = 11.sp, color = col, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> kotlin.Unit) {
    val c = Neon.c
    Box(
        modifier.fillMaxWidth()
            .then(if (c.dark && enabled) Modifier.shadow(10.dp, CardShape, ambientColor = c.accent, spotColor = c.accent) else Modifier)
            .clip(CardShape).background(if (enabled) c.accent else c.track)
            .clickable(enabled = enabled, onClick = onClick).padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) c.onAccent else c.muted, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, color: Color? = null, onClick: () -> kotlin.Unit) {
    val c = Neon.c
    val col = color ?: c.text
    Box(
        modifier.fillMaxWidth().clip(CardShape).border(1.dp, if (color != null) col else c.border, CardShape)
            .background(if (color != null) col.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = col, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
}

@Composable
fun NeonField(
    value: String,
    onChange: (String) -> kotlin.Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    number: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    placeholder: String = "",
) {
    val c = Neon.c
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder, color = c.muted) }) else null,
        modifier = modifier.fillMaxWidth(), singleLine = singleLine, minLines = minLines,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = when {
            password -> KeyboardType.Password
            number -> KeyboardType.Decimal
            else -> KeyboardType.Text
        }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedLabelColor = c.accent,
            unfocusedLabelColor = c.muted, cursorColor = c.accent, focusedTextColor = c.text, unfocusedTextColor = c.text,
            focusedContainerColor = c.card2, unfocusedContainerColor = c.card2,
        ),
    )
}

/** Fortschrittsring mit Inhalt in der Mitte. */
@Composable
fun Ring(progress: Float, size: Dp, stroke: Dp = 7.dp, color: Color? = null, content: @Composable BoxScope.() -> kotlin.Unit = {}) {
    val c = Neon.c
    val col = color ?: c.accent
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val inset = sw / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw)
            val tl = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(c.track, 0f, 360f, false, tl, arcSize, style = Stroke(sw))
            drawArc(col, -90f, 360f * progress.coerceIn(0f, 1f), false, tl, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Kleines quadratisches Symbolfeld (für Listen). */
@Composable
fun IconBox(icon: String, tint: Color? = null) {
    val c = Neon.c
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background((tint ?: c.card2).let { if (tint != null) it.copy(alpha = 0.13f) else it }),
        contentAlignment = Alignment.Center,
    ) { Text(icon, fontSize = 15.sp, color = tint ?: c.text) }
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Neon.c.border))
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}
