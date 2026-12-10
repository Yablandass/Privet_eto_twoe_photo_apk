@file:OptIn(ExperimentalMaterial3Api::class)

package app.planner.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.planner.AppViewModel
import app.planner.data.OccView
import app.planner.data.TaskRepo
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * «Выполнено в другое время»: человек указывает, когда сделал на самом деле.
 * Если задача входит в цепочку (применённый пресет) и сделана позже плана,
 * приложение предлагает сдвинуть остальные задачи цепочки на столько же.
 */
@Composable
fun LateDialog(o: OccView, repo: TaskRepo, app: AppViewModel, onClose: () -> Unit) {
    val c = LocalPanel.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    val now = remember { LocalTime.now() }
    val time = rememberTimePickerState(now.hour, now.minute, true)
    // Если нужно спросить про сдвиг: сколько задач и на сколько миллисекунд
    var ask by remember { mutableStateOf<Pair<Int, Long>?>(null) }

    val shift = ask
    if (shift == null) {
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Когда выполнено?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("«${o.title}» было запланировано на ${hm(o.dueMillis)}. Укажи, во сколько сделано на самом деле.", fontSize = 13.sp)
                    TimeInput(state = time)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val day = Instant.ofEpochMilli(o.dueMillis).atZone(zone).toLocalDate()
                    val at = day.atTime(time.hour, time.minute).atZone(zone).toInstant().toEpochMilli()
                    scope.launch {
                        val old = repo.completeAt(o.id, at)
                        if (old == null) { onClose(); return@launch }
                        app.pushUndo { repo.restoreState(old) }
                        val delta = at - o.dueMillis
                        val n = if (delta >= 60_000L) repo.chainAfter(o.id).size else 0
                        if (n > 0) ask = n to delta else onClose()
                    }
                }) { Text("Готово", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
        )
    } else {
        val (n, delta) = shift
        val min = (delta / 60_000L).toInt()
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Сдвинуть цепочку?") },
            text = {
                Text("Выполнено на $min мин позже плана. В этой цепочке впереди ещё задач: $n. Сдвинуть их на $min мин?")
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val items = repo.shiftChain(o.id, delta)
                        if (items.isNotEmpty()) app.pushUndo { repo.undoShift(items) }
                        onClose()
                    }
                }) { Text("Сдвинуть", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = onClose) { Text("Не сдвигать") } }
        )
    }
}
