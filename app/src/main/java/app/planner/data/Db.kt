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
    val startEpochDay: Long = 0,
    val soundUri: String = ""          // мелодия будильника; пусто — стандартная системная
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

/** Пресет — сохранённый распорядок: название и набор задач со временем. */
@Entity(tableName = "preset")
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sequential: Boolean = false   // false — у каждой задачи своё время; true — задачи идут одна за другой
)

/** Задача внутри пресета. */
@Entity(tableName = "preset_item")
data class PresetItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val presetId: Long,
    val title: String,
    val hour: Int,
    val minute: Int,
    val notify: Boolean = true,
    val timerSec: Int = 0,
    val subPresetId: Long = 0,        // номер вложенного пресета (0 — обычная задача)
    val durationMin: Int = 30         // сколько минут занимает (нужно в режиме «подряд»)
)

/** Применение пресета на конкретный день. Созданные задачи после этого живут сами по себе. */
@Entity(tableName = "preset_run")
data class PresetRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val presetId: Long,
    val name: String,
    val epochDay: Long
)

/** Какая задача к какому применению пресета относится (для группы в календаре). */
@Entity(tableName = "run_task")
data class RunTaskEntity(
    @PrimaryKey val taskId: Long,
    val runId: Long
)

@Dao
interface PresetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putPreset(p: PresetEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putItems(items: List<PresetItemEntity>)
    @Query("DELETE FROM preset_item WHERE presetId = :id") suspend fun deleteItemsOf(id: Long)
    @Query("DELETE FROM preset WHERE id = :id") suspend fun deletePreset(id: Long)
    @Query("SELECT * FROM preset WHERE id = :id") suspend fun preset(id: Long): PresetEntity?
    @Query("SELECT * FROM preset_item WHERE presetId = :id ORDER BY id") suspend fun items(id: Long): List<PresetItemEntity>
    @Query("SELECT * FROM preset ORDER BY name") fun observePresets(): Flow<List<PresetEntity>>
    @Query("SELECT * FROM preset_item ORDER BY id") fun observeItems(): Flow<List<PresetItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRun(r: PresetRunEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRunTask(t: RunTaskEntity)
    @Query("SELECT * FROM preset_run WHERE id = :id") suspend fun run(id: Long): PresetRunEntity?
    @Query("DELETE FROM preset_run WHERE id = :id") suspend fun deleteRun(id: Long)
    @Query("SELECT taskId FROM run_task WHERE runId = :id") suspend fun runTaskIds(id: Long): List<Long>
    @Query("DELETE FROM run_task WHERE runId = :id") suspend fun deleteRunTasks(id: Long)
    @Query("SELECT * FROM preset_run") fun observeRuns(): Flow<List<PresetRunEntity>>
    @Query("SELECT * FROM run_task") fun observeRunTasks(): Flow<List<RunTaskEntity>>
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
    val repeatType: Int,
    val soundUri: String = ""
)

private const val VIEW_SELECT =
    "SELECT o.id AS id, o.taskId AS taskId, t.title AS title, o.dueMillis AS dueMillis, o.status AS status, " +
    "o.doneAtMillis AS doneAtMillis, t.timerSec AS timerSec, t.notify AS notify, t.alarm AS alarm, " +
    "t.repeatType AS repeatType, t.soundUri AS soundUri FROM occurrence o JOIN task t ON t.id = o.taskId "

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

    /** Задачи одной цепочки (одного применения пресета), в которую входит задача [taskId]. */
    @Query("SELECT taskId FROM run_task WHERE runId IN (SELECT runId FROM run_task WHERE taskId = :taskId)")
    suspend fun chainTaskIds(taskId: Long): List<Long>
    @Query("SELECT * FROM occurrence WHERE taskId IN (:ids) AND status IN (0, 3)")
    suspend fun pendingOf(ids: List<Long>): List<OccurrenceEntity>
    @Query("UPDATE occurrence SET dueMillis = :due WHERE id = :id")
    suspend fun setDue(id: Long, due: Long)
    @Query("UPDATE task SET hour = :h, minute = :m, startEpochDay = :d WHERE id = :id")
    suspend fun setTaskTime(id: Long, h: Int, m: Int, d: Long)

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

/** Версия 4: добавились пресеты. Задачи и события не трогаются. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `preset` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `preset_item` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`presetId` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, " +
                "`hour` INTEGER NOT NULL, " +
                "`minute` INTEGER NOT NULL, " +
                "`notify` INTEGER NOT NULL, " +
                "`timerSec` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `preset_run` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`presetId` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`epochDay` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `run_task` (" +
                "`taskId` INTEGER NOT NULL, `runId` INTEGER NOT NULL, PRIMARY KEY(`taskId`))"
        )
    }
}

/** Папка заметок. */
@Entity(tableName = "note_folder")
data class NoteFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val parentId: Long = 0,       // 0 — папка лежит в корне; иначе номер папки, в которую она вложена
    val colorIdx: Int = -1        // -1 — без цвета
)

/** Заметка. folderId = 0 — без папки; colorIdx = -1 — без цвета. */
@Entity(tableName = "note")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val folderId: Long = 0,
    val pinned: Boolean = false,
    val colorIdx: Int = -1,
    val updatedAt: Long = 0,
    val spans: String = ""            // форматирование текста, см. logic/Rich.kt
)

