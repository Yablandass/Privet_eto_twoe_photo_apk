package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.planner.notify.TimerStore
import kotlinx.coroutines.delay

private fun mmss(totalSec: Long): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/**
 * Экран таймера. Сам таймер живёт не здесь, а в системе (AlarmManager + уведомление с отсчётом),
 * поэтому он работает при закрытом приложении. Экран только показывает оставшееся время.
 */
@Composable
fun TimerScreen(onBack: () -> Unit, onHome: () -> Unit) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext

    var end by remember { mutableStateOf(TimerStore.endMillis(ctx)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var minutes by remember { mutableStateOf("5") }
    var seconds by remember { mutableStateOf("0") }
    var finished by remember { mutableStateOf(false) }

    // Обновляем цифры раз в 250 мс только пока таймер идёт и экран открыт
    LaunchedEffect(end) {
        val e = end ?: return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            if (now >= e) { end = null; finished = true; break }
            delay(250)
        }
    }

    val running = end != null
    val remaining = if (end != null) ((end!! - now) / 1000 + 1).coerceAtLeast(0) else 0L

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Таймер", onBack, onHome)
        PermissionBanner()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (running) {
                Text(mmss(remaining), color = c.accent, fontSize = 64.sp, fontWeight = FontWeight.ExtraBold)
                Text("Таймер идёт. Можно закрыть приложение: сигнал придёт сам.", color = c.text, fontSize = 13.sp)
                Button(
                    onClick = { TimerStore.cancel(ctx); end = null },
                    colors = ButtonDefaults.buttonColors(containerColor = c.tileBottom, contentColor = c.ink)
                ) { Text("Отменить") }
            } else {
                if (finished) Text("Время вышло!", color = c.accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        minutes, { minutes = it.filter(Char::isDigit).take(3); finished = false },
                        label = { Text("Минуты") }, singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        seconds, { seconds = it.filter(Char::isDigit).take(2); finished = false },
                        label = { Text("Секунды") }, singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 5, 10, 15, 30).forEach { m ->
                        AssistChip(onClick = { minutes = m.toString(); seconds = "0"; finished = false }, label = { Text("$m мин") })
                    }
                }
                Button(
                    onClick = {
                        val total = (minutes.toIntOrNull() ?: 0) * 60 + (seconds.toIntOrNull() ?: 0)
                        if (total > 0) {
                            TimerStore.start(ctx, total)
                            end = TimerStore.endMillis(ctx)
                            now = System.currentTimeMillis()
                            finished = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Старт") }
            }
        }
    }
}
