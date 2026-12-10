package app.planner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

/** Фигура панели: прямоугольник со срезанными углами, как на картинках. */
private fun panelPath(w: Float, h: Float, cut: Float): Path = Path().apply {
    moveTo(cut, 0f); lineTo(w - cut, 0f); lineTo(w, cut)
    lineTo(w, h - cut); lineTo(w - cut, h); lineTo(cut, h)
    lineTo(0f, h - cut); lineTo(0f, cut); close()
}

/**
 * Плитка раздела. Фон, рамка, полоски и значок рисуются кодом (векторно),
 * а текст — настоящий, не запечённый в картинку.
 */
@Composable
fun Tile(title: String, icon: TileIcon, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalPanel.current
    Box(
        modifier
            .height(104.dp)
            .clickable(onClick = onClick)
            .drawWithCache {
                val cut = 20.dp.toPx()
                val path = panelPath(size.width, size.height, cut)
                val inner = Path().apply {
                    val m = 6.dp.toPx()
                    moveTo(cut + m, m); lineTo(size.width - cut - m, m)
                    lineTo(size.width - m, cut + m); lineTo(size.width - m, size.height - cut - m)
                    lineTo(size.width - cut - m, size.height - m); lineTo(cut + m, size.height - m)
                    lineTo(m, size.height - cut - m); lineTo(m, cut + m); close()
                }
                val fill = Brush.verticalGradient(listOf(c.tileTop, c.tileBottom))
                onDrawBehind {
                    drawPath(path, fill)
                    drawPath(path, c.tileEdge, style = Stroke(3.dp.toPx()))
                    drawPath(inner, c.tileEdge.copy(alpha = 0.45f), style = Stroke(1.dp.toPx()))
                    // косые полоски /// в правом нижнем углу
                    for (i in 0 until 3) {
                        val x = size.width - 46.dp.toPx() + i * 8.dp.toPx()
                        val y = size.height - 12.dp.toPx()
                        drawLine(c.accent, Offset(x, y), Offset(x + 8.dp.toPx(), y - 10.dp.toPx()), 3.dp.toPx())
                    }
                }
            }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(44.dp)) { drawTileIcon(icon, c) }
            Spacer(Modifier.width(10.dp))
            Text(
                title.uppercase(), color = c.ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp, textAlign = TextAlign.Start, maxLines = 2, modifier = Modifier.weight(1f)
            )
            Canvas(Modifier.size(14.dp, 20.dp)) {
                val p = Path().apply { moveTo(2f, 2f); lineTo(size.width - 2f, size.height / 2); lineTo(2f, size.height - 2f) }
                drawPath(p, c.ink, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

enum class TileIcon { TASKS, ALARM, CALENDAR, CALC, TIMER, WHEEL, PRODUCTS, WIDGETS, NOTES, CHATS }

/** Простые значки, нарисованные линиями. Никаких картинок. */
private fun DrawScope.drawTileIcon(icon: TileIcon, c: PanelColors) {
    val w = size.width; val h = size.height
    val st = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val dark = c.ink
    when (icon) {
        TileIcon.TASKS -> for (i in 0..2) {
            val y = h * (0.2f + i * 0.3f)
            drawLine(c.accent, Offset(w * .05f, y), Offset(w * .15f, y + h * .07f), 3.dp.toPx())
            drawLine(c.accent, Offset(w * .15f, y + h * .07f), Offset(w * .28f, y - h * .07f), 3.dp.toPx())
            drawRoundRect(c.accent.copy(alpha = .55f), Offset(w * .4f, y - h * .06f), Size(w * .55f, h * .13f),
                androidx.compose.ui.geometry.CornerRadius(8f))
        }
        TileIcon.ALARM -> {
            drawCircle(c.accent, w * .36f, Offset(w / 2, h * .55f), style = st)
            drawLine(dark, Offset(w / 2, h * .55f), Offset(w / 2, h * .35f), 3.dp.toPx(), StrokeCap.Round)
            drawLine(dark, Offset(w / 2, h * .55f), Offset(w * .65f, h * .55f), 3.dp.toPx(), StrokeCap.Round)
            drawCircle(c.accent, w * .1f, Offset(w * .2f, h * .13f)); drawCircle(c.accent, w * .1f, Offset(w * .8f, h * .13f))
        }
        TileIcon.CALENDAR -> {
            drawRoundRect(c.accent, Offset(w * .08f, h * .15f), Size(w * .84f, h * .2f), androidx.compose.ui.geometry.CornerRadius(8f))
            drawRoundRect(dark.copy(alpha = .4f), Offset(w * .08f, h * .15f), Size(w * .84f, h * .75f),
                androidx.compose.ui.geometry.CornerRadius(8f), style = Stroke(2.dp.toPx()))
            for (r in 0..2) for (k in 0..3) drawRect(
                if (r == 2 && k == 3) c.accent else dark.copy(alpha = .25f),
                Offset(w * (.16f + k * .19f), h * (.45f + r * .17f)), Size(w * .11f, h * .1f))
        }
        TileIcon.CALC -> {
            val cells = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)
            cells.forEachIndexed { i, (x, y) ->
                drawRoundRect(if (i == 3) c.accent else dark, Offset(w * (.08f + x * .45f), h * (.08f + y * .45f)),
                    Size(w * .39f, h * .39f), androidx.compose.ui.geometry.CornerRadius(8f))
            }
        }
        TileIcon.TIMER -> {
            drawCircle(dark, w * .38f, Offset(w / 2, h * .58f), style = st)
            drawArc(c.accent, -90f, 90f, true, Offset(w * .12f, h * .2f), Size(w * .76f, h * .76f))
            drawLine(dark, Offset(w / 2, h * .08f), Offset(w / 2, h * .2f), 4.dp.toPx(), StrokeCap.Round)
        }
        TileIcon.WHEEL -> {
            drawCircle(c.accent, w * .4f, Offset(w / 2, h * .45f), style = st)
            for (i in 0 until 6) {
                val a = Math.toRadians(i * 60.0)
                drawLine(c.accent, Offset(w / 2, h * .45f),
                    Offset(w / 2 + (w * .4f * Math.cos(a)).toFloat(), h * .45f + (w * .4f * Math.sin(a)).toFloat()), 2.dp.toPx())
            }
            drawLine(dark, Offset(w * .25f, h * .95f), Offset(w * .75f, h * .95f), 4.dp.toPx(), StrokeCap.Round)
        }
        TileIcon.PRODUCTS -> {
            val p = Path().apply { moveTo(w * .05f, h * .12f); lineTo(w * .2f, h * .12f); lineTo(w * .3f, h * .65f); lineTo(w * .85f, h * .65f) }
            drawPath(p, dark, style = st)
            drawRoundRect(c.accent, Offset(w * .25f, h * .22f), Size(w * .65f, h * .3f), androidx.compose.ui.geometry.CornerRadius(6f))
            drawCircle(c.accent, 4.dp.toPx(), Offset(w * .38f, h * .85f)); drawCircle(c.accent, 4.dp.toPx(), Offset(w * .75f, h * .85f))
        }
        TileIcon.WIDGETS -> for (i in 0..3) {
            drawRoundRect(if (i == 1) c.accent else dark.copy(alpha = if (i == 3) .7f else 1f),
                Offset(w * (.08f + (i % 2) * .45f), h * (.08f + (i / 2) * .45f)), Size(w * .39f, h * .39f),
                androidx.compose.ui.geometry.CornerRadius(10f))
        }
        TileIcon.NOTES -> {
            drawRoundRect(dark.copy(alpha = .3f), Offset(w * .08f, h * .12f), Size(w * .66f, h * .8f),
                androidx.compose.ui.geometry.CornerRadius(8f), style = Stroke(2.dp.toPx()))
            for (i in 0..2) drawLine(c.accent, Offset(w * .2f, h * (.38f + i * .17f)), Offset(w * .6f, h * (.38f + i * .17f)), 3.dp.toPx(), StrokeCap.Round)
            drawLine(dark, Offset(w * .95f, h * .2f), Offset(w * .6f, h * .75f), 5.dp.toPx(), StrokeCap.Round)
        }
        TileIcon.CHATS -> {
            drawRoundRect(c.accent, Offset(w * .05f, h * .12f), Size(w * .6f, h * .45f), androidx.compose.ui.geometry.CornerRadius(14f))
            drawRoundRect(dark, Offset(w * .4f, h * .4f), Size(w * .55f, h * .42f), androidx.compose.ui.geometry.CornerRadius(14f))
            for (i in 0..2) drawCircle(Color.White, 2.dp.toPx(), Offset(w * (.2f + i * .13f), h * .35f))
        }
    }
}
