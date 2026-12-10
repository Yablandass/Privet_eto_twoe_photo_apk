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
import app.planner.data.AppTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign

class Module(val route: String, val title: String, val icon: TileIcon, val stage: Int)

/** Все разделы приложения. На главном экране — девять из них, остальные на экране «Все разделы». */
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

/** Девять плиток главного экрана, как на картинках-образцах. */
private val HOME_ROUTES = listOf("calendar", "tasks", "alarms", "timer", "calc", "widgets", "notes", "chats", "products")

private fun greeting(): String {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Доброе утро!"
        in 12..17 -> "Добрый день!"
        in 18..22 -> "Добрый вечер!"
        else -> "Доброй ночи!"
    }
}

@Composable
fun HomeScreen(theme: AppTheme, animate: Boolean, onOpen: (String) -> Unit, onSettings: () -> Unit) {
    val c = LocalPanel.current
    val hello = remember { greeting() }
    Box(Modifier.fillMaxSize()) {
        ThemeBackground(theme, animate)   // анимированный фон; сам рисуется кодом
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(hello, color = c.homeText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("Пусть день будет продуктивным ✨", color = c.homeText.copy(alpha = 0.85f), fontSize = 15.sp)
                }
                GearButton(onSettings)
            }
            Spacer(Modifier.height(20.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                HOME_ROUTES.mapNotNull { r -> MODULES.firstOrNull { it.route == r } }.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { m -> Tile(m.title, m.icon, { onOpen(m.route) }, Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                TodayBanner { onOpen("calendar") }
                Spacer(Modifier.height(12.dp))
            }
            BottomNav(onGrid = { onOpen("all") }, onBars = { onOpen("stats") }, modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}

@Composable
private fun TodayBanner(onClick: () -> Unit) {
    val c = LocalPanel.current
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.fillMaxWidth().height(60.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (c.dark) 0.18f else 0.36f), Color.White.copy(alpha = if (c.dark) 0.06f else 0.16f))))
            .border(1.2.dp, Color.White.copy(alpha = 0.4f), shape)
            .clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(28.dp)) {
            val ctr = Offset(size.width / 2, size.height / 2)
            val p = Path()
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) size.width * 0.48f else size.width * 0.2f
                val a = Math.toRadians(-90.0 + i * 36.0)
                val x = ctr.x + (r * Math.cos(a)).toFloat(); val y = ctr.y + (r * Math.sin(a)).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, c.iconAccent)
        }
        Spacer(Modifier.width(16.dp))
        Text("Планы на сегодня — открыть календарь", color = c.homeText, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Canvas(Modifier.size(12.dp, 18.dp)) {
            val p = Path().apply { moveTo(2f, 2f); lineTo(size.width - 2f, size.height / 2); lineTo(2f, size.height - 2f) }
            drawPath(p, c.homeText, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

/** Экран «Все разделы» (средняя кнопка внизу): все плитки, включая те, что не поместились на главный. */
@Composable
fun AllScreen(theme: AppTheme, onOpen: (String) -> Unit, onBack: () -> Unit, onHome: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        ThemeBackground(theme, false)
        Column(Modifier.fillMaxSize()) {
            TopBar("Все разделы", onBack, onHome)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp).navigationBarsPadding()) {
                MODULES.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { m -> Tile(m.title, m.icon, { onOpen(m.route) }, Modifier.weight(1f)) }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(12.dp))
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
    Column(Modifier.fillMaxSize().background(c.background)) {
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
    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Настройки", onBack, onHome)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Тема", color = c.accent, fontWeight = FontWeight.Bold)
            AppTheme.entries.forEach { th ->
                val swatch = panelFor(th)
                Row(
                    Modifier.fillMaxWidth().selectable(s.theme == th, role = Role.RadioButton) { onChange(s.copy(theme = th)) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(s.theme == th, null)
                    Spacer(Modifier.width(12.dp))
                    Canvas(Modifier.size(22.dp)) {
                        drawCircle(swatch.background)
                        drawCircle(swatch.iconAccent, size.width * 0.28f)
                        drawCircle(Color.White.copy(alpha = 0.6f), size.width / 2, style = Stroke(1.dp.toPx()))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(th.title, color = c.text)
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchRow("Анимация фона", "Двигаются пузырьки, цветы, звёзды. Если выключить, фон будет неподвижной картинкой.", s.animate) {
                onChange(s.copy(animate = it))
            }
            Spacer(Modifier.height(16.dp))
            SwitchRow("Режим экономии", "Выключает анимацию фона. Будильники и уведомления работают как обычно.", s.powerSave) {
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