/** Фото или видео, прикреплённое к заметке. Файл лежит в закрытой папке приложения. */
@Entity(tableName = "note_media")
data class MediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val path: String,
    val video: Boolean,
    val addedAt: Long = 0
)

@Dao
interface NoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMedia(m: MediaEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMediaList(m: List<MediaEntity>)
    @Query("SELECT * FROM note_media WHERE noteId = :id ORDER BY id") suspend fun mediaOf(id: Long): List<MediaEntity>
    @Query("SELECT * FROM note_media") suspend fun allMedia(): List<MediaEntity>
    @Query("SELECT * FROM note_media ORDER BY id") fun observeMedia(): Flow<List<MediaEntity>>
    @Query("DELETE FROM note_media WHERE id = :id") suspend fun deleteMedia(id: Long)
    @Query("DELETE FROM note_media WHERE noteId = :id") suspend fun deleteMediaOf(id: Long)
    @Query("DELETE FROM note_media WHERE noteId NOT IN (SELECT id FROM note)") suspend fun deleteOrphanMedia()

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(n: NoteEntity): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putFolder(f: NoteFolderEntity): Long
    @Query("DELETE FROM note WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM note_folder WHERE id = :id") suspend fun deleteFolder(id: Long)
    @Query("SELECT * FROM note WHERE id = :id") suspend fun note(id: Long): NoteEntity?
    @Query("SELECT * FROM note_folder WHERE id = :id") suspend fun folder(id: Long): NoteFolderEntity?
    @Query("SELECT id FROM note WHERE folderId = :f") suspend fun idsIn(f: Long): List<Long>
    @Query("SELECT id FROM note_folder WHERE parentId = :f") suspend fun childFolderIds(f: Long): List<Long>
    @Query("UPDATE note_folder SET parentId = :parent WHERE id IN (:ids)") suspend fun setFolderParent(ids: List<Long>, parent: Long)
    @Query("UPDATE note SET folderId = :f WHERE id IN (:ids)") suspend fun moveTo(ids: List<Long>, f: Long)
    @Query("SELECT * FROM note ORDER BY pinned DESC, updatedAt DESC") fun observeNotes(): Flow<List<NoteEntity>>
    @Query("SELECT * FROM note_folder ORDER BY name") fun observeFolders(): Flow<List<NoteFolderEntity>>
}

/** 8→9: мелодия будильника. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `task` ADD COLUMN `soundUri` TEXT NOT NULL DEFAULT ''")
    }
}

/** 7→8: форматирование заметок отдельно от текста, вложенные папки и цвет папки. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `note` ADD COLUMN `spans` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `note_folder` ADD COLUMN `parentId` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `note_folder` ADD COLUMN `colorIdx` INTEGER NOT NULL DEFAULT -1")
        // Заметки версий 0.10–0.12 хранили форматирование значками ** * #. Переводим их в новый вид.
        val cur = db.query("SELECT `id`, `body` FROM `note`")
        val rows = ArrayList<Pair<Long, String>>()
        while (cur.moveToNext()) rows.add(cur.getLong(0) to cur.getString(1))
        cur.close()
        for ((id, body) in rows) {
            if (!body.contains("*") && !body.contains("# ")) continue
            val (plain, spans) = app.planner.logic.Rich.legacyToRich(body)
            db.execSQL("UPDATE `note` SET `body` = ?, `spans` = ? WHERE `id` = ?", arrayOf<Any>(plain, app.planner.logic.Rich.encode(spans), id))
        }
    }
}

/** 6→7: фото и видео в заметках. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `note_media` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `noteId` INTEGER NOT NULL, " +
                "`path` TEXT NOT NULL, `video` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL)"
        )
    }
}

/** 5→6: заметки и папки заметок. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `note_folder` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `note` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`title` TEXT NOT NULL, `body` TEXT NOT NULL, `folderId` INTEGER NOT NULL, " +
                "`pinned` INTEGER NOT NULL, `colorIdx` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
    }
}

/** 4→5: режим «подряд» у пресета, вложенные пресеты и длительность у задач пресета. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `preset` ADD COLUMN `sequential` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `preset_item` ADD COLUMN `subPresetId` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `preset_item` ADD COLUMN `durationMin` INTEGER NOT NULL DEFAULT 30")
    }
}

@Database(
    entities = [
        TaskEntity::class, OccurrenceEntity::class, EventEntity::class,
        PresetEntity::class, PresetItemEntity::class, PresetRunEntity::class, RunTaskEntity::class,
        NoteEntity::class, NoteFolderEntity::class, MediaEntity::class
    ],
    version = 9, exportSchema = false
)
abstract class AppDb : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun events(): EventDao
    abstract fun presets(): PresetDao
    abstract fun notes(): NoteDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "planner.db")
                // Версия 1 была пустой заготовкой без данных, поэтому её можно пересоздать.
                // С версии 2 любые изменения таблиц будут идти через миграции без потери задач.
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                .fallbackToDestructiveMigrationFrom(1)
                .build().also { inst = it }
        }
    }
}
