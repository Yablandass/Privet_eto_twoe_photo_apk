package app.planner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.planner.data.NoteRepo
import app.planner.data.TaskRepo
import app.planner.notify.Notifier
import app.planner.ui.PlannerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Каналы уведомлений и проверка, что все сигналы на месте
        Notifier.ensureChannels(this)
        lifecycleScope.launch(Dispatchers.IO) {
            TaskRepo(applicationContext).refreshAll(afterBoot = false)
            NoteRepo(applicationContext).cleanup()
        }
        setContent {
            val vm: AppViewModel = viewModel()
            PlannerApp(vm)
        }
    }
}
