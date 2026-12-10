package app.planner.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.planner.logic.RepeatRule
import kotlinx.coroutines.flow.Flow

/** Задача — это «шаблон»: что делать, когда и как повторять. */
@Entity(tableName = "task")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notify: Boolean = true,        // показывать уведомление
    val alarm: Boolean = false,        // громкий сигнал как у будильника
    val timerSec: Int = 0,             // таймер после выполнения (0 — нет)
    val repeatType: Int = 0,           // см. Repeat.ONCE/DAILY/WEEKDAYS/INTERVAL
    val weekMask: Int = 0,
    val intervalDays: Int = 0,
    val hour: Int = 8,
    val minute: Int = 0,
    val startEpochDay: Long = 0
) {
    fun rule() = RepeatRule(repeatType, weekMask, intervalDays, hour, minute, startEpochDay)
}

object Status {
    const val PENDING = 0   // ждёт
    const val DONE = 1      // выполнено
    const val MISSED = 2    // пропущено
    const val SNOOZED = 3   // отложено
}

/** Одно конкретное срабатывание задачи в конкретное время. У него свой статус. */
@Entity(
    tableName = "occurrence",
    foreignKeys = [ForeignKey(
        entity = TaskEntity::class,
        parentColumns = ["id"],
        childColumns = ["taskId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("taskId"), Index("dueMillis")]
)
data class OccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long,
    val dueMillis: Long,
    val status: Int = Status.PENDING,
    val doneAtMillis: Long? = null
)

/** Событие календаря. День рождения (birthday) повторяется каждый год в тот же день. */
@Entity(tableName = "event")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val epochDay: Long,            // день события (для дня рождения — первый)
    val hour: Int = 9,
    val minute: Int = 0,
    val colorIdx: Int = 0,
    val remindMin: Int = -1,       // за сколько минут напомнить; -1 — не напоминать
    val done: Boolean = false,
    val birthday: Boolean = false
)

@Dao
interface EventDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(e: EventEntity): Long
    @Query("DELETE FROM event WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM event WHERE id = :id") suspend fun get(id: Long): EventEntity?
    @Query("SELECT * FROM event") suspend fun all(): List<EventEntity>
    @Query("SELECT * FROM event ORDER BY epochDay, hour, minute") fun observeAll(): Flow<List<EventEntity>>
}

/** Строка для списка: срабатывание вместе с данными задачи. */
data class OccView(
    val id: Long,
    val taskId: Long,
    val title: String,
    val dueMillis: Long,
    val status: Int,
    val doneAtMillis: Long?,
    val timerSec: Int,
    val notify: Boolean,
    val alarm: Boolean,
    val repeatType: Int
)

private const val VIEW_SELECT =
    "SELECT o.id AS id, o.taskId AS taskId, t.title AS title, o.dueMillis AS dueMillis, o.status AS status, " +
    "o.doneAtMillis AS doneAtMillis, t.timerSec AS timerSec, t.notify AS notify, t.alarm AS alarm, " +
    "t.repeatType AS repeatType FROM occurrence o JOIN task t ON t.id = o.taskId "

@Dao
interface TaskDao {
    @Insert suspend fun insertTask(t: TaskEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTask(t: TaskEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putOccurrences(o: List<OccurrenceEntity>)
    @Insert suspend fun insertOccurrence(o: OccurrenceEntity): Long

    @Query("SELECT * FROM task") suspend fun allTasks(): List<TaskEntity>
    @Query("SELECT * FROM task WHERE id = :id") suspend fun task(id: Long): TaskEntity?
    @Query("DELETE FROM task WHERE id = :id") suspend fun deleteTask(id: Long)

    @Query("SELECT * FROM occurrence WHERE taskId = :taskId") suspend fun occurrencesOf(taskId: Long): List<OccurrenceEntity>
    @Query("SELECT * FROM occurrence WHERE id = :id") suspend fun occurrence(id: Long): OccurrenceEntity?
    @Query("SELECT COUNT(*) FROM occurrence WHERE taskId = :taskId AND dueMillis = :due")
    suspend fun countAt(taskId: Long, due: Long): Int

    @Query("UPDATE occurrence SET status = :status, doneAtMillis = :doneAt WHERE id = :id")
    suspend fun setStatus(id: Long, status: Int, doneAt: Long?)

    /** Список на экране: от начала сегодняшнего дня и на неделю вперёд. */
    // alarmOnly = 1: только будильники (всегда с таймером). alarmOnly = 0: только обычные задачи.
    @Query(VIEW_SELECT + "WHERE o.dueMillis >= :from AND o.dueMillis < :to AND " +
        "((:alarmOnly = 1 AND t.alarm = 1 AND t.timerSec > 0) OR (:alarmOnly = 0 AND t.alarm = 0)) ORDER BY o.dueMillis")
    fun observe(from: Long, to: Long, alarmOnly: Int): Flow<List<OccView>>

    /** Все срабатывания за период (для календаря): и задачи, и будильники. */
    @Query(VIEW_SELECT + "WHERE o.dueMillis >= :from AND o.dueMillis < :to ORDER BY o.dueMillis")
    fun observeRange(from: Long, to: Long): Flow<List<OccView>>

    @Query("SELECT * FROM task")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query(VIEW_SELECT + "WHERE o.id = :id")
    suspend fun view(id: Long): OccView?

    /** Для строки «Следующее: …» в уведомлении. */
    @Query(VIEW_SELECT + "WHERE o.dueMillis > :after AND o.status IN (0, 3) ORDER BY o.dueMillis LIMIT 1")
    suspend fun nextAfter(after: Long): OccView?

    /** Для строки «следующий будильник в …». */
    @Query(VIEW_SELECT + "WHERE o.dueMillis > :after AND o.status IN (0, 3) AND t.alarm = 1 ORDER BY o.dueMillis LIMIT 1")
    suspend fun nextAlarmAfter(after: Long): OccView?

    /** Старые обычные будильники без таймера: таких больше не должно быть. */
    @Query("SELECT * FROM task WHERE alarm = 1 AND timerSec = 0")
    suspend fun plainAlarms(): List<TaskEntity>

    /** Всё, что ещё ждёт срабатывания. Нужно при запуске и после перезагрузки телефона. */
    @Query(VIEW_SELECT + "WHERE o.status IN (0, 3)")
    suspend fun waiting(): List<OccView>
}

/** Версия 3: добавилась таблица событий. Задачи при этом не трогаются. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `event` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`description` TEXT NOT NULL, " +
                "`epochDay` INTEGER NOT NULL, " +
                "`hour` INTEGER NOT NULL, " +
                "`minute` INTEGER NOT NULL, " +
                "`colorIdx` INTEGER NOT NULL, " +
                "`remindMin` INTEGER NOT NULL, " +
                "`done` INTEGER NOT NULL, " +
                "`birthday` INTEGER NOT NULL)"
        )
    }
}

@Database(entities = [TaskEntity::class, OccurrenceEntity::class, EventEntity::class], version = 3, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun events(): EventDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "planner.db")
                // Версия 1 была пустой заготовкой без данных, поэтому её можно пересоздать.
                // С версии 2 любые изменения таблиц будут идти через миграции без потери задач.
                .addMigrations(MIGRATION_2_3)
                .fallbackToDestructiveMigrationFrom(1)
                .build().also { inst = it }
        }
    }
}
