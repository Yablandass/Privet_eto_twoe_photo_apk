package app.planner.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val powerSave: Boolean = false,      // режим экономии: выключает декоративные анимации
    val draftPrompt: Boolean = true      // предлагать вернуть несохранённый текст
)

class Prefs(private val c: Context) {
    private val kTheme = intPreferencesKey("theme")
    private val kSave = booleanPreferencesKey("power_save")
    private val kDraft = booleanPreferencesKey("draft_prompt")

    val flow: Flow<Settings> = c.store.data.map {
        Settings(
            theme = ThemeMode.entries.getOrElse(it[kTheme] ?: 0) { ThemeMode.SYSTEM },
            powerSave = it[kSave] ?: false,
            draftPrompt = it[kDraft] ?: true
        )
    }

    suspend fun set(s: Settings) {
        c.store.edit {
            it[kTheme] = s.theme.ordinal
            it[kSave] = s.powerSave
            it[kDraft] = s.draftPrompt
        }
    }
}
