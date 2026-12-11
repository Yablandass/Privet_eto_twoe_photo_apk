package app.planner.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.planner.AppViewModel

private val READY = setOf("tasks", "alarms", "timer", "calc", "calendar", "notes", "products")

/** Включён ли режим энергосбережения самого телефона. Следим за переключением, чтобы анимация сама оживала и гасла. */
@Composable
private fun rememberSystemPowerSave(): Boolean {
    val ctx = LocalContext.current
    val pm = remember { ctx.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var on by remember { mutableStateOf(pm.isPowerSaveMode) }
    DisposableEffect(Unit) {
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { on = pm.isPowerSaveMode }
        }
        ctx.registerReceiver(r, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        on = pm.isPowerSaveMode
        onDispose { ctx.unregisterReceiver(r) }
    }
    return on
}

@Composable
fun PlannerApp(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    PlannerTheme(s.theme) {
        val systemSave = rememberSystemPowerSave()
        val animate = s.animate && !s.powerSave && !systemSave
        val nav = rememberNavController()
        val goHome = { nav.popBackStack("home", inclusive = false); Unit }
        Box(Modifier.fillMaxSize()) {
            // Системная кнопка «Назад» работает через NavHost сама
            NavHost(nav, startDestination = "home") {
                composable("home") { HomeScreen(s.theme, animate, { nav.navigate(it) }, { nav.navigate("settings") }) }
                composable("all") { AllScreen(s.theme, { nav.navigate(it) }, { nav.popBackStack() }, goHome) }
                composable("stats") {
                    ModuleScreen(Module("stats", "Статистика", TileIcon.TASKS, 4), { nav.popBackStack() }, goHome)
                }
                composable("settings") {
                    SettingsScreen(s, vm::change, vm::pushUndo, { nav.popBackStack() }, goHome)
                }
                // Готовые разделы
                composable("tasks") { TasksScreen(false, vm, { nav.popBackStack() }, goHome, { nav.navigate("presets") }) }
                composable("presets") { PresetsScreen(vm, { nav.popBackStack() }, goHome) }
                composable("alarms") { TasksScreen(true, vm, { nav.popBackStack() }, goHome) }
                composable("calendar") { CalendarScreen(vm, { nav.popBackStack() }, goHome) }
                composable("notes") { NotesScreen(vm, { nav.popBackStack() }, goHome, { nav.navigate("lists") }) }
                composable("timer") { TimerScreen({ nav.popBackStack() }, goHome) }
                composable("products") { ProductsScreen(vm, { nav.popBackStack() }, goHome, { nav.navigate("shopping") }) }
                composable("lists") { ListsScreen(vm, { nav.popBackStack() }, goHome) }
                composable("shopping") { ShoppingScreen(vm, { nav.popBackStack() }, goHome) }
                composable("calc") { CalcScreen({ nav.popBackStack() }, goHome) }
                // Остальные пока заглушки с честной подписью
                MODULES.filter { it.route !in READY }.forEach { m ->
                    composable(m.route) { ModuleScreen(m, { nav.popBackStack() }, goHome) }
                }
            }
            if (vm.undoAvailable) {
                UndoBar(vm::undo, vm::dismissUndo, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
        }
    }
}
