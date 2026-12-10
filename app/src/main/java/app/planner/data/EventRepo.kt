package app.planner.data

import android.content.Context
import app.planner.logic.EventLogic
import app.planner.notify.Notifier
import app.planner.notify.Receivers
import app.planner.notify.Scheduler
import java.time.ZoneId

/** События календаря: хранение и напоминания в одном месте. Изменили событие — напоминание ставится заново. */
class EventRepo(private val c: Context) {
    private val dao = AppDb.get(c).events()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun observeAll() = dao.observeAll()

    /** Ставит (или отменяет) ближайшее напоминание. */
    private fun schedule(e: EventEntity) {
        Scheduler.cancel(c, Receivers.ACT_EVENT_FIRE, e.id)
        val at = EventLogic.nextFire(e, System.currentTimeMillis(), zone) ?: return
        Scheduler.setAt(c, e.id, at, Receivers.ACT_EVENT_FIRE, false)
    }

    /** Создать или изменить. Возвращает номер события. */
    suspend fun save(e: EventEntity): Long {
        val id = dao.put(e)
        dao.get(id)?.let { schedule(it) }
        return id
    }

    suspend fun delete(id: Long): EventEntity? {
        val e = dao.get(id) ?: return null
        Scheduler.cancel(c, Receivers.ACT_EVENT_FIRE, id)
        Notifier.cancelEvent(c, id)
        dao.delete(id)
        return e
    }

    suspend fun restore(e: EventEntity) {
        dao.put(e)
        schedule(e)
    }

    suspend fun setDone(id: Long, done: Boolean) {
        val e = dao.get(id) ?: return
        val n = e.copy(done = done)
        dao.put(n)
        Notifier.cancelEvent(c, id)
        schedule(n)
    }

    /** Пришло время напоминания. У дня рождения сразу готовим следующий год. */
    suspend fun onFire(id: Long) {
        val e = dao.get(id) ?: return
        if (e.done && !e.birthday) return
        Notifier.showEvent(c, e)
        if (e.birthday) schedule(e)
    }

    /** Кнопка в уведомлении: у обычного события ставит «завершено», у дня рождения просто закрывает. */
    suspend fun onDoneFromNotification(id: Long) {
        val e = dao.get(id) ?: return
        if (e.birthday) Notifier.cancelEvent(c, id) else setDone(id, true)
    }

    /** После перезагрузки или при открытии приложения: пересоздать все напоминания. */
    suspend fun refreshAll() {
        dao.all().forEach { schedule(it) }
    }
}
