package app.planner.logic

import app.planner.data.EventEntity
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Цвета событий. Одинаковы в светлой и тёмной теме. */
object EventColors {
    val list: List<Int> = listOf(
        0xFFF26A1B.toInt(), // оранжевый
        0xFF7E57C2.toInt(), // фиолетовый
        0xFF26A69A.toInt(), // бирюзовый
        0xFFEF5350.toInt(), // красный
        0xFF42A5F5.toInt(), // синий
        0xFF9CCC65.toInt()  // зелёный
    )

    fun argb(idx: Int): Int = list[idx.coerceIn(0, list.lastIndex)]
}

/** Чистая логика событий: в какие дни событие показывать и когда напоминать. */
object EventLogic {
    /** Варианты напоминания в минутах до события: нет, в момент, за 10 минут, за час, за день. */
    val REMIND_OPTIONS = listOf(-1, 0, 10, 60, 1440)

    fun remindLabel(min: Int): String = when (min) {
        -1 -> "без напоминания"
        0 -> "в момент события"
        10 -> "за 10 минут"
        60 -> "за 1 час"
        1440 -> "за 1 день"
        else -> "за $min мин"
    }

    /** Событие случается в этот день? День рождения повторяется каждый год. */
    fun occursOn(e: EventEntity, epochDay: Long): Boolean {
        if (!e.birthday) return e.epochDay == epochDay
        if (epochDay < e.epochDay) return false
        val a = LocalDate.ofEpochDay(e.epochDay)
        val b = LocalDate.ofEpochDay(epochDay)
        return a.monthValue == b.monthValue && a.dayOfMonth == b.dayOfMonth
    }

    private fun fireAt(d: LocalDate, e: EventEntity, zone: ZoneId): Long =
        d.atTime(e.hour, e.minute).minusMinutes(e.remindMin.toLong()).atZone(zone).toInstant().toEpochMilli()

    /** Ближайший момент напоминания строго после [afterMillis] или null, если напоминать больше не надо. */
    fun nextFire(e: EventEntity, afterMillis: Long, zone: ZoneId): Long? {
        if (e.remindMin < 0) return null
        if (e.done && !e.birthday) return null
        val start = LocalDate.ofEpochDay(e.epochDay)
        if (!e.birthday) {
            val f = fireAt(start, e, zone)
            return if (f > afterMillis) f else null
        }
        val thisYear = Instant.ofEpochMilli(afterMillis).atZone(zone).year
        for (y in maxOf(thisYear, start.year)..(thisYear + 8)) {
            val d = try {
                LocalDate.of(y, start.monthValue, start.dayOfMonth)
            } catch (ex: DateTimeException) {
                continue // 29 февраля в невисокосный год
            }
            val f = fireAt(d, e, zone)
            if (f > afterMillis) return f
        }
        return null
    }
}
