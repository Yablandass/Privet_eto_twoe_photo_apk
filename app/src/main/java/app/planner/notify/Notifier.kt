package app.planner.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.text.SpannableString
import android.text.style.StrikethroughSpan
import androidx.core.app.NotificationCompat
import app.planner.MainActivity
import app.planner.R
import app.planner.data.EventEntity
import app.planner.data.OccView
import app.planner.logic.EventColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Все уведомления приложения.
 * Каждая задача — своё уведомление с собственным номером (id = номер срабатывания),
 * поэтому непрочитанное не блокирует и не заменяет следующие.
 */
object Notifier {
    const val CH_TASKS = "tasks"
    const val CH_ALARMS = "alarms"
    const val CH_TIMER = "timer"
    const val CH_COUNTDOWN = "countdown"
    const val CH_EVENTS = "events"

    // Номера уведомлений событий начинаются с миллиарда, чтобы не пересекаться с номерами задач
    private const val EVENT_ID_BASE = 1_000_000_000

    /** Окно реакции: через 5 минут уведомление убирается из шторки. */
    const val REACTION_MS = 5 * 60 * 1000L
    fun snoozeMs(c: Context): Long = NotifTexts.snoozeMin(c) * 60 * 1000L

    // Номер уведомления отдельного таймера. Номера срабатываний — это id из базы (они меньше).
    const val TIMER_NOTIF_ID = Int.MAX_VALUE

    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val alarmSound: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val alarmAttrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

