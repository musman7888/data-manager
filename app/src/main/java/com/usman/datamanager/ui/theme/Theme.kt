package com.usman.datamanager.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object DM {
    val Bg = Color(0xFF060A13)
    val Card = Color(0xFF0F172A)
    val Card2 = Color(0xFF131D38)
    val Nav = Color(0xF00C1324)
    val Stroke = Color(0x1FFFFFFF)
    val Cyan = Color(0xFF22D3EE)
    val Blue = Color(0xFF6366F1)
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFF472B6)
    val Mint = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
    val Rose = Color(0xFFFB7185)
    val TextHi = Color(0xFFF1F5F9)
    val TextMid = Color(0xFF94A3B8)
    val TextLo = Color(0xFF64748B)
    val OnBrand = Color(0xFF050912)
    val Brand: Brush get() = Brush.linearGradient(listOf(Cyan, Blue, Violet))
}

private val DMTypography = Typography(
    displayLarge = TextStyle(fontSize = 54.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp, lineHeight = 58.sp),
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
)

@Composable
fun DataManagerTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = DM.Cyan,
        onPrimary = DM.OnBrand,
        secondary = DM.Violet,
        tertiary = DM.Pink,
        background = DM.Bg,
        onBackground = DM.TextHi,
        surface = DM.Card,
        onSurface = DM.TextHi,
        surfaceVariant = DM.Card2,
        onSurfaceVariant = DM.TextMid,
        surfaceContainerHigh = DM.Card2,
        error = DM.Rose,
        outline = DM.Stroke,
    )
    MaterialTheme(colorScheme = scheme, typography = DMTypography) {
        CompositionLocalProvider(LocalContentColor provides DM.TextHi, content = content)
    }
}
