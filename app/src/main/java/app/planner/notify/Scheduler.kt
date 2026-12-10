package app.planner.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import app.planner.MainActivity

/** Обёртка над AlarmManager. Один будильник = одно «действие + номер срабатывания». */
object Scheduler {

    /** Можно ли ставить точные сигналы. С Android 12+ нужно, чтобы человек разрешил это в настройках. */
    fun canExact(c: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pi(c: Context, act: String, occId: Long): PendingIntent = PendingIntent.getBroadcast(
        c, 0, Receivers.intent(c, act, occId), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /**
     * Поставить сигнал на момент [millis].
     * [asAlarmClock] — для будильников: Android считает их настоящими будильниками (надёжнее при экономии батареи)
     * и показывает значок будильника в строке состояния.
     */
    fun setAt(c: Context, occId: Long, millis: Long, act: String, asAlarmClock: Boolean) {
        val am = c.getSystemService(AlarmManager::class.java)
        val p = pi(c, act, occId)
        when {
            asAlarmClock -> {
                val show = PendingIntent.getActivity(
                    c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), p)
            }
            canExact(c) -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, p)
            // Без разрешения сигнал придёт, но может опоздать на несколько минут. Честно говорим об этом в приложении.
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, p)
        }
    }

    fun cancel(c: Context, act: String, occId: Long) {
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, act, occId))
    }
}
