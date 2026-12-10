package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

private val RU = Locale("ru")

private fun epochDayOf(millis: Long, zone: ZoneId): Long =
    Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()

/**
 * Будущие повторы задач хранятся не как записи, а как правило. Чтобы календарь показывал их заранее,
 * достраиваем «виртуальные» срабатывания по правилу (id = -1, только для просмотра).
 * Прошлые дни не достраиваем: там показываем только то, что реально было.
 */
private fun withProjected(stored: List<OccView>, tasks: List<TaskEntity>, from: Long, to: Long, zone: ZoneId): List<OccView> {
    val have = stored.map { it.taskId to it.dueMillis }.toHashSet()
    val now = System.currentTimeMillis()
    val out = stored.toMutableList()
    for (t in tasks) {
        var next: Long? = Repeat.nextDue(t.rule(), maxOf(from, now) - 1, zone)
        var n = 0
        while (n < 62) {
            val due: Long = next ?: break
            if (due >= to) break
            if (Pair(t.id, due) !in have) {
                out += OccView(-1L, t.id, t.title, due, Status.PENDING, null, t.timerSec, t.notify, t.alarm, t.repeatType)
            }
            next = Repeat.nextDue(t.rule(), due, zone)
            n++
        }
    }
    return out.sortedBy { it.dueMillis }
}

/** Календарь: месяц сеткой, нажатие на день показывает его список. */
@Composable
fun CalendarScreen(app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext
    val repo = remember { TaskRepo(ctx) }
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }

    var offset by rememberSaveable { mutableIntStateOf(0) }                 // сдвиг от текущего месяца
    var selected by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val ym = remember(offset) { YearMonth.now().plusMonths(offset.toLong()) }
    val from = remember(ym) { ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() }
    val to = remember(ym) { ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() }

    val storedFlow = remember(ym) { repo.observeRange(from, to) }
    val stored by storedFlow.collectAsStateWithLifecycle(emptyList())
    val tasksFlow = remember { repo.observeTasks() }
    val tasks by tasksFlow.collectAsStateWithLifecycle(emptyList())

    val byDay = remember(stored, tasks, ym) { withProjected(stored, tasks, from, to, zone).groupBy { epochDayOf(it.dueMillis, zone) } }
    val today = LocalDate.now().toEpochDay()

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Календарь", onBack, onHome)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            // Переключатель месяцев
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { offset-- }) { Text("‹", color = c.accent, fontSize = 28.sp) }
                Text(
                    ym.month.getDisplayName(TextStyle.FULL_STANDALONE, RU).replaceFirstChar { it.uppercase() } + " " + ym.year,
                    color = c.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                TextButton(onClick = { offset++ }) { Text("›", color = c.accent, fontSize = 28.sp) }
            }
            if (offset != 0 || selected != today) {
                TextButton(onClick = { offset = 0; selected = today }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Сегодня", color = c.accent)
                }
            }

            // Названия дней недели
            Row {
                listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                    Text(it, color = c.text.copy(alpha = .6f), fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }

            // Сетка дней
            val lead = ym.atDay(1).dayOfWeek.value - 1
            val days = ym.lengthOfMonth()
            val rows = (lead + days + 6) / 7
            for (r in 0 until rows) {
                Row {
                    for (col in 0..6) {
                        val day = r * 7 + col - lead + 1
                        if (day in 1..days) {
                            val epoch = ym.atDay(day).toEpochDay()
                            DayCell(
                                day = day, isToday = epoch == today, isSelected = epoch == selected,
                                items = byDay[epoch].orEmpty(), modifier = Modifier.weight(1f),
                                onClick = { selected = epoch }
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(dayHeader(selected), color = c.accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            val list = byDay[selected].orEmpty()
            if (list.isEmpty()) {
                Text("На этот день ничего нет.", color = c.text.copy(alpha = .7f), modifier = Modifier.padding(vertical = 12.dp))
            }
            list.forEach { o ->
                if (o.id < 0) {
                    ProjectedRow(o)
                } else {
                    OccRow(
                        o,
                        onToggle = { scope.launch { if (o.status == Status.DONE) repo.reopen(o.id) else repo.complete(o.id, false) } },
                        onSkip = { scope.launch { repo.skip(o.id) } },
                        onDelete = {
                            scope.launch {
                                val snap = repo.delete(o.taskId)
                                if (snap != null) app.pushUndo { repo.restore(snap) }
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(96.dp))
        }
    }
}

private fun dayHeader(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)).replaceFirstChar { it.uppercase() }

@Composable
private fun DayCell(day: Int, isToday: Boolean, isSelected: Boolean, items: List<OccView>, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalPanel.current
    val bg = when {
        isSelected -> c.accent
        isToday -> c.surface
        else -> androidx.compose.ui.graphics.Color.Transparent
    }
    val fg = if (isSelected) androidx.compose.ui.graphics.Color.White else c.text
    val hasPending = items.any { it.status == Status.PENDING || it.status == Status.SNOOZED }
    Box(
        modifier.padding(2.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(day.toString(), color = fg, fontWeight = if (isToday) FontWeight.ExtraBold else FontWeight.Normal)
        if (items.isNotEmpty()) {
            // Точка: яркая, если есть невыполненное; блёклая, если всё уже отмечено
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(6.dp).clip(CircleShape)
                    .background((if (isSelected) androidx.compose.ui.graphics.Color.White else c.accent).copy(alpha = if (hasPending) 1f else .35f))
            )
        }
    }
}

/** Будущее срабатывание по расписанию: показываем, но отмечать пока нельзя (его ещё не было). */
@Composable
private fun ProjectedRow(o: OccView) {
    val c = LocalPanel.current
    val time = SimpleDateFormat("HH:mm", RU).format(Date(o.dueMillis))
    Surface(Modifier.fillMaxWidth().padding(vertical = 3.dp), color = c.surface, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(14.dp, 10.dp)) {
            Text(o.title, color = c.text, fontWeight = FontWeight.SemiBold)
            val extra = buildList {
                add(time); add("по расписанию")
                if (o.alarm) add("будильник")
            }
            Text(extra.joinToString(" · "), color = c.text.copy(alpha = .65f), fontSize = 12.sp)
        }
    }
}
