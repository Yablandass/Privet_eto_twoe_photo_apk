package app.planner.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.planner.data.AppTheme

/** Цвета темы. Всё рисуется кодом, поэтому темы почти ничего не весят. */
class PanelColors(
    val background: Color,    // фон внутренних экранов
    val line: Color,
    val tileTop: Color,
    val tileBottom: Color,    // цвет «спокойных» кнопок
    val tileEdge: Color,
    val accent: Color,        // главные кнопки, переключатели
    val ink: Color,           // текст на светлых кнопках
    val text: Color,          // текст на внутренних экранах
    val surface: Color,       // диалоги, панели
    val dark: Boolean,
    val homeText: Color,      // текст на главном экране (поверх картинки)
    val iconBody: Color,      // значки на плитках: корпус
    val iconShade: Color,     // значки: тёмные части
    val iconAccent: Color,    // значки: яркие части
    val iconOutline: Color? = null,   // контур значков (самый тёмный цвет темы); null — без контура
    val tilesBottom: Boolean = false, // кнопки главного экрана прижаты к низу, чтобы был виден фон
    val englishLabels: Boolean = false, // подписи плиток по-английски
    val tileWater: Boolean = false     // внутри плиток качается вода
)

private fun pc(
    bg: Long, text: Long, accent: Long, surface: Long, dark: Boolean, homeText: Long,
    body: Long, shade: Long, ico: Long, outline: Long? = null, bottom: Boolean = false, english: Boolean = false, water: Boolean = false
) = PanelColors(
    background = Color(bg), line = Color(accent), tileTop = Color(body), tileBottom = Color(body),
    tileEdge = Color(shade), accent = Color(accent), ink = Color(0xFF1E1B26), text = Color(text),
    surface = Color(surface), dark = dark, homeText = Color(homeText),
    iconBody = Color(body), iconShade = Color(shade), iconAccent = Color(ico),
    iconOutline = outline?.let { Color(it) }, tilesBottom = bottom, englishLabels = english, tileWater = water
)

fun panelFor(t: AppTheme): PanelColors = when (t) {
    AppTheme.FRUTIGER -> pc(0xFFEAE6E2, 0xFF2A2724, 0xFFE0560A, 0xFFF8E6D6, false, 0xFFFFFFFF, 0xFFF1F1F1, 0xFF3B3B3F, 0xFFFF7A1A, outline = 0xFF3B3B3F, bottom = true, english = true)
    AppTheme.CYAN_ORANGE -> pc(0xFF0E2B2B, 0xFFF1EBDD, 0xFFD9621F, 0xFF1A3D3C, true, 0xFFFFFFFF, 0xFFF4E6C8, 0xFF2F6B63, 0xFFEE6A2A, outline = 0xFF3B3F42, bottom = true)
    AppTheme.SUCCULENT -> pc(0xFF3F4A47, 0xFFF0EEEC, 0xFFA9557F, 0xFF55625E, true, 0xFFFFFFFF, 0xFFEFEAEA, 0xFF6E8A80, 0xFFD9A3BE, outline = 0xFF2C3532, bottom = true)
    AppTheme.STAR_DREAM -> pc(0xFF1E0F14, 0xFFFFE9D6, 0xFFC4521A, 0xFF331A1E, true, 0xFFFFFFFF, 0xFFFFDCC0, 0xFF7A3418, 0xFFE0762A, outline = 0xFF1E0F14, bottom = true)
    AppTheme.RETRO_POOL -> pc(0xFF0B2A4A, 0xFFEAF6FF, 0xFFC42E96, 0xFF12395E, true, 0xFFFFFFFF, 0xFFDDEBFF, 0xFF23427F, 0xFFFF4FC0, outline = 0xFF0B2A4A, bottom = true, water = true)
    AppTheme.PURPLE_SKY -> pc(0xFF0F0A1E, 0xFFEDE7FA, 0xFF8348CF, 0xFF21183A, true, 0xFFFFFFFF, 0xFFD8CBF2, 0xFF4B2F8A, 0xFF9B5BE8, outline = 0xFF140D2B, bottom = true)
}

val LocalPanel = staticCompositionLocalOf { panelFor(AppTheme.FRUTIGER) }

@Composable
fun PlannerTheme(theme: AppTheme, content: @Composable () -> Unit) {
    val p = panelFor(theme)
    val white = Color.White
    val scheme = if (p.dark) darkColorScheme(
        primary = p.accent, onPrimary = white, background = p.background, surface = p.surface,
        onBackground = p.text, onSurface = p.text
    ) else lightColorScheme(
        primary = p.accent, onPrimary = white, background = p.background, surface = p.surface,
        onBackground = p.text, onSurface = p.text
    )
    CompositionLocalProvider(LocalPanel provides p) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
