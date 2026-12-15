package com.capsula.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.capsula.app.notifications.CapsulaNotifications
import com.capsula.app.ui.CapsulaApp
import com.capsula.app.ui.theme.CapsulaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Если приложение открыто нажатием на уведомление «капсула готова», сразу показываем эту капсулу.
        // Только при первом создании: после поворота экрана навигация восстановится сама.
        val capsuleFromNotification = if (savedInstanceState == null) {
            intent.getLongExtra(CapsulaNotifications.EXTRA_CAPSULE_ID, -1L).takeIf { it != -1L }
        } else {
            null
        }
        setContent {
            CapsulaTheme {
                CapsulaApp(openCapsuleId = capsuleFromNotification)
            }
        }
    }
}
