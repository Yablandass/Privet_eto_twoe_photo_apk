package app.planner.data

import android.content.Context
import app.planner.logic.Repeat
import app.planner.notify.Notifier
import app.planner.notify.Receivers
import app.planner.notify.Scheduler
import java.time.ZoneId

/** Копия удалённой задачи — чтобы можно было вернуть кнопкой Undo. */
class TaskSnapshot(val task: TaskEntity, val occurrences: List<OccurrenceEntity>)

/** Старое время задачи цепочки — чтобы вернуть сдвиг кнопкой Undo. */
class ShiftItem(val occId: Long, val taskId: Long, val oldDue: Long, val oldHour: Int, val oldMinute: Int, val oldDay: Long)

/**
 * Вся работа с задачами и их сигналами в одном месте:
 * изменили задачу → старые сигналы отменяются, новые ставятся.
 */
class TaskRepo(private val c: Context) {
    private val dao = AppDb.get(c).tasks()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun observeRange(from: Long, to: Long) = dao.observeRange(from, to)
    fun observeTasks() = dao.observeTasks()

    fun observe(from: Long, to: Long, alarmOnly: Boolean) = dao.observe(from, to, if (alarmOnly) 1 else 0)

    suspend fun add(t: TaskEntity): Long {
        val id = dao.insertTask(t)
        ensureNext(t.copy(id = id))
        return id
    }

    /** Создаёт ближайшее срабатывание задачи (если его ещё нет) и ставит сигнал. */
    suspend fun ensureNext(t: TaskEntity) {
        val due = Repeat.nextDue(t.rule(), System.currentTimeMillis(), zone) ?: return
        if (dao.countAt(t.id, due) > 0) return
        val id = dao.insertOccurrence(OccurrenceEntity(taskId = t.id, dueMillis = due))
        if (t.notify || t.alarm) Scheduler.setAt(c, id, due, Receivers.ACT_FIRE, t.alarm)
    }

    /** Окно реакции. У будильника это сам таймер, у обычной задачи — 5 минут. */
    private fun windowMs(v: OccView): Long =
        if (v.alarm && v.timerSec > 0) v.timerSec * 1000L else Notifier.REACTION_MS

    private fun cancelSignals(occId: Long) {
        Scheduler.cancel(c, Receivers.ACT_FIRE, occId)
        Scheduler.cancel(c, Receivers.ACT_TIMEOUT, occId)
        Scheduler.cancel(c, Receivers.ACT_ACTION_TIMER_END, occId)
    }

    // ---------- Срабатывание ----------

    suspend fun onFire(occId: Long) {
        val v = dao.view(occId) ?: return
        if (v.status != Status.PENDING && v.status != Status.SNOOZED) return
        dao.task(v.taskId)?.let { ensureNext(it) }          // сразу готовим следующее срабатывание
        val next = if (v.alarm) dao.nextAlarmAfter(v.dueMillis) else dao.nextAfter(v.dueMillis)
        Notifier.showTask(c, v, next)
        Scheduler.setAt(c, occId, System.currentTimeMillis() + windowMs(v), Receivers.ACT_TIMEOUT, false)
    }

    /** Через 5 минут без реакции: пропущено, уведомление убрано из шторки, запись осталась в приложении. */
    suspend fun onTimeout(occId: Long) {
        val v = dao.view(occId) ?: return
        if (v.status == Status.PENDING || v.status == Status.SNOOZED) {
            dao.setStatus(occId, Status.MISSED, null)
        }
        Notifier.cancel(c, occId)
    }

    // ---------- Действия человека ----------

    /** Выполнено. [fromNotification] — нажата кнопка в шторке. Если есть таймер действия, он запускается. */
    suspend fun complete(occId: Long, fromNotification: Boolean) {
        val v = dao.view(occId) ?: return
        val now = System.currentTimeMillis()
        dao.setStatus(occId, Status.DONE, now)
        cancelSignals(occId)
        // У будильника таймер уже был окном реакции, второй раз его не запускаем
        if (v.timerSec > 0 && !v.alarm && !fromNotification) {
            val end = now + v.timerSec * 1000L
            Scheduler.setAt(c, occId, end, Receivers.ACT_ACTION_TIMER_END, false)
            Notifier.showDone(c, v, end)
        } else if (fromNotification) {
            Notifier.showDone(c, v, null)
        } else {
            Notifier.cancel(c, occId)
        }
    }

