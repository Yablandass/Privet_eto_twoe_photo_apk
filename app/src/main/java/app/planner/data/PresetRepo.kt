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
 * Потом правка самого пресета их не меняет (обновление выбранных задач будет отдельной функцией с вопросом).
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

    /** Применить пресет на день [epochDay]: для каждой задачи создаётся обычная разовая задача. */
    suspend fun apply(presetId: Long, epochDay: Long): ApplyResult? {
        val p = dao.preset(presetId) ?: return null
        val items = dao.items(presetId).sortedBy { it.hour * 60 + it.minute }
        val now = System.currentTimeMillis()
        val runId = dao.putRun(PresetRunEntity(presetId = presetId, name = p.name, epochDay = epochDay))
        var created = 0
        var skipped = 0
        for (item in items) {
            val t = TaskEntity(
                title = item.title, notify = item.notify, timerSec = item.timerSec,
                repeatType = Repeat.ONCE, hour = item.hour, minute = item.minute, startEpochDay = epochDay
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
