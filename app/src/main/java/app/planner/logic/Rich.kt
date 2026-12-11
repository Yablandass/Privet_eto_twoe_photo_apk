package app.planner.logic

/**
 * Форматирование заметки хранится отдельно от текста: сам текст чистый, а рядом лежит список «отрезков».
 * Тип: b — жирный, i — курсив, u — подчёркнутый, s — зачёркнутый, h — заголовок.
 * Запись в базе: "b:0:5;i:3:8" (тип:начало:конец, конец не включается).
 */
class Span(val type: Char, val start: Int, val end: Int)

object Rich {
    fun parse(s: String): List<Span> {
        if (s.isBlank()) return emptyList()
        val out = ArrayList<Span>()
        for (part in s.split(";")) {
            val f = part.split(":")
            if (f.size != 3 || f[0].length != 1) continue
            val a = f[1].toIntOrNull() ?: continue
            val b = f[2].toIntOrNull() ?: continue
            if (a in 0 until b) out.add(Span(f[0][0], a, b))
        }
        return out
    }

    fun encode(l: List<Span>): String = l.joinToString(";") { "${it.type}:${it.start}:${it.end}" }

    /** Склеивает пересекающиеся и соседние отрезки одного типа, убирает пустые. */
    fun normalize(l: List<Span>): List<Span> {
        val out = ArrayList<Span>()
        for (type in "biush") {
            val same = l.filter { it.type == type && it.start < it.end }.sortedBy { it.start }
            var cs = -1
            var ce = -1
            for (sp in same) {
                if (cs < 0) { cs = sp.start; ce = sp.end }
                else if (sp.start <= ce) { if (sp.end > ce) ce = sp.end }
                else { out.add(Span(type, cs, ce)); cs = sp.start; ce = sp.end }
            }
            if (cs >= 0) out.add(Span(type, cs, ce))
        }
        return out
    }

    /** Весь ли кусок [s, e) уже имеет форматирование [type]. */
    fun covered(l: List<Span>, type: Char, s: Int, e: Int): Boolean =
        normalize(l).any { it.type == type && it.start <= s && it.end >= e }

    /** Включить или выключить форматирование на куске [s, e). */
    fun toggle(l: List<Span>, type: Char, s: Int, e: Int): List<Span> {
        if (s >= e) return l
        if (covered(l, type, s, e)) {
            val out = ArrayList<Span>()
            for (sp in normalize(l)) {
                if (sp.type != type || sp.end <= s || sp.start >= e) { out.add(sp); continue }
                if (sp.start < s) out.add(Span(type, sp.start, s))
                if (sp.end > e) out.add(Span(type, e, sp.end))
            }
            return normalize(out)
        }
        return normalize(l + Span(type, s, e))
    }

    /**
     * Текст изменили (набрали, удалили, вставили): сдвигаем отрезки вслед за ним.
     * Текст, набранный внутри жирного куска, остаётся жирным; текст перед жирным куском или после него — обычный.
     */
    fun adjust(old: String, new: String, spans: List<Span>): List<Span> {
        if (old == new || spans.isEmpty()) return spans
        var p = 0
        val lim = minOf(old.length, new.length)
        while (p < lim && old[p] == new[p]) p++
        var s = 0
        val lim2 = lim - p
        while (s < lim2 && old[old.length - 1 - s] == new[new.length - 1 - s]) s++
        val oldEnd = old.length - s      // удалено: [p, oldEnd)
        val newEnd = new.length - s      // вставлено: [p, newEnd)
        val delta = new.length - old.length
        val out = ArrayList<Span>()
        for (sp in spans) {
            val ns = when {
                sp.start < p -> sp.start
                sp.start == p -> if (oldEnd == p) newEnd else p
                sp.start >= oldEnd -> sp.start + delta
                else -> newEnd
            }
            val ne = when {
                sp.end <= p -> sp.end
                sp.end >= oldEnd -> sp.end + delta
                else -> p
            }
            val e2 = minOf(ne, new.length)
            if (ns < e2) out.add(Span(sp.type, ns, e2))
        }
        return normalize(out)
    }

    /** Заметки, написанные в версиях 0.10–0.12 со значками ** * #, превращаются в текст с отрезками. */
    fun legacyToRich(body: String): Pair<String, List<Span>> {
        val sb = StringBuilder()
        val spans = ArrayList<Span>()
        body.split("\n").forEachIndexed { li, raw ->
            if (li > 0) sb.append('\n')
            var line = raw
            var heading = false
            if (line.startsWith("# ")) { heading = true; line = line.substring(2) }
            val lineStart = sb.length
            var boldAt = -1
            var italAt = -1
            var i = 0
            while (i < line.length) {
                if (line.startsWith("**", i)) {
                    if (boldAt >= 0) { spans.add(Span('b', boldAt, sb.length)); boldAt = -1 } else boldAt = sb.length
                    i += 2
                } else if (line[i] == '*') {
                    if (italAt >= 0) { spans.add(Span('i', italAt, sb.length)); italAt = -1 } else italAt = sb.length
                    i += 1
                } else {
                    sb.append(line[i]); i += 1
                }
            }
            if (boldAt >= 0) spans.add(Span('b', boldAt, sb.length))
            if (italAt >= 0) spans.add(Span('i', italAt, sb.length))
            if (heading) spans.add(Span('h', lineStart, sb.length))
        }
        return sb.toString() to normalize(spans)
    }

    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /**
     * Кусок текста [from, to) в виде HTML с тегами b, i, u, s. Заголовок считается жирным
     * (в Telegram и в буфере обмена заголовков нет), если [headingAsBold].
     */
    fun htmlRange(text: String, spans: List<Span>, from: Int, to: Int, headingAsBold: Boolean = true): String {
        val cuts = sortedSetOf(from, to)
        for (sp in spans) {
            if (sp.start in (from + 1) until to) cuts.add(sp.start)
            if (sp.end in (from + 1) until to) cuts.add(sp.end)
        }
        val pts = cuts.toList()
        val sb = StringBuilder()
        for (k in 0 until pts.size - 1) {
            val a = pts[k]
            val b = pts[k + 1]
            if (a >= b) continue
            val here = spans.filter { it.start <= a && it.end >= b }.map { it.type }.toSet()
            val bold = 'b' in here || (headingAsBold && 'h' in here)
            val open = StringBuilder()
            val close = StringBuilder()
            if (bold) { open.append("<b>"); close.insert(0, "</b>") }
            if ('i' in here) { open.append("<i>"); close.insert(0, "</i>") }
            if ('u' in here) { open.append("<u>"); close.insert(0, "</u>") }
            if ('s' in here) { open.append("<s>"); close.insert(0, "</s>") }
            sb.append(open).append(esc(text.substring(a, b))).append(close)
        }
        return sb.toString()
    }

    /** Для буфера обмена: переводы строк превращаются в <br>. */
    fun htmlForClipboard(text: String, spans: List<Span>): String =
        htmlRange(text, spans, 0, text.length).replace("\n", "<br>")
}
