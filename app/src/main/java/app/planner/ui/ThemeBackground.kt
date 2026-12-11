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

// ---------- 1. Frutiger Aero (оранжевая): стеклянные оранжевые трубки с петлями и пузырьки ----------

/** Одна «стеклянная трубка»: контур из кусочков Безье с лёгким покачиванием. segs — по 8 чисел (доли экрана). */
private fun DrawScope.tube(segs: List<FloatArray>, width: Float, t: Float, k: Int, shift: Float) {
    val w = size.width; val h = size.height
    fun pt(x: Float, y: Float, i: Int) = Offset(
        w * x + px(5f) * ph(t, k, 0.13f * i), h * y + px(7f) * ph(t, k + 1, 0.21f * i)
    )
    val path = Path()
    var n = 0
    segs.forEachIndexed { si, g ->
        if (si == 0) { val p0 = pt(g[0], g[1], n++); path.moveTo(p0.x, p0.y) }
        val a = pt(g[2], g[3], n++); val b = pt(g[4], g[5], n++); val c = pt(g[6], g[7], n++)
        path.cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
    }
    val round = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    // мягкая тень и свечение
    drawPath(path, Color(0xFF7A3A10).copy(alpha = 0.22f), style = Stroke(width * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // тело трубки: переливающийся оранжевый
    val body = Brush.linearGradient(
        listOf(Color(0xFFFFB066), Color(0xFFFF6A00), Color(0xFFFF9A3C), Color(0xFFE85A00)),
        start = Offset(shift, 0f), end = Offset(w + shift, h)
    )
    drawPath(path, body, style = round)
    // светлая сердцевина и блик — стекло
    drawPath(path, Color(0xFFFFD2A0).copy(alpha = 0.38f), style = Stroke(width * 0.55f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    translate(-width * 0.18f, -width * 0.2f) {
        drawPath(path, Color.White.copy(alpha = 0.45f + 0.15f * ph(t, 4, k * 0.3f)),
            style = Stroke(width * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.frutiger(t: Float) {
    val w = size.width; val h = size.height
    // серебристо-серый «металлический» фон
    drawRect(brush = Brush.verticalGradient(0f to Color(0xFFC3C5C9), 0.5f to Color(0xFFA7AAAF), 1f to Color(0xFFBDBFC3)))
    drawRect(brush = Brush.linearGradient(
        listOf(Color.Transparent, Color.White.copy(alpha = 0.22f), Color.Transparent),
        start = Offset(0f, h * 0.2f), end = Offset(w, h * 0.5f)))
    val shift = w * 0.25f * ph(t, 3)
    // сверху: S-образная трубка с петлёй
    tube(listOf(
        floatArrayOf(0.60f, -0.04f, 0.20f, 0.06f, 0.95f, 0.20f, 0.62f, 0.22f),
        floatArrayOf(0.62f, 0.22f, 0.30f, 0.24f, 0.50f, 0.02f, 0.86f, 0.12f),
        floatArrayOf(0.86f, 0.12f, 1.10f, 0.19f, 1.05f, 0.30f, 0.80f, 0.31f)
    ), px(34f), t, 5, shift)
    // справа: стеклянная петля
    tube(listOf(
        floatArrayOf(1.05f, 0.40f, 0.70f, 0.36f, 0.66f, 0.62f, 0.92f, 0.62f),
        floatArrayOf(0.92f, 0.62f, 1.12f, 0.62f, 1.10f, 0.44f, 0.84f, 0.46f)
    ), px(30f), t, 6, shift)
    // снизу слева: большой завиток
    tube(listOf(
        floatArrayOf(-0.08f, 0.66f, 0.30f, 0.60f, 0.55f, 0.78f, 0.36f, 0.90f),
        floatArrayOf(0.36f, 0.90f, 0.18f, 1.02f, -0.02f, 0.92f, 0.12f, 0.80f),
        floatArrayOf(0.12f, 0.80f, 0.22f, 0.72f, 0.40f, 0.74f, 0.52f, 0.86f)
    ), px(36f), t, 7, shift)
    // снизу справа: небольшой завиток
    tube(listOf(
        floatArrayOf(1.08f, 0.84f, 0.80f, 0.80f, 0.62f, 0.96f, 0.78f, 1.04f),
        floatArrayOf(0.78f, 1.04f, 0.92f, 1.10f, 1.00f, 0.96f, 0.90f, 0.92f)
    ), px(28f), t, 8, shift)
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

// ---------- 5. Звёздная мечта: густые тёмно-оранжевые облака качаются, посередине небо, звёзды плывут очень медленно ----------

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
    cloudRow(0.02f, w * 0.20f, t, 1, 0, Color(0xFF4A1C12), Color(0xFF6A2A16))
    cloudRow(0.09f, w * 0.19f, t, -1, 1, Color(0xFF5A2314), Color(0xFF7E3418))
    cloudRow(0.16f, w * 0.18f, t, 1, 2, Color(0xFF6E2C14), Color(0xFF93421C))
    cloudRow(0.23f, w * 0.17f, t, -1, 3, Color(0xFF86361A), Color(0xFFAD5222))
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
    val sx = w / 941f; val sy = h / 1672f      // рисуем в координатах картинки-образца 941×1672
    fun P(x: Float, y: Float) = Offset(x * sx, y * sy)
    fun oval(c: Color, cx: Float, cy: Float, rx: Float, ry: Float) = drawOval(c, P(cx - rx, cy - ry), Size(rx * 2 * sx, ry * 2 * sy))

    // стена и пол
    drawRect(brush = Brush.verticalGradient(0f to Color(0xFF0B3250), 0.25f to Color(0xFF0F4A66), 1f to Color(0xFF0F4A66)),
        size = Size(w, 430f * sy))
    drawRect(brush = Brush.verticalGradient(
        listOf(Color(0xFF176E89), Color(0xFF1E8EA0), Color(0xFF2AA9B3)), startY = 430f * sy, endY = h),
        topLeft = P(0f, 430f), size = Size(w, h - 430f * sy))
    // плитка пола: линии сходятся к точке на горизонте
    val grid = Color.White.copy(alpha = 0.12f)
    for (k in 0..16) { val y = 430f + k * k * 4.6f + k * 14f; drawLine(grid, P(0f, y), P(941f, y), px(1.2f)) }
    for (x0 in -1600..2500 step 230) drawLine(grid, P(470f, 380f), P(x0.toFloat(), 1672f), px(1.2f))

    // потолочные светильники и конусы света
    fun lamp(x: Float, y: Float, depth: Float, half: Float) {
        val cone = Path().apply { moveTo(x * sx, (y + 14f) * sy); lineTo((x - half) * sx, (y + depth) * sy); lineTo((x + half) * sx, (y + depth) * sy); close() }
        drawPath(cone, Brush.verticalGradient(listOf(Color(0xFFF2D88A).copy(alpha = 0.42f), Color.Transparent), startY = y * sy, endY = (y + depth) * sy))
        poly(Color(0xFF0A2438), P(x - 28f, y - 20f), P(x + 28f, y - 20f), P(x + 22f, y + 8f), P(x - 22f, y + 8f))
        poly(Color(0xFFF2D88A), P(x - 20f, y + 8f), P(x + 20f, y + 8f), P(x + 16f, y + 14f), P(x - 16f, y + 14f))
    }
    lamp(385f, 20f, 190f, 80f); lamp(495f, 275f, 130f, 80f); lamp(850f, 275f, 130f, 80f)

    // лежаки
    val chair = Color(0xFF9FBBDE); val chairDark = Color(0xFF7B9AC8); val slat = Color(0xFF5E7CA8)
    poly(chairDark, P(95f, 452f), P(178f, 438f), P(300f, 478f), P(292f, 500f), P(110f, 470f))
    poly(chair, P(38f, 322f), P(130f, 310f), P(178f, 438f), P(88f, 452f))
    for (i in 1..3) drawLine(slat, P(52f + i * 6f, 332f + i * 28f), P(132f + i * 14f, 320f + i * 28f), px(3f))
    drawLine(slat, P(110f, 470f), P(112f, 528f), px(6f)); drawLine(slat, P(285f, 496f), P(287f, 530f), px(6f))
    poly(chairDark, P(-20f, 520f), P(92f, 500f), P(192f, 528f), P(190f, 556f), P(-20f, 585f))
    poly(chair, P(-20f, 360f), P(26f, 366f), P(92f, 500f), P(-20f, 522f))
    for (i in 1..3) drawLine(slat, P(-10f, 380f + i * 34f), P(40f + i * 14f, 392f + i * 30f), px(3f))
    drawLine(slat, P(150f, 540f), P(152f, 585f), px(6f))

    // столик с напитком
    drawLine(Color(0xFF6E8DBA), P(250f, 405f), P(250f, 445f), px(6f))
    oval(Color(0xFF8FB2DB), 250f, 405f, 48f, 9f)
    drawRect(Color(0xFF54B8E8).copy(alpha = 0.9f), P(235f, 350f), Size(33f * sx, 54f * sy))
    drawLine(Color(0xFFFFA24D), P(256f, 352f), P(270f, 326f), px(4f))

    // растение в горшке, листья чуть качаются
    val base = P(365f, 392f)
    for ((ang, leaf) in listOf(-42f to Color(0xFF1F6B63), -16f to Color(0xFF2A7F72), 10f to Color(0xFF1F6B63), 36f to Color(0xFF2A7F72), 0f to Color(0xFF256F66))) {
        rotate(ang + 3f * ph(t, 5, ang / 90f), base) {
            drawOval(leaf, Offset(base.x - 20f * sx, base.y - 120f * sy), Size(40f * sx, 125f * sy))
        }
    }
    poly(Color(0xFF7CA3D9), P(335f, 385f), P(397f, 385f), P(386f, 432f), P(346f, 432f))

    // бассейн: борт со стенкой, вода
    oval(Color(0xFF1D6A86), 715f, 600f, 345f, 190f)          // стенка борта (нижняя часть)
    oval(Color(0xFF3F9AAE), 715f, 555f, 345f, 190f)          // верх борта
    oval(Color(0xFF2B7F96), 722f, 552f, 305f, 160f)          // внутренняя кромка
    val waterRect = Rect(P(722f - 292f, 548f - 150f), Size(584f * sx, 300f * sy))
    val waterPath = Path().apply { addOval(waterRect) }
    clipPath(waterPath) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF2698B8), Color(0xFF0F5F86)), startY = waterRect.top, endY = waterRect.bottom), waterRect.topLeft, waterRect.size)
        // качающиеся волны
        for (j in 0 until 6) {
            val yy = 430f + j * 50f
            val path = Path()
            var first = true
            var xx = 430f
            while (xx <= 1020f) {
                val yv = yy + 9f * kotlin.math.sin(TAU * ((xx - 430f) / 150f + (if (j % 2 == 0) 6 else -6) * t + j * 0.2f))
                if (first) { path.moveTo(xx * sx, yv * sy); first = false } else path.lineTo(xx * sx, yv * sy)
                xx += 12f
            }
            drawPath(path, Color.White.copy(alpha = 0.22f), style = Stroke(px(2.2f), cap = StrokeCap.Round))
        }
    }

    // фламинго качается на воде
    val bob = 7f * ph(t, 6) * sy
    val tilt = 2.5f * ph(t, 6, 0.2f)
    oval(Color(0xFFE24E9E).copy(alpha = 0.22f), 800f, 590f - 3f * ph(t, 6), 125f, 26f)     // отражение
    translate(0f, bob) {
        rotate(tilt, P(800f, 520f)) {
            // крыло и хвост
            poly(Color(0xFFF28CC3), P(870f, 470f), P(930f, 500f), P(880f, 545f))
            // шея и голова
            val neck = Path().apply {
                moveTo(705f * sx, 480f * sy)
                cubicTo(655f * sx, 440f * sy, 745f * sx, 420f * sy, 705f * sx, 360f * sy)
            }
            drawPath(neck, Color(0xFFB63A82), style = Stroke(46f * sx, cap = StrokeCap.Round))
            drawPath(neck, Color(0xFFE5509F), style = Stroke(38f * sx, cap = StrokeCap.Round))
            // тело-круг
            oval(Color(0xFFB63A82), 800f, 532f, 135f, 62f)
            oval(Color(0xFFE5509F), 800f, 516f, 135f, 62f)
            oval(Color(0xFFF58DC4).copy(alpha = 0.55f), 775f, 495f, 70f, 14f)               // блик
            oval(Color(0xFF8A2A6A), 795f, 506f, 58f, 22f)                                    // дырка круга
            oval(Color(0xFFB63A82), 795f, 509f, 50f, 17f)
            // голова, клюв, глаз
            drawCircle(Color(0xFFE5509F), 42f * sx, P(708f, 350f))
            poly(Color(0xFFD8D4F0), P(690f, 330f), P(650f, 352f), P(652f, 408f), P(682f, 372f))
            poly(Color(0xFF1A1030), P(652f, 380f), P(652f, 408f), P(668f, 392f))
            drawCircle(Color.White, 10f * sx, P(716f, 343f))
            drawCircle(Color(0xFF1A1030), 5.5f * sx, P(718f, 344f))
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
