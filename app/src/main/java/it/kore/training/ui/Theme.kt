package it.kore.training.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object K {
    val Bg = Color(0xFF110D14)
    val Surface = Color(0xFF1C1720)
    val Surface2 = Color(0xFF28212E)
    val Line = Color(0xFF3A3140)
    val Accent = Color(0xFFF2B544)
    val Accent2 = Color(0xFFFF7A30)
    val Text = Color(0xFFF6F1EA)
    val Muted = Color(0xFFB9AEBD)
    val Good = Color(0xFF7FD6A4)
    val Warn = Color(0xFFFFC23D)
    val Bad = Color(0xFFFF8A80)
    val Blue = Color(0xFF4DA3FF)

    val accentGradient = Brush.linearGradient(listOf(Color(0xFFD98F1F), Color(0xFFFFD27A), Color(0xFFE9A23B)))
    val heroGradient = Brush.verticalGradient(listOf(Color(0xFF2A1C14), Bg))
}

private val scheme = darkColorScheme(
    primary = K.Accent,
    onPrimary = Color.Black,
    secondary = K.Accent2,
    onSecondary = Color.Black,
    background = K.Bg,
    onBackground = K.Text,
    surface = K.Surface,
    onSurface = K.Text,
    surfaceVariant = K.Surface2,
    onSurfaceVariant = K.Muted,
    surfaceContainer = K.Surface,
    surfaceContainerHigh = K.Surface2,
    surfaceContainerHighest = K.Surface2,
    outline = K.Line,
    error = K.Bad
)

val Serif = FontFamily.Serif

private val base = Typography()
private val typography = Typography(
    displaySmall = base.displaySmall.copy(fontFamily = Serif, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontFamily = Serif, fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontFamily = Serif, fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Bold),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
)

val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)

@Composable
fun KoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
