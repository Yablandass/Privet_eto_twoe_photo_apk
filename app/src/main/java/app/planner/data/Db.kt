package app.planner.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** Задача. Таблица создаётся уже сейчас, экраны задач появятся на этапе 2. */
@Entity(tableName = "task")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val timeMillis: Long?,          // когда напомнить (null — без времени)
    val status: Int = 0,            // 0 ждёт, 1 выполнено, 2 пропущено, 3 отложено
    val doneAtMillis: Long? = null, // фактическое время выполнения
    val actionTimerSec: Int? = null // таймер после выполнения (например 20 минут)
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM task ORDER BY timeMillis")
    fun all(): Flow<List<TaskEntity>>

    @Insert suspend fun insert(t: TaskEntity): Long
    @Update suspend fun update(t: TaskEntity)
    @Delete suspend fun delete(t: TaskEntity)
}

@Database(entities = [TaskEntity::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun tasks(): TaskDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "planner.db")
                .build().also { inst = it }
        }
    }
}
