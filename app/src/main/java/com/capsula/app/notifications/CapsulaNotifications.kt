package com.capsula.app.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.capsula.app.MainActivity
import com.capsula.app.R

/**
 * Уведомления приложения. Два канала, пользователь может выключить каждый отдельно в настройках:
 * - «Capsule reminders» — капсула готова к открытию (высокая важность);
 * - «Cloud backup» — капсулы восстановлены из облака (низкая важность).
 *
 * Начиная с Android 13 нужно разрешение POST_NOTIFICATIONS. Его запрашивает экран Vault;
 * здесь перед показом просто проверяем, что разрешение есть.
 */
object CapsulaNotifications {

    private const val CHANNEL_REMINDERS = "capsule_reminders"
    private const val CHANNEL_BACKUP = "cloud_backup"
    private const val RESTORED_NOTIFICATION_ID = -1

    const val EXTRA_CAPSULE_ID = "capsule_id"

    // Вызывается при старте приложения. Повторное создание канала ничего не меняет, это безопасно.
    // minSdk = 26, поэтому каналы (Android 8+) есть всегда.
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDERS, "Capsule reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Tells you when a sealed capsule can be opened"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_BACKUP, "Cloud backup", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Tells you when capsules are restored from your account"
            },
        )
    }

    fun canPostNotifications(context: Context): Boolean {
        val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return permissionGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showCapsuleReady(context: Context, capsuleId: Long, title: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("A capsule is ready to open ✉️")
            .setContentText("“$title” has waited long enough. Break the seal!")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent(context, capsuleId))
            .setAutoCancel(true)
            .build()
        // id уведомления = id капсулы: у каждой капсулы своё уведомление.
        notify(context, capsuleId.toInt(), notification)
    }

    fun showCapsulesRestored(context: Context, count: Int) {
        val text = if (count == 1) "1 capsule was restored from your account" else "$count capsules were restored from your account"
        val notification = NotificationCompat.Builder(context, CHANNEL_BACKUP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Cloud backup")
            .setContentText(text)
            .setContentIntent(openAppIntent(context, capsuleId = null))
            .setAutoCancel(true)
            .build()
        notify(context, RESTORED_NOTIFICATION_ID, notification)
    }

    private fun notify(context: Context, id: Int, notification: Notification) {
        // Без разрешения уведомление не покажется; не падаем, просто пропускаем.
        if (!canPostNotifications(context)) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Разрешение отозвали между проверкой и показом.
        }
    }

    // Нажатие на уведомление открывает приложение (и капсулу, если передан её id).
    private fun openAppIntent(context: Context, capsuleId: Long?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            capsuleId?.let { putExtra(EXTRA_CAPSULE_ID, it) }
        }
        return PendingIntent.getActivity(
            context,
            capsuleId?.toInt() ?: 0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
