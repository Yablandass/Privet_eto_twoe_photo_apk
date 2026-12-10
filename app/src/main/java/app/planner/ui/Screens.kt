package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.Role
import app.planner.data.Settings
import app.planner.notify.NotifTexts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.planner.data.ThemeMode

class Module(val route: String, val title: String, val icon: TileIcon, val stage: Int)

/** Десять плиток главного экрана, в том порядке, как на картинках. */
val MODULES = listOf(
    Module("tasks", "Ежедневные задачи", TileIcon.TASKS, 2),
    Module("alarms", "Будильники", TileIcon.ALARM, 2),
    Module("calendar", "Календарь", TileIcon.CALENDAR, 2),
    Module("calc", "Калькулятор", TileIcon.CALC, 2),
    Module("timer", "Таймер", TileIcon.TIMER, 2),
    Module("wheel", "Колесо фортуны", TileIcon.WHEEL, 4),
    Module("products", "Продукты", TileIcon.PRODUCTS, 4),
    Module("widgets", "Виджеты", TileIcon.WIDGETS, 8),
    Module("notes", "Заметки", TileIcon.NOTES, 3),
    Module("chats", "Чаты", TileIcon.CHATS, 6),
)

/** Фон «плата»: тонкие линии с кружками. Рисуется один раз, лёгкий. */
private fun Modifier.circuitBackground(c: PanelColors) = this
    .background(c.background)
    .drawBehind {
        val s = 1.dp.toPx()
        var y = 60.dp.toPx()
        while (y < size.height) {
            drawLine(c.line.copy(alpha = .5f), Offset(0f, y), Offset(size.width * .12f, y), s)
            drawCircle(c.line, 3.dp.toPx(), Offset(size.width * .12f, y), style = androidx.compose.ui.graphics.drawscope.Stroke(s))
            drawLine(c.line.copy(alpha = .5f), Offset(size.width, y + 40.dp.toPx()), Offset(size.width * .9f, y + 40.dp.toPx()), s)
            y += 150.dp.toPx()
        }
        drawLine(c.line.copy(alpha = .4f), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), s)
    }

@Composable
fun HomeScreen(onOpen: (String) -> Unit, onSettings: () -> Unit) {
    val c = LocalPanel.current
    Column(Modifier.fillMaxSize().circuitBackground(c).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Главная", color = c.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onSettings) { Text("Настройки", color = c.accent) }
        }
        // Ленивая сетка: тяжёлые вещи создаются только для видимых плиток
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 24.dp + 56.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(MODULES.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { m -> Tile(m.title, m.icon, { onOpen(m.route) }, Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Верхняя панель: стрелка «Назад» слева, «На главную» справа. Есть на каждом экране. */
@Composable
fun TopBar(title: String, onBack: () -> Unit, onHome: (() -> Unit)?) {
    val c = LocalPanel.current
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("←", color = c.accent, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        Text(title, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        if (onHome != null) TextButton(onClick = onHome) { Text("На главную", color = c.accent) }
    }
}

/** Честная заглушка: прямо говорит, что раздел ещё не готов, и на каком этапе будет. */
@Composable
fun ModuleScreen(m: Module, onBack: () -> Unit, onHome: () -> Unit) {
    val c = LocalPanel.current
    Column(Modifier.fillMaxSize().circuitBackground(c)) {
        TopBar(m.title, onBack, onHome)
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "Раздел «${m.title}» ещё не сделан.\nОн будет добавлен на этапе ${m.stage}.",
                color = c.text, fontSize = 16.sp
            )
        }
    }
}

@Composable
fun SettingsScreen(
    s: Settings, onChange: (Settings) -> Unit, pushUndo: (suspend () -> Unit) -> Unit,
    onBack: () -> Unit, onHome: () -> Unit
) {
    val c = LocalPanel.current
    Column(Modifier.fillMaxSize().circuitBackground(c)) {
        TopBar("Настройки", onBack, onHome)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Тема", color = c.accent, fontWeight = FontWeight.Bold)
            listOf(ThemeMode.SYSTEM to "Как в телефоне", ThemeMode.LIGHT to "Светлая (оранжевая)", ThemeMode.DARK to "Тёмная (фиолетовая)")
                .forEach { (mode, label) ->
                    Row(
                        Modifier.fillMaxWidth().selectable(s.theme == mode, role = Role.RadioButton) { onChange(s.copy(theme = mode)) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(s.theme == mode, null)
                        Spacer(Modifier.width(12.dp))
                        Text(label, color = c.text)
                    }
                }
            Spacer(Modifier.height(16.dp))
            SwitchRow("Режим экономии", "Выключает украшения. Будильники и уведомления работают как обычно.", s.powerSave) {
                onChange(s.copy(powerSave = it))
            }
            SwitchRow("Предлагать вернуть несохранённый текст", "Если случайно вышла из экрана с текстом.", s.draftPrompt) {
                onChange(s.copy(draftPrompt = it))
            }
            Spacer(Modifier.height(20.dp))
            NotifTextsSection(pushUndo)
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, v: Boolean, on: (Boolean) -> Unit) {
    val c = LocalPanel.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontWeight = FontWeight.SemiBold)
            Text(sub, color = c.text.copy(alpha = .7f), fontSize = 12.sp)
        }
        Switch(v, on)
    }
}

/** Панель Undo. Висит, пока не нажат крестик. Крестик оставляет изменения. */
@Composable
fun UndoBar(onUndo: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalPanel.current
    Surface(modifier.padding(12.dp), color = c.surface, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), tonalElevation = 6.dp) {
        Row(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Изменения внесены.", color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Вернуть предыдущее состояние?", color = c.text.copy(alpha = .8f), fontSize = 12.sp)
            }
            TextButton(onClick = onUndo) { Text("Вернуть", color = c.accent, fontWeight = FontWeight.Bold) }
            TextButton(onClick = onClose) { Text("✕", color = c.text, fontSize = 18.sp) }
        }
    }
}

