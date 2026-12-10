package app.planner.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Правило повтора задачи. Чистая логика, без Android: её легко проверять. */
data class RepeatRule(
    val type: Int,          // Repeat.ONCE / DAILY / WEEKDAYS / INTERVAL
    val weekMask: Int,      // для WEEKDAYS: бит 0 = понедельник ... бит 6 = воскресенье
    val intervalDays: Int,  // для INTERVAL: каждые N дней
    val hour: Int,
    val minute: Int,
    val startEpochDay: Long // с какого дня действует (для ONCE — сам день)
)

object Repeat {
    const val ONCE = 0
    const val DAILY = 1
    const val WEEKDAYS = 2
    const val INTERVAL = 3

    /**
     * Ближайшее срабатывание строго ПОСЛЕ момента [afterMillis].
     * Возвращает время в миллисекундах или null, если срабатываний больше нет.
     */
    fun nextDue(r: RepeatRule, afterMillis: Long, zone: ZoneId): Long? {
        val afterDay = java.time.Instant.ofEpochMilli(afterMillis).atZone(zone).toLocalDate().toEpochDay()
        var day = maxOf(afterDay, r.startEpochDay)
        // Смотрим максимум на год вперёд — этого хватает для любого правила
        for (i in 0..400) {
            val d = LocalDate.ofEpochDay(day)
            if (matches(r, d)) {
                val millis = LocalDateTime.of(d, java.time.LocalTime.of(r.hour, r.minute))
                    .atZone(zone).toInstant().toEpochMilli()
                if (millis > afterMillis) return millis
            }
            if (r.type == ONCE && day > r.startEpochDay) return null
            day++
        }
        return null
    }

    private fun matches(r: RepeatRule, d: LocalDate): Boolean = when (r.type) {
        ONCE -> d.toEpochDay() == r.startEpochDay
        DAILY -> true
        WEEKDAYS -> ((r.weekMask shr (d.dayOfWeek.value - 1)) and 1) == 1
        INTERVAL -> r.intervalDays > 0 && (d.toEpochDay() - r.startEpochDay) % r.intervalDays == 0L
        else -> false
    }

    /** Подпись повтора для списка. */
    fun label(r: RepeatRule): String = when (r.type) {
        ONCE -> "Разово"
        DAILY -> "Каждый день"
        WEEKDAYS -> {
            val names = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
            names.filterIndexed { i, _ -> ((r.weekMask shr i) and 1) == 1 }.joinToString(" ")
        }
        INTERVAL -> "Каждые ${r.intervalDays} дн."
        else -> ""
    }
}
