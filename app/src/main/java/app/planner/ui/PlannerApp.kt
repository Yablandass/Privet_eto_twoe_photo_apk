package app.planner.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.planner.AppViewModel

@Composable
fun PlannerApp(vm: AppViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    PlannerTheme(s.theme) {
        val nav = rememberNavController()
        val goHome = { nav.popBackStack("home", inclusive = false); Unit }
        Box(Modifier.fillMaxSize()) {
            // Системная кнопка «Назад» работает через NavHost сама
            NavHost(nav, startDestination = "home") {
                composable("home") { HomeScreen({ nav.navigate(it) }, { nav.navigate("settings") }) }
                composable("settings") {
                    SettingsScreen(s, vm::change, { nav.popBackStack() }, goHome)
                }
                MODULES.forEach { m ->
                    composable(m.route) { ModuleScreen(m, { nav.popBackStack() }, goHome) }
                }
            }
            if (vm.undoAvailable) {
                UndoBar(vm::undo, vm::dismissUndo, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            }
        }
    }
}
