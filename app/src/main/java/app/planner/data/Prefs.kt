package app.planner.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

/** Семь тем оформления. Порядок нельзя менять: число хранится в настройках. */
enum class AppTheme(val title: String) {
    FRUTIGER("Frutiger Aero (оранжевая)"),
    CYAN_ORANGE("Бирюзово-оранжевая"),
    PASTEL("Пастельные цветы"),
    SUCCULENT("Суккуленты"),
    STAR_DREAM("Звёздная мечта"),
    RETRO_POOL("Ретро-бассейн"),
    PURPLE_SKY("Фиолетовое небо")
}

data class Settings(
    val theme: AppTheme = AppTheme.FRUTIGER,
    val animate: Boolean = true,         // анимация фона на главном экране
    val powerSave: Boolean = false,      // режим экономии: выключает декоративные анимации
    val draftPrompt: Boolean = true      // предлагать вернуть несохранённый текст
)

class Prefs(private val c: Context) {
    private val kTheme = intPreferencesKey("theme")
    private val kAnim = booleanPreferencesKey("bg_animate")
    private val kSave = booleanPreferencesKey("power_save")
    private val kDraft = booleanPreferencesKey("draft_prompt")

    val flow: Flow<Settings> = c.store.data.map {
        Settings(
            theme = AppTheme.entries.getOrElse(it[kTheme] ?: 0) { AppTheme.FRUTIGER },
            animate = it[kAnim] ?: true,
            powerSave = it[kSave] ?: false,
            draftPrompt = it[kDraft] ?: true
        )
    }

    suspend fun set(s: Settings) {
        c.store.edit {
            it[kTheme] = s.theme.ordinal
            it[kAnim] = s.animate
            it[kSave] = s.powerSave
            it[kDraft] = s.draftPrompt
        }
    }
}
