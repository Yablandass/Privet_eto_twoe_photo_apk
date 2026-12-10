package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.planner.data.NoteEntity

/*
 * Форматирование хранится прямо в тексте заметки простыми значками:
 *   **жирный**   *курсив*   «# » в начале строки — заголовок
 *   «• » — пункт списка   «☐ » / «☑ » — чек-лист
 * Поэтому менять базу данных не нужно, а текст всегда можно прочитать и без приложения.
 */

const val BULLET = "• "
const val BOX_OFF = "☐ "
const val BOX_ON = "☑ "
private val LIST_PREFIXES = listOf(BULLET, BOX_OFF, BOX_ON)

/**
 * Умный ввод: после Enter в списке следующая строка начинается с того же значка;
 * Enter на пустом пункте заканчивает список; строка из одной точки «.» + Enter превращается в «• ».
 */
fun smartEdit(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val t = new.text
    val cur = new.selection.start
    val enterTyped = new.selection.collapsed && t.length == old.text.length + 1 && cur > 0 && t[cur - 1] == '\n'
    if (!enterTyped) return new
    val lineStart = t.lastIndexOf('\n', cur - 2) + 1       // если перевода строки до этого не было, получится 0
    val line = t.substring(lineStart, cur - 1)
    if (line == ".") {
        return TextFieldValue(t.substring(0, lineStart) + BULLET + t.substring(cur), TextRange(lineStart + BULLET.length))
    }
    val prefix = LIST_PREFIXES.firstOrNull { line.startsWith(it) } ?: return new
    if (line == prefix) {   // пустой пункт: список закончился
        return TextFieldValue(t.substring(0, lineStart) + t.substring(cur), TextRange(lineStart))
    }
    val next = if (prefix == BULLET) BULLET else BOX_OFF
    return TextFieldValue(t.substring(0, cur) + next + t.substring(cur), TextRange(cur + next.length))
}

/** Обернуть выделенное в [marker]. Если ничего не выделено, ставит пару значков и курсор между ними. */
fun wrapSelection(v: TextFieldValue, marker: String): TextFieldValue {
    val s = v.selection.min
    val e = v.selection.max
    val t = v.text
    return if (s == e) {
        TextFieldValue(t.substring(0, s) + marker + marker + t.substring(e), TextRange(s + marker.length))
    } else {
        TextFieldValue(t.substring(0, s) + marker + t.substring(s, e) + marker + t.substring(e), TextRange(e + 2 * marker.length))
    }
}

/** Поставить [prefix] в начало текущей строки; такой же значок убирается, другой заменяется. */
fun toggleLinePrefix(v: TextFieldValue, prefix: String): TextFieldValue {
    val t = v.text
    val pos = v.selection.start
    val lineStart = if (pos == 0) 0 else t.lastIndexOf('\n', pos - 1) + 1
    val rest = t.substring(lineStart)
    val existing = (LIST_PREFIXES + "# ").firstOrNull { rest.startsWith(it) }
    val removeLen = existing?.length ?: 0
    val add = if (existing == prefix) "" else prefix
    val newText = t.substring(0, lineStart) + add + t.substring(lineStart + removeLen)
    val newPos = (pos + add.length - removeLen).coerceAtLeast(lineStart)
    return TextFieldValue(newText, TextRange(newPos))
}

/** Переключить галочку в строке номер [index]. */
fun toggleCheck(body: String, index: Int): String {
    val lines = body.split("\n").toMutableList()
    if (index !in lines.indices) return body
    val l = lines[index]
    lines[index] = when {
        l.startsWith(BOX_OFF) -> BOX_ON + l.removePrefix(BOX_OFF)
        l.startsWith(BOX_ON) -> BOX_OFF + l.removePrefix(BOX_ON)
        else -> l
    }
    return lines.joinToString("\n")
}

/** Текст без значков форматирования (для предпросмотра и копирования). */
fun plainText(s: String): String =
    s.split("\n").joinToString("\n") { it.removePrefix("# ") }.replace("**", "").replace("*", "")

/** Строка с жирным и курсивом. */
fun renderInline(line: String): AnnotatedString = buildAnnotatedString {
    var bold = false
    var ital = false
    val buf = StringBuilder()
    fun flush() {
        if (buf.isEmpty()) return
        withStyle(SpanStyle(fontWeight = if (bold) FontWeight.Bold else null, fontStyle = if (ital) FontStyle.Italic else null)) {
            append(buf.toString())
        }
        buf.clear()
    }
    var i = 0
    while (i < line.length) {
        if (line.startsWith("**", i)) { flush(); bold = !bold; i += 2 }
        else if (line[i] == '*') { flush(); ital = !ital; i += 1 }
        else { buf.append(line[i]); i += 1 }
    }
    flush()
}

/** Режим чтения: оформленный текст, галочки нажимаются. */
@Composable
fun NoteView(
    n: NoteEntity, folderName: String?, media: List<app.planner.data.MediaEntity>, onOpenMedia: (app.planner.data.MediaEntity) -> Unit,
    onBack: () -> Unit, onEdit: () -> Unit, onCopy: () -> Unit, onExport: () -> Unit, onToggleLine: (Int) -> Unit
) {
    val c = LocalPanel.current
    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(n.title.ifBlank { "Заметка" }, onBack, null)
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onEdit,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = androidx.compose.ui.graphics.Color.White)
            ) { Text("Изменить") }
            OutlinedButton(onClick = onCopy) { Text("Копировать", color = c.accent) }
            OutlinedButton(onClick = onExport) { Text("Экспорт", color = c.accent) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (folderName != null) Text("Папка: $folderName", color = c.text.copy(alpha = .6f), fontSize = 12.sp)
            // Крупные превью фото и видео
            media.forEach { m ->
                MediaThumb(m, Modifier.fillMaxWidth().padding(bottom = 6.dp), square = false, onClick = { onOpenMedia(m) })
            }
            n.body.split("\n").forEachIndexed { i, line ->
                when {
                    line.startsWith(BOX_OFF) || line.startsWith(BOX_ON) -> {
                        val done = line.startsWith(BOX_ON)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                done, { onToggleLine(i) },
                                colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.text.copy(alpha = .6f))
                            )
                            Text(
                                renderInline(line.substring(2)), color = c.text.copy(alpha = if (done) .55f else 1f),
                                textDecoration = if (done) TextDecoration.LineThrough else null, fontSize = 16.sp
                            )
                        }
                    }
                    line.startsWith(BULLET) -> Text(
                        buildAnnotatedString { append("•  "); append(renderInline(line.substring(2))) },
                        color = c.text, fontSize = 16.sp
                    )
                    line.startsWith("# ") -> Text(
                        renderInline(line.substring(2)), color = c.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    else -> Text(renderInline(line), color = c.text, fontSize = 16.sp)
                }
            }
        }
    }
}
