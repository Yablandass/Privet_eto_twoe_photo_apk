package app.planner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.planner.data.PricePointEntity
import app.planner.logic.Money
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val D = SimpleDateFormat("dd.MM.yy", Locale("ru"))

/** Окно «Цены»: график изменения цены и сравнение магазинов (по последней цене в каждом). */
@Composable
fun PriceChartDialog(
    title: String, points: List<PricePointEntity>, storeName: Map<Long, String>, onDismiss: () -> Unit
) {
    val c = LocalPanel.current
    val sorted = points.sortedBy { it.atMillis }
    // Последняя известная цена в каждом магазине
    val latest = sorted.groupBy { it.storeId }.mapValues { it.value.last() }.values.sortedBy { it.priceKop }
    val cheapest = latest.firstOrNull()?.priceKop

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть", color = c.accent) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sorted.size < 2) {
                    Text("Для графика нужно хотя бы две записи цены. Меняй цену в карточке продукта — история будет копиться.",
                        color = c.text.copy(alpha = .75f), fontSize = 13.sp)
                } else {
                    val min = sorted.minOf { it.priceKop }; val max = sorted.maxOf { it.priceKop }
                    val span = (max - min).coerceAtLeast(1L)
                    val t0 = sorted.first().atMillis; val t1 = sorted.last().atMillis
                    val tSpan = (t1 - t0).coerceAtLeast(1L)
                    val line = c.accent; val grid = c.text.copy(alpha = .15f)
                    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                        val pad = 12.dp.toPx()
                        val w = size.width - pad * 2; val h = size.height - pad * 2
                        drawLine(grid, Offset(pad, pad), Offset(pad, pad + h)); drawLine(grid, Offset(pad, pad + h), Offset(pad + w, pad + h))
                        fun pos(p: PricePointEntity) = Offset(
                            pad + w * ((p.atMillis - t0).toFloat() / tSpan),
                            pad + h * (1f - (p.priceKop - min).toFloat() / span)
                        )
                        val path = Path()
                        sorted.forEachIndexed { n, p -> val o = pos(p); if (n == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
                        drawPath(path, line, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        sorted.forEach { drawCircle(line, 4.dp.toPx(), pos(it)) }
                    }
                    Text("от ${D.format(Date(t0))} до ${D.format(Date(t1))}", fontSize = 11.sp, color = c.text.copy(alpha = .6f))
                    Text("Минимум ${Money.format(min)} · максимум ${Money.format(max)}", fontSize = 12.sp, color = c.text.copy(alpha = .8f))
                }
                if (latest.isNotEmpty()) {
                    Text("Сравнение магазинов (последняя цена)", fontWeight = FontWeight.SemiBold)
                    latest.forEach { p ->
                        val best = p.priceKop == cheapest && latest.size > 1
                        Text(
                            (storeName[p.storeId] ?: "Без магазина") + " — " + Money.format(p.priceKop) + " (${D.format(Date(p.atMillis))})" +
                                if (best) "  ← дешевле всех" else "",
                            fontSize = 13.sp, fontWeight = if (best) FontWeight.Bold else FontWeight.Normal,
                            color = if (best) c.accent else c.text
                        )
                    }
                }
            }
        }
    )
}