    // ---------- Выполнено в другое время и сдвиг цепочки ----------

    /** Отметить выполненной с настоящим временем [atMillis]. Возвращает прежнее состояние для Undo. */
    suspend fun completeAt(occId: Long, atMillis: Long): OccurrenceEntity? {
        val old = dao.occurrence(occId) ?: return null
        dao.setStatus(occId, Status.DONE, atMillis)
        cancelSignals(occId)
        Notifier.cancel(c, occId)
        return old
    }

    /** Вернуть срабатывание в прежнее состояние (после Undo). */
    suspend fun restoreState(old: OccurrenceEntity) {
        dao.setStatus(old.id, old.status, old.doneAtMillis)
        if (old.status == Status.PENDING || old.status == Status.SNOOZED) reschedule(old.id, old.dueMillis)
    }

    /** Ещё не выполненные задачи той же цепочки (пресета), которые стоят позже [occId]. */
    suspend fun chainAfter(occId: Long): List<OccurrenceEntity> {
        val o = dao.occurrence(occId) ?: return emptyList()
        val ids = dao.chainTaskIds(o.taskId)
        if (ids.size < 2) return emptyList()
        return dao.pendingOf(ids).filter { it.taskId != o.taskId && it.dueMillis > o.dueMillis }
    }

    /** Сдвинуть эти задачи на [deltaMs] миллисекунд вперёд. Возвращает старые значения для Undo. */
    suspend fun shiftChain(occId: Long, deltaMs: Long): List<ShiftItem> {
        val out = ArrayList<ShiftItem>()
        for (x in chainAfter(occId)) {
            val t = dao.task(x.taskId) ?: continue
            out.add(ShiftItem(x.id, t.id, x.dueMillis, t.hour, t.minute, t.startEpochDay))
            val ldt = java.time.Instant.ofEpochMilli(x.dueMillis + deltaMs).atZone(zone).toLocalDateTime()
            // Время меняем и у самой задачи, иначе при обновлении она создала бы второе срабатывание в старое время
            dao.setTaskTime(t.id, ldt.hour, ldt.minute, ldt.toLocalDate().toEpochDay())
            dao.setDue(x.id, x.dueMillis + deltaMs)
            reschedule(x.id, x.dueMillis + deltaMs)
        }
        return out
    }

    suspend fun undoShift(items: List<ShiftItem>) {
        for (i in items) {
            dao.setTaskTime(i.taskId, i.oldHour, i.oldMinute, i.oldDay)
            dao.setDue(i.occId, i.oldDue)
            reschedule(i.occId, i.oldDue)
        }
    }

    /** Заново поставить сигнал на время [due] (старые сигналы снимаются). */
    private suspend fun reschedule(occId: Long, due: Long) {
        cancelSignals(occId)
        Notifier.cancel(c, occId)
        val v = dao.view(occId) ?: return
        if ((v.notify || v.alarm) && due > System.currentTimeMillis()) {
            Scheduler.setAt(c, occId, due, Receivers.ACT_FIRE, v.alarm)
        }
    }

    /** Нажата «Начать таймер» в уведомлении: окно реакции заменяется таймером задачи. */
    suspend fun startTimer(occId: Long) {
        val v = dao.view(occId) ?: return
        if (v.timerSec <= 0 || v.alarm) return
        if (v.status != Status.PENDING && v.status != Status.SNOOZED) return
        Scheduler.cancel(c, Receivers.ACT_TIMEOUT, occId)
        val end = System.currentTimeMillis() + v.timerSec * 1000L
        Scheduler.setAt(c, occId, end, Receivers.ACT_ACTION_TIMER_END, false)
        Notifier.showTaskTimerRunning(c, v, end)
    }