/** Тексты уведомлений. Правка применяется кнопкой «Сохранить» и отменяется панелью «Вернуть». */
@Composable
private fun NotifTextsSection(pushUndo: (suspend () -> Unit) -> Unit) {
    val c = LocalPanel.current
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val start = remember { NotifTexts.get(ctx) }
    var task by remember { mutableStateOf(start.task) }
    var alarmEnd by remember { mutableStateOf(start.alarmEnd) }
    var alarmNext by remember { mutableStateOf(start.alarmNext) }
    var timerEnd by remember { mutableStateOf(start.timerEnd) }
    var actionEnd by remember { mutableStateOf(start.actionTimerEnd) }

    fun apply(new: NotifTexts.T) {
        val old = NotifTexts.get(ctx)
        if (new == old) return
        NotifTexts.set(ctx, new)
        pushUndo { NotifTexts.set(ctx, old) }
    }

    Text("Тексты уведомлений", color = c.accent, fontWeight = FontWeight.Bold)
    Text("Вместо стандартных слов. Где написано {время}, подставится нужное время.", color = c.text.copy(alpha = .7f), fontSize = 12.sp)
    Spacer(Modifier.height(8.dp))
    NotifField("Обычная задача", task) { task = it }
    NotifField("Будильник: конец таймера", alarmEnd) { alarmEnd = it }
    NotifField("Будильник: следующий", alarmNext) { alarmNext = it }
    NotifField("Таймер закончился", timerEnd) { timerEnd = it }
    NotifField("Таймер после задачи закончился", actionEnd) { actionEnd = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = {
                apply(NotifTexts.T(task.trim(), alarmEnd.trim(), alarmNext.trim(), timerEnd.trim(), actionEnd.trim()))
            },
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = androidx.compose.ui.graphics.Color.White)
        ) { Text("Сохранить") }
        TextButton(onClick = {
            val d = NotifTexts.DEFAULT
            task = d.task; alarmEnd = d.alarmEnd; alarmNext = d.alarmNext; timerEnd = d.timerEnd; actionEnd = d.actionTimerEnd
            apply(d)
        }) { Text("Сбросить", color = c.accent) }
    }
}

@Composable
private fun NotifField(label: String, v: String, set: (String) -> Unit) {
    OutlinedTextField(v, set, label = { Text(label) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
}
