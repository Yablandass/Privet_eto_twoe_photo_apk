package app.planner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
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
import androidx.compose.ui.graphics.drawscope.translate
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

/** Время фона 0..1 по кругу за минуту. Без анимации стоит на нуле (неподвижная картинка). */
@Composable
fun rememberBgTime(animate: Boolean): State<Float> =
    if (animate) {
        val inf = rememberInfiniteTransition(label = "bg")
        inf.animateFloat(0f, 1f, infiniteRepeatable(tween(PERIOD_MS, easing = LinearEasing)), label = "t")
    } else remember { mutableStateOf(0f) }

@Composable
fun ThemeBackground(theme: AppTheme, tState: State<Float>, modifier: Modifier = Modifier) {
    val dreamStars = remember { makeStars(70, 11, intArrayOf(3, 4, 5, 6)) }
    val skyStars = remember { makeStars(120, 23, intArrayOf(2, 4, 6)) }
    Canvas(modifier.fillMaxSize()) {
        val t = tState.value   // читаем тут, чтобы перерисовывался только фон
        when (theme) {
            AppTheme.FRUTIGER -> frutiger(t)
            AppTheme.CYAN_ORANGE -> cyanOrange(t)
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

// ---------- 1. Frutiger Aero (оранжевая): первоначальный фон: жидкая лента и покачивающиеся пузырьки ----------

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
    // ещё цветы: слева и по центру, в верхней части экрана
    val orangePetal = Color(0xFFFFA24D); val orangeEdge = Color(0xFFE5702A)
    rotate(ph(t, 5, 0.4f) * 5f, Offset(-w * 0.05f, h * 0.40f)) {
        val c = Offset(w * 0.14f, h * 0.27f)
        stem(Offset(-w * 0.05f, h * 0.40f), c, stemC, px(5f))
        flower(c, w * 0.11f, 5, petal, edge, mid, dot, wide = 0.62f, midScale = 0.24f)
    }
    rotate(ph(t, 6, 0.8f) * 6f, Offset(-w * 0.05f, h * 0.12f)) {
        val c = Offset(w * 0.07f, h * 0.05f)
        stem(Offset(-w * 0.05f, h * 0.12f), c, stemC, px(3f))
        flower(c, w * 0.06f, 5, orangePetal, orangeEdge, Color(0xFFFFE08A), dot, wide = 0.62f, midScale = 0.24f)
    }
    rotate(ph(t, 8, 0.1f) * 5f, Offset(w * 0.30f, h * 0.42f)) {
        val c = Offset(w * 0.33f, h * 0.21f)
        stem(Offset(w * 0.30f, h * 0.42f), c, stemC, px(4f))
        flower(c, w * 0.075f, 5, orangePetal, orangeEdge, Color(0xFFFFE08A), dot, wide = 0.62f, midScale = 0.24f)
    }
    rotate(ph(t, 7, 0.9f) * 6f, Offset(w * 1.1f, h * 0.55f)) {
        val c = Offset(w * 0.9f, h * 0.36f)
        stem(Offset(w * 1.1f, h * 0.55f), c, stemC, px(4f))
        flower(c, w * 0.07f, 5, petal, edge, mid, dot, wide = 0.62f, midScale = 0.24f)
    }
    rotate(ph(t, 5, 0.7f) * 4f, Offset(w * 0.55f, h * 0.45f)) {
        val c = Offset(w * 0.57f, h * 0.06f)
        stem(Offset(w * 0.55f, h * 0.45f), c, stemC, px(3f))
        flower(c, w * 0.055f, 5, orangePetal, orangeEdge, Color(0xFFFFE08A), dot, wide = 0.62f, midScale = 0.24f)
    }
    rotate(ph(t, 6, 0.2f) * 5f, Offset(w * 0.2f, h * 0.5f)) {
        val c = Offset(w * 0.22f, h * 0.38f)
        stem(Offset(w * 0.2f, h * 0.5f), c, stemC, px(3f))
        flower(c, w * 0.05f, 5, petal, edge, mid, dot, wide = 0.62f, midScale = 0.24f)
    }
}

// ---------- 4. Суккуленты: пастельные розетки с острыми лепестками дышат и покачиваются ----------

/** Один заострённый лепесток длины len, растущий из точки c вверх (потом поворачивается снаружи). */
private fun leafPath(c: Offset, len: Float, wd: Float): Path = Path().apply {
    moveTo(c.x, c.y)
    cubicTo(c.x - wd, c.y - len * 0.45f, c.x - wd * 0.4f, c.y - len * 0.85f, c.x, c.y - len)
    cubicTo(c.x + wd * 0.4f, c.y - len * 0.85f, c.x + wd, c.y - len * 0.45f, c.x, c.y)
    close()
}

private fun DrawScope.rosette(c: Offset, r: Float, layers: Int, outer: Color, inner: Color, t: Float, phase: Float) {
    scale(1f + 0.025f * ph(t, 6, phase), c) {
        rotate(ph(t, 5, phase) * 4f, c) {
            for (l in 0 until layers) {                 // сначала большие внешние лепестки, потом меньшие внутри
                val f = 1f - l.toFloat() / layers       // 1 → 0.x
                val len = r * (0.35f + 0.65f * f)
                val n = 6 + (layers - l) * 2
                val col = androidx.compose.ui.graphics.lerp(inner, outer, f)
                val edge = androidx.compose.ui.graphics.lerp(col, Color.White, 0.35f)
                val leaf = leafPath(c, len, len * 0.34f)
                for (i in 0 until n) {
                    rotate(360f / n * i + l * 17f, c) {
                        drawPath(leaf, col)
                        drawPath(leaf, edge, style = Stroke(px(0.9f)))
                    }
                }
            }
            drawCircle(androidx.compose.ui.graphics.lerp(inner, Color.White, 0.2f), r * 0.07f, c)
        }
    }
}

private fun DrawScope.succulent(t: Float) {
    val w = size.width; val h = size.height
    drawRect(brush = Brush.verticalGradient(0f to Color(0xFFB4C4BE), 0.55f to Color(0xFFA7AAAE), 1f to Color(0xFFB59DA9)))
    drawOval(Color(0xFFE0D3CF).copy(alpha = 0.5f), Offset(w * 0.45f, h * 0.10f), Size(w * 0.9f, h * 0.5f), style = Stroke(px(26f)))
    val pink = Color(0xFFF0CFDD); val pinkIn = Color(0xFFD9B8C9)
    val sage = Color(0xFFB9D0C2); val sageIn = Color(0xFF9DB7A9)
    val lilac = Color(0xFFD6CCE4); val lilacIn = Color(0xFFB9ABCC)
    rosette(Offset(w * 0.28f, h * 0.20f), w * 0.26f, 4, pink, pinkIn, t, 0.0f)
    rosette(Offset(w * 0.74f, h * 0.15f), w * 0.15f, 4, sage, sageIn, t, 0.2f)
    rosette(Offset(w * 0.92f, h * 0.06f), w * 0.10f, 3, sage, sageIn, t, 0.4f)
    rosette(Offset(w * 0.56f, h * 0.05f), w * 0.11f, 3, lilac, lilacIn, t, 0.6f)
    rosette(Offset(w * 0.88f, h * 0.29f), w * 0.12f, 3, pink, pinkIn, t, 0.8f)
    rosette(Offset(w * 0.52f, h * 0.30f), w * 0.11f, 3, sage, sageIn, t, 0.1f)
    rosette(Offset(w * 0.06f, h * 0.05f), w * 0.12f, 3, lilac, lilacIn, t, 0.3f)
    rosette(Offset(w * 0.08f, h * 0.38f), w * 0.10f, 3, sage, sageIn, t, 0.5f)
    rosette(Offset(w * 0.34f, h * 0.43f), w * 0.08f, 3, pink, pinkIn, t, 0.7f)
    rosette(Offset(w * 0.68f, h * 0.40f), w * 0.07f, 3, lilac, lilacIn, t, 0.9f)
    rosette(Offset(w * 0.46f, h * 0.17f), w * 0.07f, 3, pink, pinkIn, t, 0.45f)
    // розовый цветок на стебле
    val pivot = Offset(w * 1.02f, h * 0.42f)
    rotate(ph(t, 7, 0.2f) * 6f, pivot) {
        val top = Offset(w * 0.80f, h * 0.22f)
        stem(pivot, top, Color(0xFFC79BB8), px(5f))
        flower(top, w * 0.06f, 5, Color(0xFFF2D0E2), Color(0xFFDDA9C6), Color(0xFFFBEAF2), Color(0xFFC79BB8), wide = 0.6f)
        flower(Offset(w * 0.90f, h * 0.31f), w * 0.04f, 5, Color(0xFFF2D0E2), Color(0xFFDDA9C6), Color(0xFFFBEAF2), Color(0xFFC79BB8), wide = 0.6f)
    }
}

// ---------- 5. Облачный закат: густые тёмно-оранжевые облака качаются, посередине небо, звёзды плывут очень медленно ----------

/** Ряд облачных «шапок», плотно налезающих друг на друга. Ряд медленно плывёт и качается. */
private fun DrawScope.cloudRow(yFrac: Float, r: Float, t: Float, dir: Int, k: Int, base: Color, light: Color) {
    val w = size.width; val h = size.height
    val n = 9
    for (i in 0 until n) {
        // за минуту ряд сдвигается ровно на три «шага», поэтому круг времени замыкается без скачка
        val u = frac((i + 3f * dir * t) / n)
        val x = (u * 1.4f - 0.2f) * w + px(12f) * ph(t, 2, i * 0.17f + k * 0.1f)
        val y = h * yFrac + px(((i * 37 + k * 11) % 5 - 2) * 5f) + px(6f) * ph(t, 3, i * 0.31f + k * 0.2f)
        val rr = r * (0.85f + 0.3f * ((i + k) % 3) / 2f)
        drawCircle(base, rr, Offset(x, y))
        drawCircle(light.copy(alpha = 0.55f), rr * 0.7f, Offset(x - rr * 0.12f, y - rr * 0.22f))
    }
}

private fun DrawScope.starDream(t: Float, stars: List<Star>) {
    val w = size.width; val h = size.height
    // тёмное закатное небо: посередине кусок тёмно-оранжевого неба
    drawRect(brush = Brush.verticalGradient(
        0f to Color(0xFF1B0E1A), 0.30f to Color(0xFF4A1A12), 0.42f to Color(0xFF9C3D10),
        0.56f to Color(0xFF5A1E10), 1f to Color(0xFF2A1210)))
    // звёзды в просвете неба, очень медленно справа налево
    for (s in stars) {
        val f = frac(s.x + t)
        val x = w * (1.05f - f * 1.1f)
        val y = h * (0.30f + 0.26f * s.y) + px(4f) * ph(t, 2, s.p)
        val tw = 0.7f + 0.3f * ph(t, 4, s.p)
        val r = px(2.2f) * s.s
        drawCircle(brush = Brush.radialGradient(listOf(Color(0xFFFFB05A).copy(alpha = 0.6f * tw), Color.Transparent),
            center = Offset(x, y), radius = r * 4.5f), radius = r * 4.5f, center = Offset(x, y))
        drawCircle(Color(0xFFFFF1D6).copy(alpha = tw), r * 0.7f, Offset(x, y))
    }
    // верхний облачный пояс (дальние ряды темнее)
    // самые верхние облака светлее (как нижние), к просвету неба темнее
    // порядок слоёв: чем выше ряд и светлее, тем выше он лежит; поэтому рисуем от тёмного нижнего к светлому верхнему
    cloudRow(0.23f, w * 0.17f, t, -1, 3, Color(0xFF662C14), Color(0xFF874420))
    cloudRow(0.16f, w * 0.18f, t, 1, 2, Color(0xFF7E3A1A), Color(0xFFA25A26))
    cloudRow(0.09f, w * 0.19f, t, -1, 1, Color(0xFF9A4A22), Color(0xFFC06C2E))
    cloudRow(0.02f, w * 0.20f, t, 1, 0, Color(0xFFB8602A), Color(0xFFDE8A3C))
    // нижний облачный пояс (ближе — светлее)
    cloudRow(0.62f, w * 0.20f, t, -1, 4, Color(0xFF6A2A14), Color(0xFF8E4018))
    cloudRow(0.70f, w * 0.21f, t, 1, 5, Color(0xFF7E3418), Color(0xFFA64F20))
    cloudRow(0.78f, w * 0.22f, t, -1, 6, Color(0xFF944220), Color(0xFFBE6228))
    cloudRow(0.86f, w * 0.23f, t, 1, 7, Color(0xFFA8501F), Color(0xFFD0742E))
    cloudRow(0.95f, w * 0.24f, t, -1, 8, Color(0xFFB8602A), Color(0xFFDE8A3C))
}

// ---------- 6. Ретро-бассейн: плитка, два лежака, бассейн с покачивающимся фламинго ----------

// vararg для Offset запрещён, поэтому отдельные варианты на 3, 4 и 5 точек
private fun DrawScope.polyList(c: Color, p: List<Offset>) {
    val path = Path()
    p.forEachIndexed { i, o -> if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
    path.close()
    drawPath(path, c)
}
private fun DrawScope.poly(c: Color, a: Offset, b: Offset, d: Offset) = polyList(c, listOf(a, b, d))
private fun DrawScope.poly(c: Color, a: Offset, b: Offset, d: Offset, e: Offset) = polyList(c, listOf(a, b, d, e))
private fun DrawScope.poly(c: Color, a: Offset, b: Offset, d: Offset, e: Offset, f: Offset) = polyList(c, listOf(a, b, d, e, f))

private fun DrawScope.retroPool(t: Float) {
    val w = size.width; val h = size.height
    // одинаковый масштаб по обеим осям (иначе на длинных экранах всё вытягивается); лишнее место уходит вниз, на пол
    val s = w / 941f
    val dy = ((h - 1672f * s) * 0.35f).coerceAtLeast(0f)
    fun P(x: Float, y: Float) = Offset(x * s, y * s + dy)
    fun oval(c: Color, cx: Float, cy: Float, rx: Float, ry: Float) = drawOval(c, P(cx - rx, cy - ry), Size(rx * 2 * s, ry * 2 * s))
    val floorY = 430f * s + dy

    // стена и пол
    drawRect(brush = Brush.verticalGradient(0f to Color(0xFF0B3250), 1f to Color(0xFF0F4A66), endY = floorY), size = Size(w, floorY))
    drawRect(brush = Brush.verticalGradient(
        listOf(Color(0xFF176E89), Color(0xFF1E8EA0), Color(0xFF2AA9B3)), startY = floorY, endY = h),
        topLeft = Offset(0f, floorY), size = Size(w, h - floorY))
    // плитка только на полу: рисуем внутри прямоугольника пола, на стену она не заходит
    clipRect(0f, floorY, w, h) {
        val grid = Color.White.copy(alpha = 0.12f)
        for (k in 0..18) { val y = 430f + k * k * 4.6f + k * 14f; drawLine(grid, P(0f, y), P(941f, y), px(1.2f)) }
        for (x0 in -1600..2500 step 230) {
            // линия идёт к точке схода (470; 300) и начинается ровно на границе стены и пола
            val xTop = 470f + (x0 - 470f) * (430f - 300f) / (1672f - 300f)
            drawLine(grid, P(xTop, 430f), P(x0.toFloat(), 1672f), px(1.2f))
        }
    }

    // потолочные светильники и конусы света
    fun lamp(x: Float, y: Float, depth: Float, half: Float) {
        val cone = Path().apply { moveTo(P(x, y + 14f).x, P(x, y + 14f).y); lineTo(P(x - half, y + depth).x, P(x - half, y + depth).y); lineTo(P(x + half, y + depth).x, P(x + half, y + depth).y); close() }
        drawPath(cone, Brush.verticalGradient(listOf(Color(0xFFF2D88A).copy(alpha = 0.42f), Color.Transparent), startY = P(0f, y).y, endY = P(0f, y + depth).y))
        poly(Color(0xFF0A2438), P(x - 28f, y - 20f), P(x + 28f, y - 20f), P(x + 22f, y + 8f), P(x - 22f, y + 8f))
        poly(Color(0xFFF2D88A), P(x - 20f, y + 8f), P(x + 20f, y + 8f), P(x + 16f, y + 14f), P(x - 16f, y + 14f))
    }
    lamp(495f, 275f, 130f, 80f); lamp(850f, 275f, 130f, 80f)

    // лежак: спинка и сиденье — параллелограммы, снизу тёмная боковая грань и ножки
    val chair = Color(0xFF9FBBDE); val chairDark = Color(0xFF6E8DBA); val slat = Color(0xFF6F8EBB)
    fun lounger(ax: Float, ay: Float) {   // (ax, ay) — левый верхний угол спинки
        val bA = P(ax, ay); val bB = P(ax + 85f, ay - 12f); val bC = P(ax + 145f, ay + 122f); val bD = P(ax + 60f, ay + 134f)
        val sE = P(ax + 265f, ay + 157f); val sF = P(ax + 182f, ay + 170f)
        // боковая грань
        poly(chairDark, P(ax + 60f, ay + 134f), P(ax + 145f, ay + 122f), P(ax + 145f, ay + 136f), P(ax + 60f, ay + 148f))
        poly(chairDark, bD, bC, sE, sF)
        poly(chairDark, P(ax + 182f, ay + 170f), P(ax + 265f, ay + 157f), P(ax + 265f, ay + 171f), P(ax + 182f, ay + 184f))
        // ножки: по одной под каждым из четырёх углов сиденья (левый, дальний, правый, ближний к нам)
        drawLine(chairDark, P(ax + 62f, ay + 146f), P(ax + 64f, ay + 200f), 6f * s)
        drawLine(chairDark, P(ax + 147f, ay + 134f), P(ax + 149f, ay + 188f), 6f * s)
        drawLine(chairDark, P(ax + 265f, ay + 171f), P(ax + 267f, ay + 215f), 6f * s)
        drawLine(chairDark, P(ax + 184f, ay + 184f), P(ax + 186f, ay + 228f), 6f * s)
        // верх: спинка и сиденье, на спинке перекладины
        poly(chair, bA, bB, bC, bD)
        poly(chair, bD, bC, sE, sF)
        for (i in 1..3) {
            val f = i / 4f
            drawLine(slat, Offset(bA.x + (bD.x - bA.x) * f, bA.y + (bD.y - bA.y) * f), Offset(bB.x + (bC.x - bB.x) * f, bB.y + (bC.y - bB.y) * f), 3f * s)
        }
    }
    lounger(38f, 322f)
    lounger(-62f, 372f)

    // столик с напитком
    drawLine(Color(0xFF6E8DBA), P(250f, 405f), P(250f, 445f), 6f * s)
    oval(Color(0xFF8FB2DB), 250f, 405f, 48f, 9f)
    drawRect(Color(0xFF54B8E8).copy(alpha = 0.9f), P(235f, 350f), Size(33f * s, 54f * s))
    drawLine(Color(0xFFFFA24D), P(256f, 352f), P(270f, 326f), 4f * s)

    // растение в горшке, листья чуть качаются
    val base = P(365f, 392f)
    for ((ang, leaf) in listOf(-42f to Color(0xFF1F6B63), -16f to Color(0xFF2A7F72), 10f to Color(0xFF1F6B63), 36f to Color(0xFF2A7F72), 0f to Color(0xFF256F66))) {
        rotate(ang + 3f * ph(t, 5, ang / 90f), base) {
            drawOval(leaf, Offset(base.x - 20f * s, base.y - 120f * s), Size(40f * s, 125f * s))
        }
    }
    poly(Color(0xFF7CA3D9), P(335f, 385f), P(397f, 385f), P(386f, 432f), P(346f, 432f))

    // бассейн: центр далеко справа, поэтому на экране видна примерно половина; остальное за краем
    val pcx = 870f; val pcy = 560f
    oval(Color(0xFF1D6A86), pcx, pcy + 48f, 490f, 188f)          // стенка борта
    oval(Color(0xFF3F9AAE), pcx, pcy, 490f, 188f)                // верх борта
    oval(Color(0xFF2B7F96), pcx + 6f, pcy - 4f, 440f, 156f)      // внутренняя кромка
    val waterRect = Rect(P(pcx + 6f - 430f, pcy - 4f - 148f), Size(860f * s, 296f * s))
    clipPath(Path().apply { addOval(waterRect) }) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2698B8), Color(0xFF0F5F86)), startY = waterRect.top, endY = waterRect.bottom), waterRect.topLeft, waterRect.size)
        for (j in 0 until 5) {
            val yy = 440f + j * 55f
            val path = Path()
            var first = true
            var xx = 420f
            while (xx <= 1100f) {
                val yv = yy + 9f * kotlin.math.sin(TAU * ((xx - 420f) / 150f + (if (j % 2 == 0) 6 else -6) * t + j * 0.2f))
                val o = P(xx, yv)
                if (first) { path.moveTo(o.x, o.y); first = false } else path.lineTo(o.x, o.y)
                xx += 12f
            }
            drawPath(path, Color.White.copy(alpha = 0.22f), style = Stroke(px(2.2f), cap = StrokeCap.Round))
        }
    }

    // фламинго качается на воде
    val bob = 7f * ph(t, 6) * s
    val tilt = 2.5f * ph(t, 6, 0.2f)
    translate(0f, bob) {
        rotate(tilt, P(800f, 520f)) {
          // фламинго увеличен примерно на половину площади (в 1,22 раза по размеру) вместе со всеми частями
          scale(1.22f, P(780f, 540f)) {
            oval(Color(0xFF8A2A6A).copy(alpha = 0.25f), 800f, 582f - 3f * ph(t, 6), 125f, 24f)   // отражение
            // дальнее крыло: ниже всех слоёв фламинго
            val farWing = Path().apply {
                moveTo(P(745f, 482f).x, P(745f, 482f).y)
                cubicTo(P(780f, 440f).x, P(780f, 440f).y, P(860f, 440f).x, P(860f, 440f).y, P(905f, 478f).x, P(905f, 478f).y)
                cubicTo(P(860f, 492f).x, P(860f, 492f).y, P(790f, 496f).x, P(790f, 496f).y, P(745f, 482f).x, P(745f, 482f).y)
            }
            drawPath(farWing, Color(0xFFA83278))
            poly(Color(0xFFF28CC3), P(870f, 468f), P(935f, 498f), P(885f, 548f))                // хвост
            oval(Color(0xFFB63A82), 800f, 534f, 135f, 62f)                                     // тело-круг
            oval(Color(0xFFE5509F), 800f, 518f, 135f, 62f)
            oval(Color(0xFFF58DC4).copy(alpha = 0.55f), 770f, 496f, 70f, 14f)
            oval(Color(0xFF8A2A6A), 797f, 508f, 58f, 22f)
            oval(Color(0xFFB63A82), 797f, 511f, 50f, 17f)
            // шея лежит выше круга
            val neck = Path().apply {
                moveTo(P(682f, 490f).x, P(682f, 490f).y)
                cubicTo(P(632f, 455f).x, P(632f, 455f).y, P(715f, 418f).x, P(715f, 418f).y, P(678f, 362f).x, P(678f, 362f).y)
            }
            drawPath(neck, Color(0xFFB63A82), style = Stroke(36f * s, cap = StrokeCap.Round))
            drawPath(neck, Color(0xFFE5509F), style = Stroke(29f * s, cap = StrokeCap.Round))
            drawCircle(Color(0xFFE5509F), 34f * s, P(680f, 350f))                              // голова поменьше
            poly(Color(0xFFD8D4F0), P(666f, 334f), P(634f, 352f), P(637f, 398f), P(660f, 372f))   // клюв
            poly(Color(0xFF1A1030), P(637f, 376f), P(637f, 398f), P(650f, 386f))
            drawCircle(Color.White, 13f * s, P(690f, 343f))                                    // глаз
            drawCircle(Color(0xFF1A1030), 7f * s, P(692f, 345f))
            // ближнее крыло: выше круга и шеи
            val nearWing = Path().apply {
                moveTo(P(735f, 548f).x, P(735f, 548f).y)
                cubicTo(P(770f, 600f).x, P(770f, 600f).y, P(860f, 610f).x, P(860f, 610f).y, P(910f, 545f).x, P(910f, 545f).y)
                cubicTo(P(860f, 560f).x, P(860f, 560f).y, P(790f, 565f).x, P(790f, 565f).y, P(735f, 548f).x, P(735f, 548f).y)
            }
            drawPath(nearWing, Color(0xFFF06CB0))
            drawPath(nearWing, Color(0xFFB63A82), style = Stroke(2.2f * s))
          }
        }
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
