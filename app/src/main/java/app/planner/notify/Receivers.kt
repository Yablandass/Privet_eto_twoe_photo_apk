package app.planner.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.planner.data.EventRepo
import app.planner.data.TaskRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object Receivers {
    const val ACT_FIRE = "app.planner.FIRE"                  // пришло время задачи
    const val ACT_TIMEOUT = "app.planner.TIMEOUT"            // прошло 5 минут без реакции
    const val ACT_DONE = "app.planner.DONE"                  // нажата «Выполнено»
    const val ACT_SNOOZE = "app.planner.SNOOZE"              // нажата «Отложить»
    const val ACT_START_TIMER = "app.planner.START_TIMER"    // нажата «Начать таймер»
    const val ACT_ACTION_TIMER_END = "app.planner.ACTION_TIMER_END"
    const val ACT_TIMER_END = "app.planner.TIMER_END"        // закончился отдельный таймер
    const val ACT_TIMER_CANCEL = "app.planner.TIMER_CANCEL"
    const val ACT_EVENT_FIRE = "app.planner.EVENT_FIRE"      // пора напомнить о событии
    const val ACT_EVENT_DONE = "app.planner.EVENT_DONE"      // «Завершено» в уведомлении события

    /** Адрес в data делает каждый сигнал уникальным (иначе Android перепутает их между собой). */
    fun intent(c: Context, act: String, occId: Long): Intent =
        Intent(c, PlannerReceiver::class.java).setAction(act)
            .setData(Uri.parse("planner://occ/$occId"))
            .putExtra("occ", occId)
}

/** Принимает сигналы будильников и нажатия на кнопки уведомлений. Не виден другим приложениям. */
class PlannerReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val act = i.action ?: return
        val occId = i.getLongExtra("occ", -1)
        val pending = goAsync()
        val app = c.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Notifier.ensureChannels(app)
                val repo = TaskRepo(app)
                when (act) {
                    Receivers.ACT_FIRE -> repo.onFire(occId)
                    Receivers.ACT_TIMEOUT -> repo.onTimeout(occId)
                    Receivers.ACT_DONE -> repo.complete(occId, fromNotification = true)
                    Receivers.ACT_SNOOZE -> repo.snooze(occId)
                    Receivers.ACT_START_TIMER -> repo.startTimer(occId)
                    Receivers.ACT_ACTION_TIMER_END -> repo.onActionTimerEnd(occId)
                    Receivers.ACT_TIMER_END -> TimerStore.onEnd(app)
                    Receivers.ACT_TIMER_CANCEL -> TimerStore.cancel(app)
                    Receivers.ACT_EVENT_FIRE -> EventRepo(app).onFire(occId)
                    Receivers.ACT_EVENT_DONE -> EventRepo(app).onDoneFromNotification(occId)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** После перезагрузки телефона, смены времени или обновления приложения пересоздаёт все сигналы. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val pending = goAsync()
        val app = c.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Notifier.ensureChannels(app)
                TaskRepo(app).refreshAll(afterBoot = true)
                TimerStore.restore(app)
            } finally {
                pending.finish()
            }
        }
    }
}