    suspend fun onActionTimerEnd(occId: Long) {
        val v = dao.view(occId) ?: return
        if (v.status == Status.DONE) {
            Notifier.showActionTimerEnd(c, occId, v.title)       // таймер после «Выполнено»
        } else if (v.status == Status.PENDING || v.status == Status.SNOOZED) {
            Notifier.showTaskTimerFinished(c, v)                  // таймер запущен кнопкой: спрашиваем «Выполнено / Отложить»
            Scheduler.setAt(c, occId, System.currentTimeMillis() + Notifier.REACTION_MS, Receivers.ACT_TIMEOUT, false)
        }
    }

    /** Отложить (время берётся из настроек): то же срабатывание зазвонит снова. */
    suspend fun snooze(occId: Long) {
        val v = dao.view(occId) ?: return
        dao.setStatus(occId, Status.SNOOZED, null)
        Scheduler.cancel(c, Receivers.ACT_TIMEOUT, occId)
        Notifier.cancel(c, occId)
        Scheduler.setAt(c, occId, System.currentTimeMillis() + Notifier.snoozeMs(c), Receivers.ACT_FIRE, v.alarm)
    }

    /** Пропустить вручную. */
    suspend fun skip(occId: Long) {
        dao.setStatus(occId, Status.MISSED, null)
        cancelSignals(occId)
        Notifier.cancel(c, occId)
    }

    /** Снять отметку (вернуть в «ждёт»). Если время ещё впереди — сигнал ставится заново. */
    suspend fun reopen(occId: Long) {
        val v = dao.view(occId) ?: return
        dao.setStatus(occId, Status.PENDING, null)
        cancelSignals(occId)
        Notifier.cancel(c, occId)
        if ((v.notify || v.alarm) && v.dueMillis > System.currentTimeMillis()) {
            Scheduler.setAt(c, occId, v.dueMillis, Receivers.ACT_FIRE, v.alarm)
        }
    }

    // ---------- Удаление с возвратом ----------

    suspend fun delete(taskId: Long): TaskSnapshot? {
        val t = dao.task(taskId) ?: return null
        val occ = dao.occurrencesOf(taskId)
        occ.forEach { cancelSignals(it.id); Notifier.cancel(c, it.id) }
        dao.deleteTask(taskId)
        return TaskSnapshot(t, occ)
    }

    suspend fun restore(s: TaskSnapshot) {
        dao.putTask(s.task)
        dao.putOccurrences(s.occurrences)
        refreshAll(afterBoot = false)
    }

    // ---------- Восстановление сигналов ----------

    /**
     * Проверяет и пересоздаёт сигналы. Вызывается при открытии приложения и после перезагрузки телефона.
     * [afterBoot]: после перезагрузки уведомления из шторки пропали, поэтому те, что были в окне реакции,
     * показываются заново.
     */
    suspend fun refreshAll(afterBoot: Boolean) {
        val now = System.currentTimeMillis()
        // Убираем старые обычные будильники (без таймера): их больше нет в приложении
        for (t in dao.plainAlarms()) delete(t.id)
        for (v in dao.waiting()) {
            if (!(v.notify || v.alarm)) continue
            when (v.status) {
                Status.PENDING -> when {
                    // Окно реакции давно закрыто (например, телефон был выключен)
                    v.dueMillis + windowMs(v) < now -> {
                        dao.setStatus(v.id, Status.MISSED, null)
                        cancelSignals(v.id)
                    }
                    v.dueMillis > now -> Scheduler.setAt(c, v.id, v.dueMillis, Receivers.ACT_FIRE, v.alarm)
                    afterBoot -> Scheduler.setAt(c, v.id, now + 3000, Receivers.ACT_FIRE, v.alarm)
                }
                // Отложенное: сигнал уже стоит; после перезагрузки его надо поставить заново
                Status.SNOOZED -> if (afterBoot) Scheduler.setAt(c, v.id, now + 3000, Receivers.ACT_FIRE, v.alarm)
            }
        }
        dao.allTasks().forEach { ensureNext(it) }
        EventRepo(c).refreshAll()
    }
}
