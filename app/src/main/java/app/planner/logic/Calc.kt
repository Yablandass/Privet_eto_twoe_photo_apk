package app.planner.logic

import java.math.BigDecimal
import java.math.MathContext

/**
 * Калькулятор. Понимает + − × ÷, скобки, десятичную точку/запятую, унарный минус и проценты вида «50%».
 * Считает в BigDecimal, чтобы не было ошибок вроде 0.1 + 0.2 = 0.30000000000000004.
 * Возвращает null, если выражение неполное или некорректное (например «5+» или деление на ноль).
 */
object Calc {
    fun eval(input: String): BigDecimal? {
        val p = Parser(input.replace(',', '.').replace(" ", ""))
        return try {
            val v = p.expr()
            if (p.pos != p.s.length) null else v
        } catch (e: Exception) {
            null
        }
    }

    /** Красивый вывод: без хвоста нулей и без экспоненты. */
    fun format(v: BigDecimal): String {
        val r = v.round(MathContext(12)).stripTrailingZeros()
        val s = r.toPlainString()
        return if (s == "-0") "0" else s.replace('.', ',')
    }

    private class Parser(val s: String) {
        var pos = 0
        private fun peek(): Char? = if (pos < s.length) s[pos] else null

        // expr = term { (+|-) term }
        fun expr(): BigDecimal {
            var v = term()
            while (true) {
                when (peek()) {
                    '+' -> { pos++; v = v.add(term()) }
                    '-', '−' -> { pos++; v = v.subtract(term()) }
                    else -> return v
                }
            }
        }

        // term = factor { (*|/) factor }
        private fun term(): BigDecimal {
            var v = factor()
            while (true) {
                when (peek()) {
                    '*', '×' -> { pos++; v = v.multiply(factor()) }
                    '/', '÷' -> {
                        pos++
                        val d = factor()
                        if (d.signum() == 0) throw ArithmeticException("div0")
                        v = v.divide(d, MathContext(15))
                    }
                    else -> return v
                }
            }
        }

        // factor = [-] number [%] | ( expr ) [%]
        private fun factor(): BigDecimal {
            if (peek() == '-' || peek() == '−') { pos++; return factor().negate() }
            var v: BigDecimal
            if (peek() == '(') {
                pos++
                v = expr()
                if (peek() != ')') throw IllegalArgumentException("no )")
                pos++
            } else {
                val start = pos
                while (peek()?.let { it.isDigit() || it == '.' } == true) pos++
                if (start == pos) throw IllegalArgumentException("no number")
                v = BigDecimal(s.substring(start, pos))
            }
            while (peek() == '%') { pos++; v = v.divide(BigDecimal(100)) }
            return v
        }
    }
}
