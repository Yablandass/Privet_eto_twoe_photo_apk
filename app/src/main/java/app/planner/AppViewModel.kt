package app.planner

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.planner.data.Prefs
import app.planner.data.Settings
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Общая модель приложения. Здесь же живёт Undo:
 * каждое изменение запоминает, как его отменить. Пока человек не нажмёт крестик,
 * внизу висит «Вернуть предыдущее состояние?». Можно отменять несколько действий подряд.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)

    val settings = prefs.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    // Стек способов отмены. Пусто — панель Undo скрыта.
    private val history = ArrayDeque<suspend () -> Unit>()
    var undoAvailable by mutableStateOf(false)
        private set

    fun pushUndo(undo: suspend () -> Unit) {
        history.addLast(undo)
        if (history.size > 20) history.removeFirst()   // ограниченная память
        undoAvailable = true
    }

    fun change(new: Settings) {
        val old = settings.value
        if (new == old) return
        pushUndo { prefs.set(old) }
        viewModelScope.launch { prefs.set(new) }
    }

    fun undo() {
        val action = history.removeLastOrNull() ?: return
        undoAvailable = history.isNotEmpty()
        viewModelScope.launch { action() }
    }

    /** Крестик: изменения остаются, история очищается. */
    fun dismissUndo() {
        history.clear()
        undoAvailable = false
    }
}
