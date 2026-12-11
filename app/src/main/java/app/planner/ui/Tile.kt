package app.planner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Плитка раздела в стиле «матовое стекло». Рамка и значок рисуются кодом,
 * а подпись — настоящий текст.
 */
@Composable
fun Tile(title: String, icon: TileIcon, onClick: () -> Unit, modifier: Modifier = Modifier, water: State<Float>? = null) {
    val c = LocalPanel.current
    val shape = RoundedCornerShape(26.dp)
    val top = if (c.dark) 0.20f else 0.38f
    val bottom = if (c.dark) 0.06f else 0.16f
    Column(
        modifier
            .aspectRatio(0.98f)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = top), Color.White.copy(alpha = bottom))))
            .drawBehind { if (c.tileWater && water != null) drawTileWater(water.value, title.hashCode() and 7) }
            .border(1.2.dp, Color.White.copy(alpha = 0.40f), shape)
            .clickable(onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(Modifier.size(52.dp)) { drawTileIcon(icon, c) }
        Spacer(Modifier.height(6.dp))
        Text(
            title, color = c.homeText, fontSize = 12.sp, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2, lineHeight = 14.sp
        )
    }
}

/** Круглая стеклянная кнопка с шестерёнкой (настройки). */
@Composable
fun GearButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalPanel.current
    Box(
        modifier.size(48.dp).clip(CircleShape)
            .background(Color.White.copy(alpha = if (c.dark) 0.16f else 0.30f))
            .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(26.dp)) {
            val ctr = Offset(size.width / 2, size.height / 2)
            val r = size.width * 0.28f
            drawCircle(c.homeText, r, ctr, style = Stroke(3.dp.toPx()))
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val ca = Math.cos(a).toFloat(); val sa = Math.sin(a).toFloat()
                drawLine(c.homeText, Offset(ctr.x + ca * r * 1.15f, ctr.y + sa * r * 1.15f),
                    Offset(ctr.x + ca * size.width * 0.46f, ctr.y + sa * size.width * 0.46f), 3.5.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

enum class NavIcon { HOME, GRID, BARS }

/** Нижняя стеклянная панель: Главная / Все разделы / Статистика. */
@Composable
fun BottomNav(onGrid: () -> Unit, onBars: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalPanel.current
    val shape = RoundedCornerShape(32.dp)
    Row(
        modifier.fillMaxWidth().height(64.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (c.dark) 0.18f else 0.36f), Color.White.copy(alpha = if (c.dark) 0.06f else 0.16f))))
            .border(1.2.dp, Color.White.copy(alpha = 0.4f), shape),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
    ) {
        NavButton(NavIcon.HOME, true) {}
        NavButton(NavIcon.GRID, false, onGrid)
        NavButton(NavIcon.BARS, false, onBars)
    }
}

@Composable
private fun NavButton(icon: NavIcon, active: Boolean, onClick: () -> Unit) {
    val c = LocalPanel.current
    val col = if (active) c.iconAccent else c.homeText.copy(alpha = 0.75f)
    Box(Modifier.size(56.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(28.dp)) {
            val w = size.width; val h = size.height
            when (icon) {
                NavIcon.HOME -> {
                    val roof = Path().apply { moveTo(w * .05f, h * .5f); lineTo(w * .5f, h * .08f); lineTo(w * .95f, h * .5f); close() }
                    drawPath(roof, col)
                    drawRoundRect(col, Offset(w * .17f, h * .48f), Size(w * .66f, h * .44f), androidx.compose.ui.geometry.CornerRadius(4f))
                }
                NavIcon.GRID -> for (i in 0..3) {
                    drawCircle(col, w * 0.17f, Offset(w * (0.27f + (i % 2) * 0.46f), h * (0.27f + (i / 2) * 0.46f)), style = Stroke(2.5.dp.toPx()))
                }
                NavIcon.BARS -> {
                    drawRoundRect(col, Offset(w * .08f, h * .6f), Size(w * .22f, h * .32f), androidx.compose.ui.geometry.CornerRadius(4f))
                    drawRoundRect(col, Offset(w * .39f, h * .35f), Size(w * .22f, h * .57f), androidx.compose.ui.geometry.CornerRadius(4f))
                    drawRoundRect(col, Offset(w * .70f, h * .08f), Size(w * .22f, h * .84f), androidx.compose.ui.geometry.CornerRadius(4f))
                }
            }
        }
    }
}

enum class TileIcon { TASKS, ALARM, CALENDAR, CALC, TIMER, WHEEL, PRODUCTS, WIDGETS, NOTES, CHATS }

/** Значки плиток. Рисуются кодом в цветах темы: никаких картинок. */

