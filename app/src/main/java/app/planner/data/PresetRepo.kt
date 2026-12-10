package app.planner.data

import android.content.Context
import app.planner.logic.Repeat
import java.time.ZoneId

class PresetSnapshot(val preset: PresetEntity, val items: List<PresetItemEntity>)

class RunSnapshot(val run: PresetRunEntity, val tasks: List<TaskSnapshot>)

/** Итог применения пресета: сколько задач создано и сколько пропущено (время уже прошло). */
class ApplyResult(val runId: Long, val created: Int, val skipped: Int)

/**
 * Пресеты. Главное правило: применённый пресет создаёт обычные отдельные задачи.
 * Потом правка самого пресета их не меняет; после правки приложение спрашивает, какие применения обновить.
 */
class PresetRepo(private val c: Context) {
    private val dao = AppDb.get(c).presets()
    private val tasks = TaskRepo(c)
    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun observePresets() = dao.observePresets()
    fun observeItems() = dao.observeItems()
    fun observeRuns() = dao.observeRuns()
    fun observeRunTasks() = dao.observeRunTasks()

    /** Создать или изменить пресет вместе с его задачами. Возвращает номер пресета. */
    suspend fun save(preset: PresetEntity, items: List<PresetItemEntity>): Long {
        val id = dao.putPreset(preset)
        dao.deleteItemsOf(id)
        dao.putItems(items.map { it.copy(id = 0, presetId = id) })
        return id
    }

    suspend fun delete(id: Long): PresetSnapshot? {
        val p = dao.preset(id) ?: return null
        val items = dao.items(id)
        dao.deleteItemsOf(id)
        dao.deletePreset(id)
        return PresetSnapshot(p, items)
    }

    suspend fun restore(s: PresetSnapshot) {
        dao.putPreset(s.preset)
        dao.putItems(s.items)
    }

    /** Одна будущая задача после «разворачивания» пресета: время — минуты от полуночи. */
    private class Slot(val title: String, val minutes: Int, val notify: Boolean, val timerSec: Int)

    /**
     * Превращает пресет в плоский список задач. Вложенные пресеты вставляются на место своей строки:
     * их задачи сдвигаются так, чтобы первая начиналась в время этой строки.
     * Защита от зацикливания: пресет не может содержать сам себя, глубина не больше 5.
     */
    private suspend fun expand(presetId: Long, depth: Int, seen: Set<Long>): List<Slot> {
        if (depth > 5 || presetId in seen) return emptyList()
        val p = dao.preset(presetId) ?: return emptyList()
        val items = dao.items(presetId)
        if (items.isEmpty()) return emptyList()
        val out = ArrayList<Slot>()
        var cursor = 0
        for ((i, it) in items.withIndex()) {
            val at = if (p.sequential && i > 0) cursor else it.hour * 60 + it.minute
            if (it.subPresetId != 0L) {
                val sub = expand(it.subPresetId, depth + 1, seen + presetId)
                if (sub.isNotEmpty()) {
                    val base = sub.minOf { s -> s.minutes }
                    for (s in sub) out.add(Slot(s.title, at + (s.minutes - base), s.notify, s.timerSec))
                }
            } else {
                out.add(Slot(it.title, at, it.notify, it.timerSec))
            }
            cursor = at + it.durationMin
        }
        return out
    }

    /** Применить пресет на день [epochDay]: для каждой задачи создаётся обычная разовая задача. */
    suspend fun apply(presetId: Long, epochDay: Long): ApplyResult? {
        val p = dao.preset(presetId) ?: return null
        val slots = expand(presetId, 0, emptySet()).sortedBy { it.minutes }
        val now = System.currentTimeMillis()
        val runId = dao.putRun(PresetRunEntity(presetId = presetId, name = p.name, epochDay = epochDay))
        var created = 0
        var skipped = 0
        for (slot in slots) {
            // Задача, уходящая за полночь, в этот день не создаётся
            if (slot.minutes < 0 || slot.minutes >= 24 * 60) { skipped++; continue }
            val t = TaskEntity(
                title = slot.title, notify = slot.notify, timerSec = slot.timerSec,
                repeatType = Repeat.ONCE, hour = slot.minutes / 60, minute = slot.minutes % 60, startEpochDay = epochDay
            )
            // Если время сегодня уже прошло, задачу не создаём: иначе она потеряется без сигнала
            if (Repeat.nextDue(t.rule(), now, zone) == null) { skipped++; continue }
            val id = tasks.add(t)
            dao.putRunTask(RunTaskEntity(id, runId))
            created++
        }
        if (created == 0) dao.deleteRun(runId)
        return ApplyResult(runId, created, skipped)
    }

    /** Итог обновления одного применения: что было удалено и какой номер у нового. */
    class UpdateResult(val old: RunSnapshot, val newRunId: Long?)

    /**
     * Обновить уже применённый пресет: старые задачи этого применения удаляются,
     * вместо них создаются новые по текущему пресету на тот же день. Можно вернуть через [undoUpdate].
     */
    suspend fun reapply(runId: Long): UpdateResult? {
        val run = dao.run(runId) ?: return null
        if (dao.preset(run.presetId) == null) return null
        val old = removeRun(runId) ?: return null
        val res = apply(run.presetId, run.epochDay)
        return UpdateResult(old, if (res != null && res.created > 0) res.runId else null)
    }

    suspend fun undoUpdate(u: UpdateResult) {
        u.newRunId?.let { removeRun(it) }
        restoreRun(u.old)
    }

    /** Убрать применение пресета целиком вместе с его задачами. Можно вернуть через [restoreRun]. */
    suspend fun removeRun(runId: Long): RunSnapshot? {
        val run = dao.run(runId) ?: return null
        val snaps = dao.runTaskIds(runId).mapNotNull { tasks.delete(it) }
        dao.deleteRunTasks(runId)
        dao.deleteRun(runId)
        return RunSnapshot(run, snaps)
    }

    suspend fun restoreRun(s: RunSnapshot) {
        dao.putRun(s.run)
        for (t in s.tasks) {
            tasks.restore(t)
            dao.putRunTask(RunTaskEntity(t.task.id, s.run.id))
        }
    }
}
