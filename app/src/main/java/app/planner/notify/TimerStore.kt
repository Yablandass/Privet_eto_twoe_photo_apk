package app.planner.notify

import android.content.Context

/**
 * Отдельный таймер. Время окончания хранится на диске, а сигнал ставится в AlarmManager,
 * поэтому таймер работает при закрытом приложении и переживает перезагрузку телефона.
 */
object TimerStore {
    private const val FILE = "timer"
    private const val KEY_END = "end"

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Когда таймер закончится (мс) или null, если он не запущен. */
    fun endMillis(c: Context): Long? = prefs(c).getLong(KEY_END, 0L).takeIf { it > System.currentTimeMillis() }

    fun start(c: Context, seconds: Int) {
        if (seconds <= 0) return
        val end = System.currentTimeMillis() + seconds * 1000L
        prefs(c).edit().putLong(KEY_END, end).apply()
        Scheduler.setAt(c, -1, end, Receivers.ACT_TIMER_END, false)
        Notifier.showTimerRunning(c, end)
    }

    fun cancel(c: Context) {
        prefs(c).edit().remove(KEY_END).apply()
        Scheduler.cancel(c, Receivers.ACT_TIMER_END, -1)
        Notifier.cancelTimer(c)
    }

    fun onEnd(c: Context) {
        prefs(c).edit().remove(KEY_END).apply()
        Notifier.showTimerEnd(c)
    }

    /** После перезагрузки: если таймер ещё не вышел — поставить сигнал снова. */
    fun restore(c: Context) {
        val end = endMillis(c) ?: return
        Scheduler.setAt(c, -1, end, Receivers.ACT_TIMER_END, false)
        Notifier.showTimerRunning(c, end)
    }
}