/** Качающаяся вода внутри плитки: две волны и лёгкий «плеск» с наклоном уровня. Время t — 0..1 за минуту. */
private fun DrawScope.drawTileWater(t: Float, p: Int) {
    val w = size.width; val h = size.height
    val tau = (2 * Math.PI).toFloat()
    fun wave(level: Float, amp: Float, k: Int, dir: Int, off: Float, color: Color) {
        val path = Path()
        path.moveTo(0f, h)
        var x = 0f
        while (x <= w + 6f) {
            val u = x / w
            val slosh = h * 0.05f * Math.sin((tau * (2 * t + p * 0.125f)).toDouble()).toFloat() * (u - 0.5f)
            val y = h * level + slosh + h * amp * Math.sin((tau * (u * 1.5f + dir * k * t + off + p * 0.125f)).toDouble()).toFloat()
            path.lineTo(x, y)
            x += 6f
        }
        path.lineTo(w, h); path.close()
        drawPath(path, color)
    }
    wave(0.60f, 0.035f, 6, 1, 0f, Color(0xFF3FC8E8).copy(alpha = 0.30f))
    wave(0.68f, 0.030f, 4, -1, 0.3f, Color(0xFF1B8FC0).copy(alpha = 0.30f))
}

// Контур значков: цвет задаётся темой (null — без контура). Рисование идёт в одном потоке, поэтому хватает переменной.
private var outlineColor: Color? = null

private fun DrawScope.oRound(color: Color, topLeft: Offset, size: Size, cr: androidx.compose.ui.geometry.CornerRadius) {
    drawRoundRect(color, topLeft, size, cr)
    val o = outlineColor
    if (o != null && color.alpha > 0.99f) drawRoundRect(o, topLeft, size, cr, style = Stroke(1.6.dp.toPx()))
}

private fun DrawScope.oCircle(color: Color, radius: Float, center: Offset) {
    drawCircle(color, radius, center)
    val o = outlineColor
    if (o != null && color.alpha > 0.99f) drawCircle(o, radius, center, style = Stroke(1.6.dp.toPx()))
}

private fun DrawScope.oPath(path: Path, color: Color) {
    drawPath(path, color)
    val o = outlineColor
    if (o != null && color.alpha > 0.99f) drawPath(path, o, style = Stroke(1.6.dp.toPx(), join = StrokeJoin.Round))
}

private fun DrawScope.oLine(color: Color, a: Offset, b: Offset, width: Float, cap: StrokeCap) {
    val o = outlineColor
    if (o != null && color.alpha > 0.99f && width >= 2.9.dp.toPx()) drawLine(o, a, b, width + 3.2.dp.toPx(), cap)
    drawLine(color, a, b, width, cap)
}

