package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.planner.logic.Calc

private val KEYS = listOf(
    listOf("C", "(", ")", "÷"),
    listOf("7", "8", "9", "×"),
    listOf("4", "5", "6", "−"),
    listOf("1", "2", "3", "+"),
    listOf("0", ",", "%", "⌫"),
)

/** Калькулятор. Работает без интернета, ничего не пишет на диск. */
@Composable
fun CalcScreen(onBack: () -> Unit, onHome: () -> Unit) {
    val c = LocalPanel.current
    // rememberSaveable: выражение не пропадёт при повороте экрана или уходе в другой раздел
    var expr by rememberSaveable { mutableStateOf("") }
    val result = remember(expr) { Calc.eval(expr)?.let { Calc.format(it) } }

    fun press(k: String) {
        expr = when (k) {
            "C" -> ""
            "⌫" -> expr.dropLast(1)
            else -> expr + k
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Калькулятор", onBack, onHome)
        Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Bottom) {
            Text(expr.ifEmpty { "0" }, color = c.text, fontSize = 36.sp, fontWeight = FontWeight.Bold, maxLines = 3)
            Text(
                if (expr.isNotEmpty() && result != null && result != expr) "= $result" else " ",
                color = c.accent, fontSize = 24.sp, fontWeight = FontWeight.SemiBold
            )
        }
        Column(Modifier.padding(12.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            KEYS.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        val op = k in listOf("÷", "×", "−", "+")
                        Button(
                            onClick = { press(k) },
                            modifier = Modifier.weight(1f).height(60.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (op) c.accent else c.tileBottom,
                                contentColor = if (op) Color.White else c.ink
                            )
                        ) { Text(k, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            Button(
                onClick = { if (result != null) expr = result },
                modifier = Modifier.fillMaxWidth().height(60.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text("=", fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        }
    }
}
