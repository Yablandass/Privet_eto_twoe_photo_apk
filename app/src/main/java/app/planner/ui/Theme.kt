package app.planner.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.planner.data.ThemeMode

/** Цвета панелей. Рисуются кодом, поэтому почти ничего не весят. */
class PanelColors(
    val background: Color,
    val line: Color,          // тонкие «платы» на фоне
    val tileTop: Color,
    val tileBottom: Color,
    val tileEdge: Color,
    val accent: Color,        // значки, косые полоски ///
    val ink: Color,           // текст на плитке
    val text: Color,          // текст на фоне
    val surface: Color,
    val dark: Boolean
)

// Светлая: персиковый фон и оранжевые плитки (фото 1)
val LightPanel = PanelColors(
    background = Color(0xFFF4E4DB), line = Color(0xFFF0B79A),
    tileTop = Color(0xFFFFC09A), tileBottom = Color(0xFFFA9558),
    tileEdge = Color(0xFFF26A1B), accent = Color(0xFFEF5F0E),
    ink = Color(0xFF2B2623), text = Color(0xFF2B2623),
    surface = Color(0xFFFFE8DB), dark = false
)

// Тёмная: чёрный фон и фиолетовые плитки (фото 2)
val DarkPanel = PanelColors(
    background = Color(0xFF0D0A14), line = Color(0xFF3E2A78),
    tileTop = Color(0xFFD2C2F2), tileBottom = Color(0xFFB7A0E6),
    tileEdge = Color(0xFF5B30B8), accent = Color(0xFF5A2CB5),
    ink = Color(0xFF1C1726), text = Color(0xFFEDE7FA),
    surface = Color(0xFF1B1530), dark = true
)

val LocalPanel = staticCompositionLocalOf { LightPanel }

@Composable
fun PlannerTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val p = if (dark) DarkPanel else LightPanel
    val scheme = if (dark) darkColorScheme(
        primary = p.accent, background = p.background, surface = p.surface, onBackground = p.text, onSurface = p.text
    ) else lightColorScheme(
        primary = p.accent, background = p.background, surface = p.surface, onBackground = p.text, onSurface = p.text
    )
    CompositionLocalProvider(LocalPanel provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