private fun DrawScope.drawTileIcon(icon: TileIcon, c: PanelColors) {
    outlineColor = c.iconOutline
    val w = size.width; val h = size.height
    val body = c.iconBody; val shade = c.iconShade; val acc = c.iconAccent
    val st = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val rr = { r: Float -> androidx.compose.ui.geometry.CornerRadius(r) }
    when (icon) {
        TileIcon.TASKS -> {
            oRound(shade, Offset(w * .14f, h * .1f), Size(w * .72f, h * .86f), rr(10f))
            oRound(body, Offset(w * .2f, h * .2f), Size(w * .6f, h * .72f), rr(6f))
            oRound(acc, Offset(w * .36f, h * .04f), Size(w * .28f, h * .13f), rr(6f))
            for (i in 0..2) {
                val y = h * (.34f + i * .21f)
                oLine(acc, Offset(w * .27f, y), Offset(w * .32f, y + h * .05f), 3.dp.toPx(), StrokeCap.Round)
                oLine(acc, Offset(w * .32f, y + h * .05f), Offset(w * .4f, y - h * .04f), 3.dp.toPx(), StrokeCap.Round)
                oLine(shade.copy(alpha = .5f), Offset(w * .48f, y), Offset(w * .72f, y), 3.dp.toPx(), StrokeCap.Round)
            }
        }
        TileIcon.ALARM -> {
            oCircle(acc, w * .13f, Offset(w * .2f, h * .17f)); oCircle(acc, w * .13f, Offset(w * .8f, h * .17f))
            oCircle(body, w * .38f, Offset(w / 2, h * .55f))
            drawCircle(shade, w * .38f, Offset(w / 2, h * .55f), style = st)
            oLine(shade, Offset(w / 2, h * .55f), Offset(w / 2, h * .36f), 3.dp.toPx(), StrokeCap.Round)
            oLine(acc, Offset(w / 2, h * .55f), Offset(w * .66f, h * .62f), 3.dp.toPx(), StrokeCap.Round)
        }
        TileIcon.CALENDAR -> {
            oRound(body, Offset(w * .06f, h * .14f), Size(w * .76f, h * .74f), rr(10f))
            oRound(acc, Offset(w * .06f, h * .14f), Size(w * .76f, h * .2f), rr(10f))
            oRound(shade, Offset(w * .22f, h * .06f), Size(w * .06f, h * .14f), rr(4f))
            oRound(shade, Offset(w * .58f, h * .06f), Size(w * .06f, h * .14f), rr(4f))
            for (r in 0..1) for (k in 0..2) oRound(shade.copy(alpha = .35f),
                Offset(w * (.14f + k * .21f), h * (.42f + r * .2f)), Size(w * .14f, h * .13f), rr(3f))
            oCircle(shade, w * .22f, Offset(w * .76f, h * .74f))
            oLine(body, Offset(w * .76f, h * .74f), Offset(w * .76f, h * .62f), 2.5.dp.toPx(), StrokeCap.Round)
            oLine(body, Offset(w * .76f, h * .74f), Offset(w * .85f, h * .78f), 2.5.dp.toPx(), StrokeCap.Round)
        }
        TileIcon.CALC -> {
            oRound(shade, Offset(w * .12f, h * .06f), Size(w * .76f, h * .88f), rr(12f))
            oRound(body.copy(alpha = .8f), Offset(w * .2f, h * .14f), Size(w * .6f, h * .17f), rr(4f))
            for (i in 0..3) oRound(if (i == 3) acc else body,
                Offset(w * (.2f + (i % 2) * .32f), h * (.4f + (i / 2) * .26f)), Size(w * .26f, h * .2f), rr(5f))
        }
        TileIcon.TIMER -> {
            oRound(acc, Offset(w * .42f, h * .03f), Size(w * .16f, h * .1f), rr(3f))
            oCircle(body, w * .4f, Offset(w / 2, h * .56f))
            drawCircle(acc, w * .4f, Offset(w / 2, h * .56f), style = st)
            oLine(shade, Offset(w / 2, h * .56f), Offset(w * .66f, h * .4f), 3.dp.toPx(), StrokeCap.Round)
            oCircle(shade, 3.dp.toPx(), Offset(w / 2, h * .56f))
        }
        TileIcon.WHEEL -> {
            val ctr = Offset(w / 2, h * .46f)
            for (i in 0 until 6) {
                drawArc(if (i % 2 == 0) acc else body, i * 60f, 60f, true,
                    Offset(ctr.x - w * .4f, ctr.y - w * .4f), Size(w * .8f, w * .8f))
            }
            drawCircle(shade, w * .4f, ctr, style = st)
            oCircle(shade, w * .07f, ctr)
            oRound(shade, Offset(w * .3f, h * .9f), Size(w * .4f, h * .07f), rr(4f))
        }
        TileIcon.PRODUCTS -> {
            oCircle(Color(0xFF6DBE63), w * .12f, Offset(w * .32f, h * .22f))
            oCircle(Color(0xFFEF6A3A), w * .13f, Offset(w * .55f, h * .2f))
            oRound(Color(0xFFF2C06B), Offset(w * .66f, h * .08f), Size(w * .14f, h * .3f), rr(8f))
            val bk = Path().apply { moveTo(w * .06f, h * .36f); lineTo(w * .94f, h * .36f); lineTo(w * .82f, h * .9f); lineTo(w * .18f, h * .9f); close() }
            oPath(bk, acc)
            for (i in 0..3) oLine(body.copy(alpha = .75f), Offset(w * (.28f + i * .15f), h * .46f), Offset(w * (.3f + i * .14f), h * .8f), 3.dp.toPx(), StrokeCap.Round)
        }
        TileIcon.WIDGETS -> for (i in 0..3) {
            oRound(
                when (i) { 0 -> body; 1 -> acc; 2 -> shade; else -> body.copy(alpha = .7f) },
                Offset(w * (.07f + (i % 2) * .47f), h * (.07f + (i / 2) * .47f)), Size(w * .39f, h * .39f), rr(12f)
            )
        }
        TileIcon.NOTES -> {
            oRound(body, Offset(w * .08f, h * .08f), Size(w * .7f, h * .84f), rr(8f))
            for (i in 0..3) oLine(shade.copy(alpha = .5f), Offset(w * .18f, h * (.26f + i * .15f)), Offset(w * .64f, h * (.26f + i * .15f)), 2.5.dp.toPx(), StrokeCap.Round)
            oLine(shade, Offset(w * .92f, h * .14f), Offset(w * .5f, h * .8f), 6.dp.toPx(), StrokeCap.Round)
            oLine(acc, Offset(w * .55f, h * .72f), Offset(w * .5f, h * .8f), 6.dp.toPx(), StrokeCap.Round)
        }
        TileIcon.CHATS -> {
            oRound(shade, Offset(w * .04f, h * .1f), Size(w * .62f, h * .46f), rr(16f))
            oRound(acc, Offset(w * .36f, h * .38f), Size(w * .6f, h * .44f), rr(16f))
            for (i in 0..2) oCircle(body, 2.5.dp.toPx(), Offset(w * (.21f + i * .13f), h * .33f))
            for (i in 0..2) oCircle(body, 2.5.dp.toPx(), Offset(w * (.53f + i * .13f), h * .6f))
        }
    }
}
