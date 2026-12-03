package com.aihub.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GoldColor = Color(0xFFD4AF37)
val SilverColor = Color(0xFFC0C0C0)
val PanelColor = Color(0xFF121212)
val Panel2Color = Color(0xFF1C1C1C)
val LineColor = Color(0xFF3A3A3A)
val TextColor = Color(0xFFEDEDED)

@Composable
fun AppTheme(gold: Boolean, content: @Composable () -> Unit) {
    val accent = if (gold) GoldColor else SilverColor
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = Color.Black,
        secondary = SilverColor,
        background = Color.Black,
        onBackground = TextColor,
        surface = PanelColor,
        onSurface = TextColor,
        surfaceVariant = Panel2Color,
        onSurfaceVariant = SilverColor,
        outline = LineColor,
        error = Color(0xFFFF6B6B)
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
