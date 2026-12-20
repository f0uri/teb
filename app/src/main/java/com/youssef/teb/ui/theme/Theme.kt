package com.youssef.teb.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class YtPalette(
    val bg: Color,
    val surface: Color,
    val chip: Color,
    val chipSel: Color,
    val chipSelText: Color,
    val text: Color,
    val dim: Color,
    val red: Color,
    val divider: Color,
    val field: Color
)

val DarkPalette = YtPalette(
    bg = Color(0xFF0F0F0F),
    surface = Color(0xFF212121),
    chip = Color(0xFF272727),
    chipSel = Color(0xFFF1F1F1),
    chipSelText = Color(0xFF0F0F0F),
    text = Color(0xFFF1F1F1),
    dim = Color(0xFFAAAAAA),
    red = Color(0xFFFF0000),
    divider = Color(0x1FFFFFFF),
    field = Color(0xFF1F1F1F)
)

val LightPalette = YtPalette(
    bg = Color(0xFFFFFFFF),
    surface = Color(0xFFF2F2F2),
    chip = Color(0xFFF2F2F2),
    chipSel = Color(0xFF0F0F0F),
    chipSelText = Color(0xFFFFFFFF),
    text = Color(0xFF0F0F0F),
    dim = Color(0xFF606060),
    red = Color(0xFFFF0000),
    divider = Color(0x1F000000),
    field = Color(0xFFF2F2F2)
)

val LocalYt = staticCompositionLocalOf { DarkPalette }

val YtType = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun TebTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            background = p.bg,
            surface = p.surface,
            onBackground = p.text,
            onSurface = p.text,
            primary = p.red
        )
    } else {
        lightColorScheme(
            background = p.bg,
            surface = p.surface,
            onBackground = p.text,
            onSurface = p.text,
            primary = p.red
        )
    }
    // The app is Arabic-only, so the layout direction is pinned to RTL. Without this the
    // screens follow the device locale and mixed Arabic/Latin rows reorder themselves.
    CompositionLocalProvider(
        LocalYt provides p,
        LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(colorScheme = scheme, typography = YtType, content = content)
    }
}
