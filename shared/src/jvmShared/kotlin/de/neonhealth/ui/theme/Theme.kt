package de.neonhealth.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import de.neonhealth.model.ThemeMode

/** Farben des Neon-Stils (Variante B aus der Design-Vorschau). */
@Immutable
data class NeonColors(
    val dark: Boolean,
    val bg: Color,
    val side: Color,
    val card: Color,
    val card2: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accent2: Color,
    val border: Color,
    val track: Color,
    val deep: Color,
    val light: Color,
    val rem: Color,
    val wake: Color,
    val good: Color,
    val bad: Color,
    val warn: Color,
    val water: Color,
    val onAccent: Color,
)

val DarkNeon = NeonColors(
    dark = true,
    bg = Color(0xFF07070D), side = Color(0xFF0B0B14), card = Color(0xFF10101A), card2 = Color(0xFF171724),
    text = Color(0xFFECECFF), muted = Color(0xFF9A9AB8), accent = Color(0xFF22D3EE), accent2 = Color(0xFFF472B6),
    border = Color(0xFF262640), track = Color(0xFF1F1F33), deep = Color(0xFF6366F1), light = Color(0xFF22D3EE),
    rem = Color(0xFFF472B6), wake = Color(0xFFFACC15), good = Color(0xFF4ADE80), bad = Color(0xFFFB7185),
    warn = Color(0xFFFACC15), water = Color(0xFF22D3EE), onAccent = Color(0xFF07070D),
)

val LightNeon = NeonColors(
    dark = false,
    bg = Color(0xFFEEF0F7), side = Color(0xFFE6E8F1), card = Color(0xFFFFFFFF), card2 = Color(0xFFF6F7FB),
    text = Color(0xFF111127), muted = Color(0xFF5B5B7A), accent = Color(0xFF0891B2), accent2 = Color(0xFFDB2777),
    border = Color(0xFFD6D8E6), track = Color(0xFFE3E5EF), deep = Color(0xFF6366F1), light = Color(0xFF0891B2),
    rem = Color(0xFFDB2777), wake = Color(0xFFEAB308), good = Color(0xFF16A34A), bad = Color(0xFFE11D48),
    warn = Color(0xFFB45309), water = Color(0xFF0891B2), onAccent = Color(0xFFFFFFFF),
)

val LocalNeon = staticCompositionLocalOf { DarkNeon }

/** Schrift für Zahlen (Festbreite, wie in der Vorschau). */
val NumFont: FontFamily = FontFamily.Monospace

object Neon {
    val c: NeonColors @Composable get() = LocalNeon.current
}

@Composable
fun NeonTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val c = if (dark) DarkNeon else LightNeon
    val scheme = if (dark) darkColorScheme(
        primary = c.accent, onPrimary = c.onAccent, secondary = c.accent2, background = c.bg, onBackground = c.text,
        surface = c.card, onSurface = c.text, surfaceVariant = c.card2, onSurfaceVariant = c.muted, outline = c.border,
        surfaceContainer = c.card, surfaceContainerHigh = c.card2, surfaceContainerLow = c.card, error = c.bad,
    ) else lightColorScheme(
        primary = c.accent, onPrimary = c.onAccent, secondary = c.accent2, background = c.bg, onBackground = c.text,
        surface = c.card, onSurface = c.text, surfaceVariant = c.card2, onSurfaceVariant = c.muted, outline = c.border,
        surfaceContainer = c.card, surfaceContainerHigh = c.card2, surfaceContainerLow = c.card, error = c.bad,
    )
    CompositionLocalProvider(LocalNeon provides c) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
