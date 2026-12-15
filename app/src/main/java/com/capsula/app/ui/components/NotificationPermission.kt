package com.capsula.app.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.capsula.app.notifications.CapsulaNotifications

// Состояние разрешения на уведомления для UI.
class NotificationPermissionState(
    // Можно ли сейчас показывать уведомления (разрешение есть и уведомления не выключены в настройках).
    val canNotify: Boolean,
    // Пользователь отказал в системном диалоге: дальше помочь могут только настройки телефона.
    val wasDenied: Boolean,
    val request: () -> Unit,
)

/**
 * Разрешение POST_NOTIFICATIONS (Android 13+).
 * - Первый раз показываем системный диалог.
 * - Если пользователь отказал, системный диалог больше не появится, поэтому открываем настройки уведомлений приложения.
 * - Состояние проверяется заново при каждом возвращении на экран (пользователь мог включить уведомления в настройках).
 */
@Composable
fun rememberNotificationPermissionState(): NotificationPermissionState {
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(CapsulaNotifications.canPostNotifications(context)) }
    var wasDenied by rememberSaveable { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        canNotify = CapsulaNotifications.canPostNotifications(context)
        onPauseOrDispose { }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        wasDenied = !granted
        canNotify = CapsulaNotifications.canPostNotifications(context)
    }

    return NotificationPermissionState(canNotify = canNotify, wasDenied = wasDenied) {
        if (needsRuntimePermission(context) && !wasDenied) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings(context)
        }
    }
}

private fun needsRuntimePermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

// Карточка на экране Vault: объясняет, зачем нужны уведомления, и просит разрешение.
@Composable
fun NotificationPermissionCard(
    wasDenied: Boolean,
    onAllow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Notifications, contentDescription = null)
                Text("Know when a capsule is ready", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = if (wasDenied) {
                    "Notifications are turned off. You can turn them on in the phone settings."
                } else {
                    "Capsula sends one notification at the moment a sealed letter can be opened."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Not now") }
                TextButton(onClick = onAllow) { Text(if (wasDenied) "Open settings" else "Allow") }
            }
        }
    }
}
