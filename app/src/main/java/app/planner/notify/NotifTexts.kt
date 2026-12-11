package app.planner.notify

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Тексты уведомлений, которые человек настраивает в «Настройках».
 * Хранятся в маленьком файле настроек, чтобы их можно было прочитать мгновенно,
 * даже когда приложение закрыто и уведомление показывает фоновый приёмник.
 * В тексте можно писать {время}: на это место подставится нужное время.
 */
object NotifTexts {
    data class T(
        val task: String,            // обычная задача: строка под названием
        val alarmEnd: String,        // будильник: когда кончается таймер
        val alarmNext: String,       // будильник: когда следующий
        val timerEnd: String,        // отдельный таймер закончился
        val actionTimerEnd: String   // таймер после выполнения задачи закончился
    )

    val DEFAULT = T(
        task = "Напоминание",
        alarmEnd = "конец таймера в {время}",
        alarmNext = "следующий будильник в {время}",
        timerEnd = "Время вышло",
        actionTimerEnd = "Таймер завершён"
    )

    private const val FILE = "notif_texts"
    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(c: Context): T {
        val p = prefs(c)
        // Пустой текст не сохраняем: вместо него берётся стандартный
        fun s(key: String, def: String) = p.getString(key, null)?.takeIf { it.isNotBlank() } ?: def
        return T(
            task = s("task", DEFAULT.task),
            alarmEnd = s("alarmEnd", DEFAULT.alarmEnd),
            alarmNext = s("alarmNext", DEFAULT.alarmNext),
            timerEnd = s("timerEnd", DEFAULT.timerEnd),
            actionTimerEnd = s("actionTimerEnd", DEFAULT.actionTimerEnd)
        )
    }

    fun set(c: Context, t: T) {
        prefs(c).edit()
            .putString("task", t.task).putString("alarmEnd", t.alarmEnd).putString("alarmNext", t.alarmNext)
            .putString("timerEnd", t.timerEnd).putString("actionTimerEnd", t.actionTimerEnd)
            .apply()
    }

    /** На сколько минут откладывается задача кнопкой «Отложить» (по умолчанию 10). */
    fun snoozeMin(c: Context): Int = prefs(c).getInt("snoozeMin", 10).coerceIn(1, 180)
    fun setSnoozeMin(c: Context, m: Int) { prefs(c).edit().putInt("snoozeMin", m.coerceIn(1, 180)).apply() }

    /** Подставляет время вместо {время}. */
    fun fill(template: String, millis: Long): String =
        template.replace("{время}", SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis)))
}
