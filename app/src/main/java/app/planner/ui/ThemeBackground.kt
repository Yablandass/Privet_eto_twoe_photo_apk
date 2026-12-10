package app.planner.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import app.planner.data.AppTheme
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/*
 * Фоны тем. Это НЕ картинки, а рисунок кодом: приложение остаётся лёгким.
 * Время t идёт по кругу от 0 до 1 за 60 секунд. Все покачивания — целое число
 * кругов за этот период, поэтому анимация начинается заново без скачка.
 * Если анимация выключена, t всегда 0 — получается неподвижная картинка.
 */

private const val PERIOD_MS = 60_000
private const val TAU = (2 * PI).toFloat()

private fun ph(t: Float, k: Int, p: Float = 0f): Float = sin(TAU * (k * t + p))
private fun frac(v: Float): Float = v - floor(v)
private fun DrawScope.px(v: Float): Float = v * density

private class Star(val x: Float, val y: Float, val s: Float, val k: Int, val p: Float)

private fun makeStars(n: Int, seed: Int, ks: IntArray): List<Star> {
    val r = Random(seed)
    return List(n) { Star(r.nextFloat(), r.nextFloat(), 0.5f + r.nextFloat(), ks[r.nextInt(ks.size)], r.nextFloat()) }
}

@Composable
fun ThemeBackground(theme: AppTheme, animate: Boolean, modifier: Modifier = Modifier) {
    val tState: State<Float> = if (animate) {
        val inf = rememberInfiniteTransition(label = "bg")
        inf.animateFloat(0f, 1f, infiniteRepeatable(tween(PERIOD_MS, easing = LinearEasing)), label = "t")
    } else remember { mutableStateOf(0f) }
    val dreamStars = remember { makeStars(70, 11, intArrayOf(3, 4, 5, 6)) }
    val skyStars = remember { makeStars(120, 23, intArrayOf(2, 4, 6)) }
    Canvas(modifier.fillMaxSize()) {
        val t = tState.value   // читаем тут, чтобы перерисовывался только фон
        when (theme) {
            AppTheme.FRUTIGER -> frutiger(t)
            AppTheme.CYAN_ORANGE -> cyanOrange(t)
            AppTheme.PASTEL -> pastel(t)
            AppTheme.SUCCULENT -> succulent(t)
            AppTheme.STAR_DREAM -> starDream(t, dreamStars)
            AppTheme.RETRO_POOL -> retroPool(t)
            AppTheme.PURPLE_SKY -> purpleSky(t, skyStars)
        }
    }
}

// ---------- общие кусочки ----------

private fun DrawScope.flower(
    c: Offset, r: Float, petals: Int, petal: Color, edge: Color, mid: Color, dot: Color,
    wide: Float = 0.56f, midScale: Float = 0.22f
) {
    for (i in 0 until petals) {
        rotate(360f / petals * i, c) {
            drawOval(
                brush = Brush.radialGradient(listOf(petal, edge), center = Offset(c.x, c.y - r * 0.55f), radius = r * 0.6f),
                topLeft = Offset(c.x - r * wide / 2f, c.y - r),
                size = Size(r * wide, r * 0.8f)
            )
        }
    }
    drawCircle(color = mid, radius = r * midScale, center = c)
    drawCircle(color = dot, radius = r * midScale * 0.45f, center = c)
}

private fun DrawScope.stem(from: Offset, to: Offset, color: Color, width: Float) {
    val p = Path().apply {
        moveTo(from.x, from.y)
        cubicTo(from.x, (from.y + to.y) / 2f, to.x, (from.y + to.y) / 2f + px(20f), to.x, to.y)
    }
    drawPath(p, color, style = Stroke(width, cap = StrokeCap.Round))
}

