package app.planner.logic

import java.math.BigDecimal
import java.math.RoundingMode

/** Деньги хранятся в копейках (целым числом), чтобы не накапливались ошибки округления. */
object Money {
    /** "89,90" или "89.9" → 8990. Пусто → 0 (цена неизвестна). Неверный ввод или минус → null. */
    fun parseKop(s: String): Long? {
        val t = s.trim().replace(',', '.').replace(" ", "")
        if (t.isEmpty()) return 0L
        val d = t.toBigDecimalOrNull() ?: return null
        if (d.signum() < 0 || d > BigDecimal("100000000")) return null
        return d.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    /** 8990 → "89,90 ₽", 9000 → "90 ₽", 0 → "цена не указана". */
    fun format(kop: Long): String {
        if (kop <= 0L) return "цена не указана"
        val r = kop / 100
        val k = kop % 100
        return if (k == 0L) "$r ₽" else "$r,${k.toString().padStart(2, '0')} ₽"
    }

    /** Количество без лишних нулей: 2.0 → "2", 0.5 → "0,5". */
    fun qty(q: Double): String =
        if (q == Math.floor(q)) q.toLong().toString() else q.toString().replace('.', ',')

    fun parseQty(s: String): Double? {
        val d = s.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return if (d > 0.0 && d < 1_000_000.0) d else null
    }
}