        nm.createNotificationChannel(
            NotificationChannel(CH_TASKS, "Задачи", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_EVENTS, "События календаря", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALARMS, "Будильники", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(alarmSound, alarmAttrs)
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_TIMER, "Таймер завершён", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(alarmSound, alarmAttrs)
            }
        )
        // Тихий канал для идущего обратного отсчёта: без звука
        nm.createNotificationChannel(
            NotificationChannel(CH_COUNTDOWN, "Обратный отсчёт", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
            }
        )
    }

    /** Свой канал под каждую мелодию: Android запоминает звук канала, поэтому для новой мелодии нужен новый канал. */
    private fun alarmChannel(c: Context, soundUri: String): String {
        if (soundUri.isBlank()) return CH_ALARMS
        val id = "alarm_" + soundUri.hashCode().toUInt().toString(16)
        val nm = notificationManager(c)
        if (nm.getNotificationChannel(id) == null) {
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            nm.createNotificationChannel(
                NotificationChannel(id, "Будильник: своя мелодия", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(Uri.parse(soundUri), attrs)
                    enableVibration(true)
                }
            )
        }
        return id
    }

    private fun hm(millis: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

    private fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun action(c: Context, act: String, occId: Long): PendingIntent = PendingIntent.getBroadcast(
        c, 0, Receivers.intent(c, act, occId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun strike(text: String): CharSequence =
        SpannableString(text).apply { setSpan(StrikethroughSpan(), 0, text.length, 0) }

    private fun notificationManager(c: Context) = c.getSystemService(NotificationManager::class.java)

    private fun canPost(c: Context): Boolean = notificationManager(c).areNotificationsEnabled()

    /**
     * Уведомление о наступившей задаче.
     * Будильник (всегда с таймером): в шапке идёт обратный отсчёт «осталось 00:30», который
     * система обновляет каждую секунду сама, ниже — «конец таймера в …» и «следующий будильник в …».
     * Обычная задача: «Пора!» и «Следующее: …».
     */
    fun showTask(c: Context, o: OccView, next: OccView?) {
        if (!canPost(c)) return
        val tx = NotifTexts.get(c)
        val b = NotificationCompat.Builder(c, if (o.alarm) alarmChannel(c, o.soundUri) else CH_TASKS)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(o.title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)                 // звук не повторяется сам
            .setAutoCancel(false)
            .setContentIntent(openApp(c))
            .addAction(0, "✓ Выполнено", action(c, Receivers.ACT_DONE, o.id))
            .addAction(0, "Отложить на ${NotifTexts.snoozeMin(c)} мин", action(c, Receivers.ACT_SNOOZE, o.id))
        // Обычной задаче с таймером — третья кнопка: таймер запускается только по нажатию
        if (!o.alarm && o.timerSec > 0) b.addAction(0, "⏱ Начать таймер", action(c, Receivers.ACT_START_TIMER, o.id))

        if (o.alarm && o.timerSec > 0) {
            val windowMs = o.timerSec * 1000L
            val end = System.currentTimeMillis() + windowMs
            val line1 = NotifTexts.fill(tx.alarmEnd, end)
            val line2 = if (next != null) NotifTexts.fill(tx.alarmNext, next.dueMillis) else "следующего будильника нет"
            b.setContentText(line1)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$line1\n$line2"))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setSubText("Будильник · осталось")
                .setWhen(end).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setTimeoutAfter(windowMs)          // когда таймер вышел, уведомление убирается
        } else {
            val nextLine = next?.let { "Следующее: ${it.title} — ${hm(it.dueMillis)}" }
            b.setContentText(nextLine ?: tx.task)
                .setSubText("Ежедневные задачи · " + hm(o.dueMillis))
                .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(tx.task, nextLine).joinToString("\n")))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setTimeoutAfter(REACTION_MS)       // страховка: исчезнет через 5 минут даже если приложение не проснётся
        }
        val n = b.build()
        // Будильник звонит по кругу, пока его не выключат или не кончится таймер
        if (o.alarm) n.flags = n.flags or Notification.FLAG_INSISTENT
        notificationManager(c).notify(o.id.toInt(), n)
    }

    /**
     * После «Выполнено»: то же уведомление становится «✓ Выполнено» с зачёркнутым названием.
     * Если у задачи есть таймер — показывается обратный отсчёт (считает сама система, приложение не нужно).
     */
    fun showDone(c: Context, o: OccView, timerEndMillis: Long?) {
        if (!canPost(c)) return
        val b = NotificationCompat.Builder(c, CH_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(strike(o.title))
            .setContentText(if (timerEndMillis != null) "✓ Выполнено · таймер действия" else "✓ Выполнено")
            .setContentIntent(openApp(c))
            .setOnlyAlertOnce(true)
        if (timerEndMillis != null) {
            b.setWhen(timerEndMillis).setUsesChronometer(true).setChronometerCountDown(true)
                .setOngoing(true)
                .setTimeoutAfter(timerEndMillis - System.currentTimeMillis() + 1000)
        } else {
            b.setTimeoutAfter(8000)   // сообщение «выполнено» само пропадает
        }
        notificationManager(c).notify(o.id.toInt(), b.build())
    }

    fun cancel(c: Context, occId: Long) = notificationManager(c).cancel(occId.toInt())

    /** Нажата «Начать таймер»: идёт обратный отсчёт (считает сама система), можно сразу нажать «Выполнено». */
    fun showTaskTimerRunning(c: Context, o: OccView, endMillis: Long) {
        if (!canPost(c)) return
        val b = NotificationCompat.Builder(c, CH_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(o.title)
            .setContentText("Таймер идёт")
            .setSubText("Ежедневные задачи · осталось")
            .setContentIntent(openApp(c))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setWhen(endMillis).setUsesChronometer(true).setChronometerCountDown(true)
            .addAction(0, "✓ Выполнено", action(c, Receivers.ACT_DONE, o.id))
        notificationManager(c).notify(o.id.toInt(), b.build())
    }

    /** Таймер задачи закончился, а задача ещё не выполнена: снова «Выполнено» и «Отложить». */
    fun showTaskTimerFinished(c: Context, o: OccView) {
        if (!canPost(c)) return
        val b = NotificationCompat.Builder(c, CH_TASKS)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(o.title)
            .setContentText(NotifTexts.get(c).actionTimerEnd)
            .setSubText("Ежедневные задачи")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp(c))
            .setTimeoutAfter(REACTION_MS)
            .addAction(0, "✓ Выполнено", action(c, Receivers.ACT_DONE, o.id))
            .addAction(0, "Отложить на ${NotifTexts.snoozeMin(c)} мин", action(c, Receivers.ACT_SNOOZE, o.id))
        notificationManager(c).notify(o.id.toInt(), b.build())
    }

    /** Таймер действия закончился. */
    fun showActionTimerEnd(c: Context, occId: Long, title: String) {
        if (!canPost(c)) return
        val b = NotificationCompat.Builder(c, CH_TIMER)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(NotifTexts.get(c).actionTimerEnd)
            .setAutoCancel(true)
            .setContentIntent(openApp(c))
        notificationManager(c).notify(occId.toInt(), b.build())
    }

    // ----- События календаря -----

    /**
     * Напоминание о событии. Событие важнее задач: у него свой канал и своё цветное оформление.
     * Обычное событие остаётся, пока его не закроют или не нажмут «Завершено».
     * День рождения остаётся до конца дня либо до нажатия «Ок».
     */
    fun showEvent(c: Context, e: EventEntity) {
        if (!canPost(c)) return
        val head = if (e.birthday) "День рождения" else "Событие в %02d:%02d".format(e.hour, e.minute)
        val b = NotificationCompat.Builder(c, CH_EVENTS)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(e.title)
            .setContentText(e.description.ifBlank { head })
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(listOfNotNull(head, e.description.takeIf { it.isNotBlank() }).joinToString("\n"))
            )
            .setColor(EventColors.argb(e.colorIdx))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(c))
            .addAction(0, if (e.birthday) "Ок" else "✓ Завершено", action(c, Receivers.ACT_EVENT_DONE, e.id))
        if (e.birthday) {
            val endOfDay = java.time.LocalDate.now().plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli()
            b.setTimeoutAfter(maxOf(1000L, endOfDay - System.currentTimeMillis()))
        } else {
            b.setAutoCancel(true)
        }
        notificationManager(c).notify(EVENT_ID_BASE + e.id.toInt(), b.build())
    }

    fun cancelEvent(c: Context, eventId: Long) = notificationManager(c).cancel(EVENT_ID_BASE + eventId.toInt())

    // ----- Отдельный таймер (раздел «Таймер») -----

    fun showTimerRunning(c: Context, endMillis: Long) {
        if (!canPost(c)) return
        val b = NotificationCompat.Builder(c, CH_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Таймер")
            .setContentText("Осталось")
            .setWhen(endMillis).setUsesChronometer(true).setChronometerCountDown(true)
            .setOngoing(true)
            .setContentIntent(openApp(c))
            .addAction(0, "Отмена", PendingIntent.getBroadcast(
                c, 0, Receivers.intent(c, Receivers.ACT_TIMER_CANCEL, -1),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        notificationManager(c).notify(TIMER_NOTIF_ID, b.build())
    }

    fun showTimerEnd(c: Context) {
        if (!canPost(c)) return
        val b = NotificationCompat.Builder(c, CH_TIMER)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Таймер")
            .setContentText(NotifTexts.get(c).timerEnd)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(openApp(c))
        notificationManager(c).notify(TIMER_NOTIF_ID, b.build())
    }

    fun cancelTimer(c: Context) = notificationManager(c).cancel(TIMER_NOTIF_ID)
}
