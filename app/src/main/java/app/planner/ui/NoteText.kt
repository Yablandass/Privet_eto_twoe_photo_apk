package app.planner.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.planner.data.MediaEntity
import app.planner.data.NoteEntity
import app.planner.logic.Rich
import app.planner.logic.Span

/*
 * Текст заметки хранится чистым, без значков, а форматирование лежит отдельно (logic/Rich.kt).
 * Списки и чек-листы — обычные символы в начале строки: «• », «☐ », «☑ ».
 */

const val BULLET = "• "
const val BOX_OFF = "☐ "
const val BOX_ON = "☑ "
private val LIST_PREFIXES = listOf(BULLET, BOX_OFF, BOX_ON)
private val HEADING_SIZE = 22.sp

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

/** Поставить [prefix] в начало текущей строки; такой же значок убирается, другой заменяется. */
fun toggleLinePrefix(v: TextFieldValue, prefix: String): TextFieldValue {
    val t = v.text
    val pos = v.selection.start
    val lineStart = if (pos == 0) 0 else t.lastIndexOf('\n', pos - 1) + 1
    val rest = t.substring(lineStart)
    val existing = LIST_PREFIXES.firstOrNull { rest.startsWith(it) }
    val removeLen = existing?.length ?: 0
    val add = if (existing == prefix) "" else prefix
    val newText = t.substring(0, lineStart) + add + t.substring(lineStart + removeLen)
    val newPos = (pos + add.length - removeLen).coerceAtLeast(lineStart)
    return TextFieldValue(newText, TextRange(newPos))
}

/** Границы строки, в которой стоит курсор: [начало, конец). */
fun currentLine(text: String, pos: Int): Pair<Int, Int> {
    val p = pos.coerceIn(0, text.length)
    val start = if (p == 0) 0 else text.lastIndexOf('\n', p - 1) + 1
    val nl = text.indexOf('\n', p)
    return start to (if (nl < 0) text.length else nl)
}

/** Переключить галочку в строке номер [index]. Символы одинаковой длины, поэтому форматирование не сдвигается. */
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

/** Текст с оформлением для показа на экране. */
fun richAnnotated(text: String, spans: List<Span>): AnnotatedString = buildAnnotatedString {
    append(text)
    for (s in spans) {
        val a = s.start.coerceIn(0, text.length)
        val b = s.end.coerceIn(0, text.length)
        if (a >= b) continue
        when (s.type) {
            'b' -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), a, b)
            'i' -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), a, b)
            'u' -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), a, b)
            's' -> addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), a, b)
            'h' -> addStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, fontSize = HEADING_SIZE), a, b)
        }
    }
}

/** Показывает жирный, курсив и заголовки прямо в поле ввода: длина текста не меняется, поэтому курсор не «прыгает». */
class RichTransformation(private val spans: List<Span>) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(richAnnotated(text.text, spans), OffsetMapping.Identity)
}

/**
 * Скопировать в буфер обмена с форматированием. Кладутся сразу два вида: текст со стилями (Spanned)
 * и HTML. Приложение, куда вставляют (например, Telegram), берёт то, что умеет читать.
 * Заголовок заметки идёт сверху жирным, а заголовки внутри текста тоже становятся жирными.
 */
fun copyRich(ctx: Context, title: String, body: String, spans: List<Span>) {
    val head = title.trim()
    val prefix = if (head.isEmpty()) "" else head + "\n\n"
    val text = prefix + body
    val all = ArrayList<Span>()
    if (head.isNotEmpty()) all.add(Span('b', 0, head.length))
    for (s in spans) all.add(Span(s.type, s.start + prefix.length, s.end + prefix.length))
    val sp = SpannableStringBuilder(text)
    for (s in all) {
        val a = s.start.coerceIn(0, text.length)
        val b = s.end.coerceIn(0, text.length)
        if (a >= b) continue
        val what: Any? = when (s.type) {
            'b', 'h' -> StyleSpan(Typeface.BOLD)
            'i' -> StyleSpan(Typeface.ITALIC)
            'u' -> UnderlineSpan()
            's' -> StrikethroughSpan()
            else -> null
        }
        if (what != null) sp.setSpan(what, a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    val html = Rich.htmlForClipboard(text, all)
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newHtmlText("Заметка", sp, html))
}

/** Режим чтения: оформленный текст, галочки нажимаются. */
@Composable
fun NoteView(
    n: NoteEntity, folderName: String?, media: List<MediaEntity>, onOpenMedia: (MediaEntity) -> Unit,
    onBack: () -> Unit, onEdit: () -> Unit, onCopy: () -> Unit, onExport: () -> Unit, onToggleLine: (Int) -> Unit
) {
    val c = LocalPanel.current
    val rich = remember(n.body, n.spans) { richAnnotated(n.body, Rich.parse(n.spans)) }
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
            var off = 0
            n.body.split("\n").forEachIndexed { i, line ->
                val ls = off
                off += line.length + 1
                val le = ls + line.length
                when {
                    line.isEmpty() -> Spacer(Modifier.height(10.dp))
                    line.startsWith(BOX_OFF) || line.startsWith(BOX_ON) -> {
                        val done = line.startsWith(BOX_ON)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                done, { onToggleLine(i) },
                                colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.text.copy(alpha = .6f))
                            )
                            Text(
                                rich.subSequence(ls + 2, le), color = c.text.copy(alpha = if (done) .55f else 1f),
                                textDecoration = if (done) TextDecoration.LineThrough else null, fontSize = 16.sp
                            )
                        }
                    }
                    line.startsWith(BULLET) -> Text(
                        buildAnnotatedString { append("•  "); append(rich.subSequence(ls + 2, le)) },
                        color = c.text, fontSize = 16.sp
                    )
                    else -> Text(rich.subSequence(ls, le), color = c.text, fontSize = 16.sp)
                }
            }
        }
    }
}
