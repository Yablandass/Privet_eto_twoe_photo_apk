package app.planner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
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

@Composable
fun ThemeBackground(theme: AppTheme, animate: Boolean, modifier: Modifier = Modifier) {
    // Время считаем сами по кадрам, а не через системные анимации Compose: у них масштаб скорости зависит от
    // настроек телефона (в режиме энергосбережения он бывает 0), и после выключения режима они могли не оживать.
    val tState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        if (!animate) { tState.floatValue = 0f; return@LaunchedEffect }
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> tState.floatValue = ((now - start) / 1_000_000L % PERIOD_MS).toFloat() / PERIOD_MS }
        }
    }
    val dreamStars = remember { makeStars(70, 11, intArrayOf(3, 4, 5, 6)) }
    val skyStars = remember { makeStars(120, 23, intArrayOf(2, 4, 6)) }
    Canvas(modifier.fillMaxSize()) {
        val t = tState.floatValue   // читаем тут, чтобы перерисовывался только фон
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

// ---------- 5. Звёздная мечта: закатное небо, оранжевые облака и звёзды справа налево ----------

/** Облако: несколько круглых «шапок» с плоским низом. */
private fun DrawScope.cloud(x: Float, y: Float, s: Float, col: Color, alpha: Float) {
    val bumps = arrayOf(
        floatArrayOf(-0.9f, 0.10f, 0.55f), floatArrayOf(-0.4f, -0.12f, 0.75f), floatArrayOf(0.25f, -0.05f, 0.85f),
        floatArrayOf(0.85f, 0.12f, 0.55f)
    )
    for (b in bumps) {
        val c = Offset(x + b[0] * s, y + b[1] * s); val r = b[2] * s
        drawCircle(brush = Brush.radialGradient(
            listOf(Color(0xFFFFD2A8).copy(alpha = alpha), col.copy(alpha = alpha * 0.85f), col.copy(alpha = 0f)),
            center = Offset(c.x, c.y - r * 0.25f), radius = r * 1.15f), radius = r * 1.15f, center = c)
    }
}

private fun DrawScope.starDream(t: Float, stars: List<Star>) {
    val w = size.width; val h = size.height
    // закат: тёмно-тёплый верх, оранжевая середина, персиковый низ
    drawRect(brush = Brush.verticalGradient(
        0f to Color(0xFF3B1F3A), 0.35f to Color(0xFFB8452A), 0.65f to Color(0xFFF08A3C), 1f to Color(0xFFFFC9A0)))
    // облака двух слоёв: дальние медленнее и бледнее, ближние быстрее
    val cy = floatArrayOf(0.14f, 0.30f, 0.46f, 0.62f, 0.78f, 0.90f)
    val cx = floatArrayOf(0.15f, 0.60f, 0.85f, 0.30f, 0.70f, 0.45f)
    for (i in cy.indices) {
        val near = i % 2 == 1
        val x = (frac(cx[i] - (if (near) 2 else 1) * t) * 1.7f - 0.35f) * w
        val col = if (near) Color(0xFFFF9A4A) else Color(0xFFE5703A)
        cloud(x, h * cy[i], w * (if (near) 0.20f else 0.15f), col, if (near) 0.75f else 0.5f)
    }
    // звёзды: ссыпаются с правого края и плывут налево
    for (s in stars) {
        val f = frac(s.x + s.k * t)
        val x = w * (1.05f - f * 1.1f)
        val y = h * (0.04f + s.y * 0.40f) + (1f - f) * h * 0.18f + px(6f) * ph(t, 6, s.p)
        val tw = 0.65f + 0.35f * ph(t, 10, s.p)
        val r = px(2.2f) * s.s
        drawCircle(brush = Brush.radialGradient(listOf(Color(0xFFFFB05A).copy(alpha = 0.7f * tw), Color.Transparent),
            center = Offset(x, y), radius = r * 4.5f), radius = r * 4.5f, center = Offset(x, y))
        drawCircle(Color(0xFFFFF1D6).copy(alpha = tw), r * 0.7f, Offset(x, y))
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
    // надувной малиновый фламинго
    val cx = w * 0.70f + w * 0.01f * ph(t, 3)
    val cy = h * 0.225f + px(8f) * ph(t, 6)
    val c = Offset(cx, cy)
    val ringR = w * 0.27f
    drawOval(Color.Black.copy(alpha = 0.18f), Offset(cx - ringR, cy + w * 0.10f), Size(ringR * 2f, w * 0.09f))
    rotate(ph(t, 4, 0.1f) * 5f, c) {
        val rasp = Color(0xFFD81B60); val raspDark = Color(0xFF9C1450); val raspLight = Color(0xFFFF5C93)
        val ringTL = Offset(cx - ringR, cy - w * 0.12f)
        val ringSize = Size(ringR * 2f, w * 0.24f)
        // хвостик справа
        val tail = Path().apply {
            moveTo(cx + ringR * 0.85f, cy - w * 0.02f)
            quadraticBezierTo(cx + ringR * 1.25f, cy - w * 0.10f, cx + ringR * 1.15f, cy + w * 0.03f)
            close()
        }
        drawPath(tail, rasp)
        // шея: изгиб вверх от левой части круга
        val neck = Path().apply {
            moveTo(cx - ringR * 0.75f, cy - w * 0.03f)
            cubicTo(cx - ringR * 1.25f, cy - w * 0.12f, cx - ringR * 0.45f, cy - w * 0.20f, cx - ringR * 0.80f, cy - w * 0.31f)
        }
        drawPath(neck, raspDark, style = Stroke(w * 0.062f, cap = StrokeCap.Round))
        drawPath(neck, rasp, style = Stroke(w * 0.048f, cap = StrokeCap.Round))
        // сам круг
        drawOval(Brush.linearGradient(listOf(raspLight, rasp, raspDark),
            start = Offset(cx - ringR, cy - w * 0.1f), end = Offset(cx + ringR, cy + w * 0.12f)),
            ringTL, ringSize, style = Stroke(w * 0.095f))
        drawOval(Color.White.copy(alpha = 0.35f), Offset(ringTL.x + w * 0.01f, ringTL.y - w * 0.012f),
            ringSize, style = Stroke(w * 0.014f))
        // голова и клюв
        val head = Offset(cx - ringR * 0.80f, cy - w * 0.32f)
        drawCircle(rasp, w * 0.05f, head)
        val beak = Path().apply {
            moveTo(head.x - w * 0.035f, head.y + w * 0.005f)
            lineTo(head.x - w * 0.115f, head.y + w * 0.035f)
            lineTo(head.x - w * 0.03f, head.y + w * 0.03f)
            close()
        }
        drawPath(beak, Color(0xFFFFB3C7))
        drawPath(beak, Color(0xFF3A1020), style = Stroke(px(1f)))
        // глаза смотрят в разные стороны
        val eyeR = w * 0.022f; val pupilR = w * 0.010f
        val e1 = Offset(head.x - w * 0.012f, head.y - w * 0.016f)
        val e2 = Offset(head.x + w * 0.026f, head.y - w * 0.012f)
        drawCircle(Color.White, eyeR, e1); drawCircle(Color.White, eyeR, e2)
        drawCircle(Color(0xFF3A1020), eyeR, e1, style = Stroke(px(0.8f))); drawCircle(Color(0xFF3A1020), eyeR, e2, style = Stroke(px(0.8f)))
        val look = eyeR - pupilR - px(0.5f)
        drawCircle(Color.Black, pupilR, Offset(e1.x - look * 0.8f, e1.y - look * 0.6f))   // левый смотрит вверх-влево
        drawCircle(Color.Black, pupilR, Offset(e2.x + look * 0.7f, e2.y + look * 0.7f))   // правый — вниз-вправо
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
