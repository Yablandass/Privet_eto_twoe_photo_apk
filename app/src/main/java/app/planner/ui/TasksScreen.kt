@file:OptIn(ExperimentalMaterial3Api::class)

package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.AppViewModel
import app.planner.data.OccView
import app.planner.data.Status
import app.planner.data.TaskEntity
import app.planner.data.TaskRepo
import app.planner.logic.Repeat
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val RU = Locale("ru")
private const val WEEK_MS = 7 * 24 * 3600 * 1000L

internal fun hm(millis: Long): String = SimpleDateFormat("HH:mm", RU).format(Date(millis))

private fun dayTitle(epochDay: Long): String {
    val today = LocalDate.now().toEpochDay()
    return when (epochDay) {
        today -> "Сегодня"
        today + 1 -> "Завтра"
        else -> LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", RU))
            .replaceFirstChar { it.uppercase() }
    }
}

/** Экран «Ежедневные задачи» (alarmMode = false) и «Будильники» (alarmMode = true). Один и тот же код. */
@Composable
fun TasksScreen(alarmMode: Boolean, app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit, onPresets: () -> Unit = {}) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext
    val repo = remember { TaskRepo(ctx) }
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }

    val from = remember { LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli() }
    val flow = remember { repo.observe(from, from + WEEK_MS, alarmMode) }
    val occs by flow.collectAsStateWithLifecycle(emptyList())
    var late by remember { mutableStateOf<OccView?>(null) }   // для окна «выполнено в другое время»

    // Список с заголовками дней
    val rows = remember(occs) {
        val out = mutableListOf<Any>()
        var last = Long.MIN_VALUE
        for (o in occs) {
            val d = Instant.ofEpochMilli(o.dueMillis).atZone(zone).toLocalDate().toEpochDay()
            if (d != last) { out += dayTitle(d); last = d }
            out += o
        }
        out
    }

    var showAdd by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(if (alarmMode) "Будильники" else "Ежедневные задачи", onBack, onHome)
        PermissionBanner()
        Button(
            onClick = { showAdd = true },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = androidx.compose.ui.graphics.Color.White)
        ) { Text(if (alarmMode) "+ Новый будильник" else "+ Новая задача") }
        if (!alarmMode) {
            OutlinedButton(onClick = onPresets, modifier = Modifier.fillMaxWidth().padding(12.dp, 0.dp)) {
                Text("Пресеты (готовые распорядки)", color = c.accent)
            }
        }

        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (alarmMode) "Будильников пока нет." else "Задач на ближайшую неделю пока нет.",
                    color = c.text.copy(alpha = .7f)
                )
            }
        } else {
            late?.let { LateDialog(it, repo, app) { late = null } }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp)) {
                items(rows) { r ->
                    if (r is String) {
                        Text(r, color = c.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    } else {
                        val o = r as OccView
                        OccRow(
                            o,
                            onToggle = {
                                scope.launch { if (o.status == Status.DONE) repo.reopen(o.id) else repo.complete(o.id, false) }
                            },
                            onSkip = { scope.launch { repo.skip(o.id) } },
                            onLate = { late = o },
                            onDelete = {
                                scope.launch {
                                    val snap = repo.delete(o.taskId)
                                    if (snap != null) app.pushUndo { repo.restore(snap) }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddDialog(
            alarmMode = alarmMode,
            onDismiss = { showAdd = false },
            onSave = { t ->
                showAdd = false
                scope.launch {
                    val id = repo.add(t)
                    // Undo добавления: удалить созданную задачу
                    app.pushUndo { repo.delete(id) }
                }
            }
        )
    }
}

@Composable
internal fun OccRow(o: OccView, onToggle: () -> Unit, onSkip: () -> Unit, onDelete: () -> Unit, onLate: (() -> Unit)? = null) {
    val c = LocalPanel.current
    val struck = o.status == Status.DONE || o.status == Status.MISSED
    val statusText = when (o.status) {
        Status.DONE -> "выполнено" + (o.doneAtMillis?.let { " в ${hm(it)}" } ?: "")
        Status.MISSED -> "пропущено"
        Status.SNOOZED -> "отложено"
        else -> if (o.dueMillis < System.currentTimeMillis()) "время прошло" else "ждёт"
    }
    var menu by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxWidth().padding(vertical = 3.dp), color = c.surface, shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
        Row(Modifier.padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = o.status == Status.DONE, onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.text.copy(alpha = .6f))
            )
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(
                    o.title, color = c.text.copy(alpha = if (struck) .55f else 1f), fontWeight = FontWeight.SemiBold,
                    textDecoration = if (struck) TextDecoration.LineThrough else null
                )
                val extras = buildList {
                    add(hm(o.dueMillis)); add(statusText)
                    if (o.alarm) add("будильник") else if (!o.notify) add("без уведомления")
                    if (o.timerSec > 0) add("таймер ${o.timerSec / 60} мин")
                }
                Text(extras.joinToString(" · "), color = c.text.copy(alpha = .65f), fontSize = 12.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = c.text, fontSize = 20.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (o.status == Status.PENDING || o.status == Status.SNOOZED) {
                        DropdownMenuItem(text = { Text("Пропустить") }, onClick = { menu = false; onSkip() })
                    }
                    if (onLate != null && o.status != Status.DONE) {
                        DropdownMenuItem(text = { Text("Выполнено в другое время…") }, onClick = { menu = false; onLate() })
                    }
                    DropdownMenuItem(text = { Text("Удалить задачу") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun AddDialog(alarmMode: Boolean, onDismiss: () -> Unit, onSave: (TaskEntity) -> Unit) {
    val c = LocalPanel.current
    val zone = remember { ZoneId.systemDefault() }
    val now = remember { LocalTime.now() }
    val time = rememberTimePickerState(initialHour = now.hour, initialMinute = now.minute, is24Hour = true)

    var title by remember { mutableStateOf(if (alarmMode) "Будильник" else "") }
    var notify by remember { mutableStateOf(true) }
    // У будильника таймер обязателен (по умолчанию 5 минут), у задачи он необязательный
    var timerMin by remember { mutableStateOf(if (alarmMode) "5" else "") }
    var repeat by remember { mutableIntStateOf(Repeat.ONCE) }
    var mask by remember { mutableIntStateOf(0b0011111) }       // по умолчанию пн–пт
    var interval by remember { mutableStateOf("2") }
    var tomorrow by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    var sound by remember { mutableStateOf("") }   // адрес выбранной мелодии; пусто — стандартная
    val soundName = remember(sound) {
        if (sound.isBlank()) "стандартная"
        else runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(sound))?.getTitle(ctx) }.getOrNull() ?: "выбрана"
    }
    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val u = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            sound = u?.toString() ?: ""
        }
    }

    fun trySave() {
        val t = title.trim()
        if (t.isEmpty()) { error = "Впиши название"; return }
        val iv = interval.toIntOrNull() ?: 0
        if (repeat == Repeat.WEEKDAYS && mask == 0) { error = "Выбери хотя бы один день недели"; return }
        if (repeat == Repeat.INTERVAL && iv <= 0) { error = "Впиши, через сколько дней повторять"; return }
        val alarm = alarmMode
        val minutes = (timerMin.toIntOrNull() ?: 0).coerceIn(0, 24 * 60)
        if (alarmMode && minutes <= 0) { error = "Впиши, на сколько минут ставить таймер"; return }
        val task = TaskEntity(
            title = t,
            notify = notify || alarm,
            alarm = alarm,
            timerSec = minutes * 60,
            repeatType = repeat,
            weekMask = mask,
            intervalDays = iv,
            hour = time.hour,
            minute = time.minute,
            startEpochDay = LocalDate.now().toEpochDay() + if (repeat == Repeat.ONCE && tomorrow) 1 else 0,
            soundUri = if (alarm) sound else ""
        )
        if (Repeat.nextDue(task.rule(), System.currentTimeMillis(), zone) == null) {
            error = "Это время уже прошло. Выбери «Завтра» или другое время."
            return
        }
        onSave(task)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (alarmMode) "Новый будильник" else "Новая задача") },
        confirmButton = { TextButton(onClick = { trySave() }) { Text("Сохранить", color = c.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it; error = null }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Время", fontWeight = FontWeight.SemiBold)
                TimeInput(state = time)

                Text("Повтор", fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Repeat.ONCE to "Разово", Repeat.DAILY to "Каждый день", Repeat.WEEKDAYS to "По дням недели", Repeat.INTERVAL to "Через N дней")
                        .forEach { (type, label) ->
                            FilterChip(selected = repeat == type, onClick = { repeat = type; error = null }, label = { Text(label) })
                        }
                }
                when (repeat) {
                    Repeat.ONCE -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = !tomorrow, onClick = { tomorrow = false; error = null }, label = { Text("Сегодня") })
                        FilterChip(selected = tomorrow, onClick = { tomorrow = true; error = null }, label = { Text("Завтра") })
                    }
                    Repeat.WEEKDAYS -> Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEachIndexed { i, name ->
                            FilterChip(
                                selected = ((mask shr i) and 1) == 1,
                                onClick = { mask = mask xor (1 shl i); error = null },
                                label = { Text(name) }
                            )
                        }
                    }
                    Repeat.INTERVAL -> OutlinedTextField(
                        interval, { interval = it.filter(Char::isDigit).take(3); error = null },
                        label = { Text("Повторять каждые … дней") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }

                if (alarmMode) {
                    OutlinedTextField(
                        timerMin, { timerMin = it.filter(Char::isDigit).take(4); error = null },
                        label = { Text("Таймер, минут") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Мелодия будильника")
                            if (sound.isNotBlank()) i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(sound))
                            soundPicker.launch(i)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("🔔 Мелодия: $soundName", color = c.accent) }
                } else {
                    SwitchLine("Показывать уведомление", notify) { notify = it }
                    OutlinedTextField(
                        timerMin, { timerMin = it.filter(Char::isDigit).take(4); error = null },
                        label = { Text("Таймер задачи, минут (запускается кнопкой в уведомлении)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let { Text(it, color = androidx.compose.ui.graphics.Color(0xFFD32F2F), fontSize = 13.sp) }
            }
        }
    )
}

@Composable
private fun SwitchLine(label: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(v, onChange)
    }
}