private fun DrawScope.bubble(c: Offset, r: Float, shimmer: Float, tint: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.45f)),
            center = c, radius = r
        ),
        radius = r, center = c
    )
    drawCircle(color = tint.copy(alpha = 0.18f + 0.18f * shimmer), radius = r * 0.55f, center = Offset(c.x + r * 0.2f, c.y + r * 0.3f))
    drawCircle(color = Color.White.copy(alpha = 0.55f), radius = r, center = c, style = Stroke(px(1.2f)))
    drawCircle(color = Color.White.copy(alpha = 0.35f + 0.35f * shimmer), radius = r * 0.2f, center = Offset(c.x - r * 0.35f, c.y - r * 0.4f))
}

// ---------- 1. Frutiger Aero (оранжевая): жидкая лента и покачивающиеся пузырьки ----------

private fun DrawScope.frutiger(t: Float) {
    val w = size.width; val h = size.height
    drawRect(brush = Brush.verticalGradient(0f to Color(0xFFB9BBBF), 0.5f to Color(0xFF9FA2A7), 1f to Color(0xFFB6B8BC)))
    for (i in 0 until 3) {
        val a = ph(t, 5 + i, i * 0.31f)
        val b = ph(t, 7 - i, i * 0.17f)
        val oy = h * 0.19f * i
        val path = Path().apply {
            moveTo(w * (0.72f + 0.06f * a), -px(30f) + oy * 0.2f)
            cubicTo(w * (1.10f + 0.08f * b), h * 0.10f + oy, w * (0.30f + 0.10f * a), h * (0.20f + 0.03f * b) + oy, w * (0.58f + 0.06f * b), h * 0.34f + oy)
            cubicTo(w * 0.90f, h * (0.46f + 0.03f * a) + oy, w * (0.12f + 0.05f * b), h * 0.60f + oy, -px(30f), h * (0.70f + 0.03f * a) + oy)
        }
        val shift = w * 0.3f * ph(t, 3, i * 0.2f)
        val liquid = Brush.linearGradient(
            listOf(Color(0xFFFFC080), Color(0xFFFF6A00), Color(0xFFFFA24D), Color(0xFFFF7A1A)),
            start = Offset(shift, 0f), end = Offset(w + shift, h)
        )
        val width = px(70f - i * 14f)
        drawPath(path, Color(0xFFFF7A1A).copy(alpha = 0.18f), style = Stroke(width * 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, liquid, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        rotate(0f) {
            drawPath(path, Color.White.copy(alpha = 0.35f + 0.15f * ph(t, 4, i * 0.3f)),
                style = Stroke(width * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    val tint = Color(0xFFFF8A2A)
    val xs = floatArrayOf(0.34f, 0.40f, 0.05f, 0.92f, 0.10f, 0.88f, 0.55f)
    val ys = floatArrayOf(0.07f, 0.10f, 0.28f, 0.70f, 0.74f, 0.45f, 0.93f)
    val rs = floatArrayOf(26f, 11f, 30f, 36f, 22f, 15f, 14f)
    for (i in xs.indices) {
        val cx = w * xs[i] + px(6f) * ph(t, 5 + i % 3, i * 0.13f)
        val cy = h * ys[i] + px(10f) * ph(t, 6 + i % 4, i * 0.21f)
        bubble(Offset(cx, cy), px(rs[i]), 0.5f + 0.5f * ph(t, 4 + i % 3, i * 0.19f), tint)
    }
}

// ---------- 2. Бирюзово-оранжевая: цветок на ветру ----------

private fun DrawScope.cyanOrange(t: Float) {
    val w = size.width; val h = size.height
    drawRect(brush = Brush.linearGradient(
        listOf(Color(0xFFC9702A), Color(0xFF3A5A4A), Color(0xFF0F3B3A), Color(0xFF0A2829)),
        start = Offset(0f, 0f), end = Offset(w, h)))
    drawCircle(brush = Brush.radialGradient(listOf(Color(0xFFE8883A).copy(alpha = 0.55f), Color.Transparent),
        center = Offset(w * 0.1f, h * 0.08f), radius = w * 0.7f), radius = w * 0.7f, center = Offset(w * 0.1f, h * 0.08f))
    drawCircle(brush = Brush.radialGradient(listOf(Color(0xFFB8431E).copy(alpha = 0.45f), Color.Transparent),
        center = Offset(w * 0.95f, h * 0.55f), radius = w * 0.6f), radius = w * 0.6f, center = Offset(w * 0.95f, h * 0.55f))
    // оранжевая травинка-перо
    rotate(ph(t, 6, 0.1f) * 3f, Offset(w * 0.75f, -px(10f))) {
        val p = Path().apply {
            moveTo(w * 0.78f, -px(10f))
            cubicTo(w * 0.55f, h * 0.02f, w * 0.30f, h * 0.05f, w * 0.12f, h * 0.13f)
        }
        drawPath(p, Color(0xFFE8742A).copy(alpha = 0.8f), style = Stroke(px(16f), cap = StrokeCap.Round))
        drawPath(p, Color(0xFFFFB066).copy(alpha = 0.6f), style = Stroke(px(4f), cap = StrokeCap.Round))
    }
    val petal = Color(0xFF52D1C0); val edge = Color(0xFF2A9D93)
    val mid = Color(0xFFFFB14A); val dot = Color(0xFFE5562A)
    val stemC = Color(0xFF1F5A4C)
    // большой цветок
    rotate(ph(t, 6, 0.0f) * 4.5f, Offset(w * 1.05f, h * 0.46f)) {
        val c = Offset(w * 0.74f, h * 0.21f)
        stem(Offset(w * 1.05f, h * 0.46f), c, stemC, px(6f))
        flower(c, w * 0.15f, 5, petal, edge, mid, dot, wide = 0.62f, midScale = 0.24f)
    }
    // маленький цветок
    rotate(ph(t, 8, 0.3f) * 6f, Offset(w * 1.1f, h * 0.3f)) {
        val c = Offset(w * 0.91f, h * 0.1f)
        stem(Offset(w * 1.1f, h * 0.3f), c, stemC, px(4f))
        flower(c, w * 0.08f, 5, petal, edge, mid, dot, wide = 0.62f, midScale = 0.24f)
    }
    // цветок снизу
    rotate(ph(t, 7, 0.6f) * 5f, Offset(w * 0.65f, h * 0.5f)) {
        val c = Offset(w * 0.46f, h * 0.35f)
        stem(Offset(w * 0.65f, h * 0.5f), c, stemC, px(5f))
        flower(c, w * 0.1f, 5, petal, edge, mid, dot, wide = 0.62f, midScale = 0.24f)
    }
}

// ---------- 3. Пастельные цветы: букет качается ----------

private fun DrawScope.pastel(t: Float) {
    val w = size.width; val h = size.height
    drawRect(brush = Brush.verticalGradient(0f to Color(0xFFF3EAE2), 1f to Color(0xFFE6D9CE)))
    for (i in 0 until 4) {
        drawLine(Color.White.copy(alpha = 0.22f), Offset(w * (0.0f + i * 0.2f), 0f), Offset(w * (-0.3f + i * 0.2f), h * 0.5f), px(26f))
    }
    val pivot = Offset(w * 0.62f, h * 0.7f)
    rotate(ph(t, 4) * 1.6f, pivot) {
        // листья эвкалипта
        val leaf = Color(0xFF9AA886)
        val lx = floatArrayOf(0.22f, 0.12f, 0.30f, 0.50f, 0.18f)
        val ly = floatArrayOf(0.16f, 0.27f, 0.08f, 0.52f, 0.45f)
        for (i in lx.indices) {
            val c = Offset(w * lx[i], h * ly[i])
            rotate(-40f + i * 25f + ph(t, 6 + i, i * 0.2f) * 5f, c) {
                drawOval(leaf.copy(alpha = 0.9f), Offset(c.x - w * 0.045f, c.y - w * 0.09f), Size(w * 0.09f, w * 0.18f))
            }
        }
        // гипсофила
        for (i in 0 until 40) {
            val x = w * (0.35f + 0.65f * frac(i * 0.6180339f))
            val y = h * (0.05f + 0.55f * frac(i * 0.4142136f + 0.3f))
            drawCircle(Color.White.copy(alpha = 0.9f), px(2.5f + (i % 3)), Offset(x + px(2f) * ph(t, 8, i * 0.13f), y))
        }
        // подсолнух
        rotate(ph(t, 5, 0.1f) * 2.5f, pivot) {
            flower(Offset(w * 0.36f, h * 0.33f), w * 0.21f, 18, Color(0xFFF7C04A), Color(0xFFE39A22),
                Color(0xFF6B3B14), Color(0xFF3F2209), wide = 0.22f, midScale = 0.42f)
        }
        // голубые цветы
        val bx = floatArrayOf(0.76f, 0.90f, 0.68f, 0.83f)
        val by = floatArrayOf(0.10f, 0.22f, 0.27f, 0.35f)
        val br = floatArrayOf(0.12f, 0.10f, 0.09f, 0.10f)
        for (i in bx.indices) {
            rotate(ph(t, 6 + i, i * 0.25f) * 3.5f, pivot) {
                flower(Offset(w * bx[i], h * by[i]), w * br[i], 5, Color(0xFFA9BFE9), Color(0xFFC9D8F4),
                    Color.White, Color(0xFFF2D36B), wide = 0.62f, midScale = 0.18f)
            }
        }
        // розы
        rotate(ph(t, 5, 0.5f) * 3f, pivot) {
            val c = Offset(w * 0.70f, h * 0.43f)
            drawCircle(Color(0xFFF6B79A), w * 0.14f, c)
            drawCircle(Color(0xFFF1A07F), w * 0.10f, c)
            drawCircle(Color(0xFFF8C9B0), w * 0.065f, c)
            drawCircle(Color(0xFFEE957A), w * 0.03f, c)
        }
        rotate(ph(t, 7, 0.2f) * 3f, pivot) {
            val c = Offset(w * 0.52f, h * 0.60f)
            drawCircle(Color(0xFFF9CDB0), w * 0.12f, c)
            drawCircle(Color(0xFFF5B896), w * 0.08f, c)
            drawCircle(Color(0xFFFAD9C2), w * 0.045f, c)
        }
    }
}

// ---------- 4. Суккуленты: розетки дышат и покачиваются ----------

private fun DrawScope.rosette(c: Offset, r: Float, layers: Int, outer: Color, inner: Color, t: Float, phase: Float) {
    scale(1f + 0.025f * ph(t, 6, phase), c) {
        rotate(ph(t, 5, phase) * 5f, c) {
            for (l in layers - 1 downTo 0) {
                val rl = r * (0.35f + 0.65f * (l + 1) / layers)
                val col = androidx.compose.ui.graphics.lerp(inner, outer, (l + 1f) / layers)
                for (i in 0 until 8) {
                    rotate(45f * i + l * 20f, c) {
                        drawOval(col, Offset(c.x - rl * 0.2f, c.y - rl), Size(rl * 0.4f, rl * 0.95f))
                    }
                }
            }
        }
    }
}

private fun DrawScope.succulent(t: Float) {
    val w = size.width; val h = size.height
    drawRect(brush = Brush.verticalGradient(0f to Color(0xFF9DB0A8), 0.55f to Color(0xFF8A8F92), 1f to Color(0xFF8C7480)))
    drawOval(Color(0xFFC9B9B4).copy(alpha = 0.55f), Offset(w * 0.45f, h * 0.10f), Size(w * 0.9f, h * 0.5f), style = Stroke(px(26f)))
    rosette(Offset(w * 0.30f, h * 0.23f), w * 0.24f, 4, Color(0xFFB59AB3), Color(0xFF8E7390), t, 0.0f)
    rosette(Offset(w * 0.72f, h * 0.17f), w * 0.14f, 4, Color(0xFFA9C2B5), Color(0xFF6F9185), t, 0.2f)
    rosette(Offset(w * 0.90f, h * 0.09f), w * 0.10f, 3, Color(0xFFA9C2B5), Color(0xFF6F9185), t, 0.4f)
    rosette(Offset(w * 0.58f, h * 0.07f), w * 0.10f, 3, Color(0xFFB7CBBF), Color(0xFF7F9A8E), t, 0.6f)
    rosette(Offset(w * 0.86f, h * 0.30f), w * 0.11f, 3, Color(0xFFC3A9BE), Color(0xFF9A7E98), t, 0.8f)
    rosette(Offset(w * 0.52f, h * 0.33f), w * 0.09f, 3, Color(0xFFA9C2B5), Color(0xFF6F9185), t, 0.1f)
    // розовый цветок на стебле
    val pivot = Offset(w * 1.02f, h * 0.42f)
    rotate(ph(t, 7, 0.2f) * 6f, pivot) {
        val top = Offset(w * 0.80f, h * 0.22f)
        stem(pivot, top, Color(0xFFB07A9E), px(5f))
        flower(top, w * 0.06f, 5, Color(0xFFE2B4CE), Color(0xFFC98EB0), Color(0xFFF3D9E6), Color(0xFFB07A9E), wide = 0.6f)
        flower(Offset(w * 0.90f, h * 0.31f), w * 0.04f, 5, Color(0xFFE2B4CE), Color(0xFFC98EB0), Color(0xFFF3D9E6), Color(0xFFB07A9E), wide = 0.6f)
    }
}

// ---------- 5. Звёздная мечта: плывущие облака и звёзды справа налево ----------

private fun DrawScope.starDream(t: Float, stars: List<Star>) {
    val w = size.width; val h = size.height
    drawRect(brush = Brush.verticalGradient(
        0f to Color(0xFF191A3D), 0.45f to Color(0xFF35306A), 0.75f to Color(0xFF6B4E8C), 1f to Color(0xFF9B5F86)))
    // облака: плывут справа налево, по кругу
    val cy = floatArrayOf(0.16f, 0.36f, 0.55f, 0.72f, 0.86f)
    val cx = floatArrayOf(0.10f, 0.55f, 0.85f, 0.30f, 0.70f)
    val ck = intArrayOf(1, 1, 2, 1, 1)
    val offX = floatArrayOf(-0.10f, 0f, 0.10f, 0.05f, -0.05f)
    val offY = floatArrayOf(0f, -0.03f, 0f, 0.02f, 0.02f)
    for (i in cy.indices) {
        val x = (frac(cx[i] - ck[i] * t) * 1.6f - 0.3f) * w
        val y = h * cy[i]
        val col = if (i % 2 == 0) Color(0xFFD59AB0) else Color(0xFFB48CC8)
        for (j in offX.indices) {
            val c = Offset(x + offX[j] * w * 1.4f, y + offY[j] * h)
            val r = w * 0.17f
            drawCircle(brush = Brush.radialGradient(listOf(col.copy(alpha = 0.32f), Color.Transparent), center = c, radius = r),
                radius = r, center = c)
        }
    }
    // звёзды: ссыпаются с правого края и плывут налево
    for (s in stars) {
        val f = frac(s.x + s.k * t)
        val x = w * (1.05f - f * 1.1f)
        val y = h * (0.06f + s.y * 0.45f) + (1f - f) * h * 0.22f + px(6f) * ph(t, 6, s.p)
        val tw = 0.65f + 0.35f * ph(t, 10, s.p)
        val r = px(2.2f) * s.s
        drawCircle(brush = Brush.radialGradient(listOf(Color(0xFFFFB05A).copy(alpha = 0.7f * tw), Color.Transparent),
            center = Offset(x, y), radius = r * 4.5f), radius = r * 4.5f, center = Offset(x, y))
        drawCircle(Color(0xFFFFE9C4).copy(alpha = tw), r * 0.7f, Offset(x, y))
    }
}

// ---------- 6. Ретро-бассейн: круг качается на воде ----------

private fun DrawScope.retroPool(t: Float) {
    val w = size.width; val h = size.height
    drawRect(brush = Brush.verticalGradient(
        0f to Color(0xFF0A2547), 0.35f to Color(0xFF0F4A78), 0.7f to Color(0xFF12708F), 1f to Color(0xFF1AA3B5)))
    // розово-фиолетовая волна сверху
    val wave = Path().apply {
        moveTo(w * 0.45f, 0f)
        cubicTo(w * (0.35f + 0.03f * ph(t, 4)), h * 0.10f, w * 0.80f, h * (0.12f + 0.01f * ph(t, 5)), w, h * 0.22f)
        lineTo(w, 0f); close()
    }
    drawPath(wave, Brush.linearGradient(listOf(Color(0xFFD455C8).copy(alpha = 0.6f), Color(0xFF7A3DD6).copy(alpha = 0.6f)),
        start = Offset(w * 0.4f, 0f), end = Offset(w, h * 0.2f)))
    // волны воды
    for (j in 0 until 6) {
        val base = h * (0.26f + 0.13f * j)
        val amp = px(7f)
        val p = Path()
        var x = 0f
        p.moveTo(0f, base)
        while (x <= w) {
            p.lineTo(x, base + amp * sin(TAU * (x / (w * 0.7f) + 3 * t + j * 0.17f)))
            x += px(10f)
        }
        drawPath(p, Color.White.copy(alpha = 0.12f), style = Stroke(px(2f)))
    }
    // круг
    val cx = w * 0.72f + w * 0.01f * ph(t, 3)
    val cy = h * 0.215f + px(8f) * ph(t, 6)
    val c = Offset(cx, cy)
    drawOval(Color.Black.copy(alpha = 0.18f), Offset(cx - w * 0.26f, cy + w * 0.12f), Size(w * 0.52f, w * 0.10f))
    rotate(ph(t, 4, 0.1f) * 6f, c) {
        val ring = Brush.linearGradient(listOf(Color(0xFFFF5AD0), Color(0xFF8A3DFF)),
            start = Offset(cx - w * 0.3f, cy - w * 0.15f), end = Offset(cx + w * 0.3f, cy + w * 0.15f))
        drawOval(ring, Offset(cx - w * 0.28f, cy - w * 0.13f), Size(w * 0.56f, w * 0.26f), style = Stroke(w * 0.1f))
        drawOval(Color.White.copy(alpha = 0.35f), Offset(cx - w * 0.29f, cy - w * 0.145f), Size(w * 0.56f, w * 0.26f), style = Stroke(w * 0.016f))
        drawOval(Color.White.copy(alpha = 0.18f), Offset(cx - w * 0.245f, cy - w * 0.10f), Size(w * 0.49f, w * 0.20f), style = Stroke(px(1.5f)))
    }
}

// ---------- 7. Фиолетовое небо: движущиеся звёзды ----------

private fun DrawScope.purpleSky(t: Float, stars: List<Star>) {
    val w = size.width; val h = size.height
    drawRect(brush = Brush.verticalGradient(0f to Color(0xFF0B0716), 1f to Color(0xFF1A0F33)))
    val a = Offset(w * 1.1f, -h * 0.1f); val b = Offset(w * 0.2f, h * 0.9f)
    drawLine(Color(0xFF9A6BDC).copy(alpha = 0.05f), a, b, w * 0.55f)
    drawLine(Color(0xFF9A6BDC).copy(alpha = 0.07f), a, b, w * 0.38f)
    drawLine(Color(0xFFB48CF0).copy(alpha = 0.09f), a, b, w * 0.22f)
    drawLine(Color(0xFFC9A8FF).copy(alpha = 0.10f), a, b, w * 0.10f)
    for (s in stars) {
        // x уходит влево, y — вниз: звёзды плывут по диагонали
        val x = w * (1.02f - frac(s.x + s.k * t) * 1.04f)
        val y = h * (frac(s.y + (s.k / 2) * t) * 1.04f - 0.02f)
        val tw = 0.5f + 0.5f * ph(t, 12, s.p)
        val r = px(1.1f) * s.s * (1f + 0.5f * s.k / 6f)
        if (s.s > 1.2f) {
            drawCircle(brush = Brush.radialGradient(listOf(Color(0xFFD9C2FF).copy(alpha = 0.5f * tw), Color.Transparent),
                center = Offset(x, y), radius = r * 5f), radius = r * 5f, center = Offset(x, y))
        }
        drawCircle(Color.White.copy(alpha = 0.35f + 0.65f * tw), r, Offset(x, y))
    }
}
