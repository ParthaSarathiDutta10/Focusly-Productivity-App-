package com.focusly.app.core.designsystem

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0E1118)
val Card = Color(0xFF1B1E27)
val CardRaised = Color(0xFF292C37)
val Purple = Color(0xFFCCB9FF)
val Blue = Color(0xFF9FC4FF)
val Peach = Color(0xFFF5BE89)
val Rose = Color(0xFFFF6980)
val TextPrimary = Color(0xFFE6E3EF)
val TextMuted = Color(0xFFA7A3B7)

@Composable
fun FocuslyTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme =
      darkColorScheme(
        primary = Purple,
        onPrimary = Color(0xFF29154A),
        secondary = Blue,
        tertiary = Peach,
        background = Bg,
        surface = Card,
        onBackground = TextPrimary,
        onSurface = TextPrimary,
        surfaceVariant = CardRaised,
        onSurfaceVariant = TextMuted,
        error = Rose,
      ),
    typography =
      Typography(
        titleLarge =
          TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 23.sp,
          ),
        titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp),
        bodyLarge = TextStyle(fontSize = 16.sp),
        bodyMedium = TextStyle(fontSize = 14.sp),
        labelSmall = TextStyle(fontSize = 10.sp, letterSpacing = .6.sp),
      ),
    content = content,
  )
}
