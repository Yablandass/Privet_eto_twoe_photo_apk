package app.planner.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("settings")

/** Шесть тем оформления. Номера (id) менять нельзя: они хранятся в настройках. */
enum class AppTheme(val id: Int, val title: String) {
    FRUTIGER(0, "Frutiger Aero (оранжевая)"),
    CYAN_ORANGE(1, "Бирюзово-оранжевая"),
    // номер 2 был у удалённой темы «Пастельные цветы»: его нельзя использовать заново
    SUCCULENT(3, "Суккуленты"),
    STAR_DREAM(4, "Облачный закат"),
    RETRO_POOL(5, "Ретро-бассейн"),
    PURPLE_SKY(6, "Фиолетовое небо")
}

data class Settings(
    val theme: AppTheme = AppTheme.FRUTIGER,
    val animate: Boolean = true,         // анимация фона на главном экране
    val powerSave: Boolean = false,      // режим экономии: выключает декоративные анимации
    val draftPrompt: Boolean = true,     // предлагать вернуть несохранённый текст
    val homeSubtitle: String = DEFAULT_SUBTITLE   // фраза под приветствием на главном экране
)

const val DEFAULT_SUBTITLE = "Пусть день будет продуктивным ✨"

class Prefs(private val c: Context) {
    private val kTheme = intPreferencesKey("theme")
    private val kAnim = booleanPreferencesKey("bg_animate")
    private val kSave = booleanPreferencesKey("power_save")
    private val kDraft = booleanPreferencesKey("draft_prompt")
    private val kSub = stringPreferencesKey("home_subtitle")

    val flow: Flow<Settings> = c.store.data.map {
        Settings(
            theme = AppTheme.entries.firstOrNull { t -> t.id == (it[kTheme] ?: 0) } ?: AppTheme.FRUTIGER,
            animate = it[kAnim] ?: true,
            powerSave = it[kSave] ?: false,
            draftPrompt = it[kDraft] ?: true,
            homeSubtitle = it[kSub] ?: DEFAULT_SUBTITLE
        )
    }

    suspend fun set(s: Settings) {
        c.store.edit {
            it[kTheme] = s.theme.id
            it[kAnim] = s.animate
            it[kSave] = s.powerSave
            it[kDraft] = s.draftPrompt
            it[kSub] = s.homeSubtitle
        }
    }
}
