package app.planner.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.planner.notify.Scheduler

/**
 * Подсказки про разрешения. Показываются только пока разрешения нет,
 * и пропадают сами, когда человек вернулся из настроек с включённым разрешением.
 */
@Composable
fun PermissionBanner() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    val notifOk = remember(tick) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val exactOk = remember(tick) { Scheduler.canExact(ctx) }
    // Если окно запроса отказали (или Android его больше не показывает) — открываем настройки уведомлений приложения
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        tick++
        if (!granted) {
            ctx.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            )
        }
    }

    if (!notifOk) {
        Banner("Без разрешения уведомления не появятся.", "Разрешить") {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    if (!exactOk) {
        Banner("Чтобы сигналы приходили вовремя, разреши «Будильники и напоминания». Без этого они могут опаздывать.", "Открыть настройки") {
            ctx.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
            )
        }
    }
}

@Composable
private fun Banner(text: String, button: String, onClick: () -> Unit) {
    val c = LocalPanel.current
    Surface(
        Modifier.fillMaxWidth().padding(12.dp, 4.dp),
        color = c.surface, shape = RoundedCornerShape(14.dp)
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, color = c.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClick) { Text(button, color = c.accent) }
        }
    }
}
