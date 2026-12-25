package com.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.app.presentation.push.NotificationPermissionBridge

class MainActivity : ComponentActivity() {

    // Registered once at Activity creation (not Composable-scoped) so the POST_NOTIFICATIONS
    // request can be triggered from ProfileEditViewModel.setPushNotificationsEnabled - a plain
    // ViewModel method, called as a bare (Boolean) -> Unit reference from the same
    // SettingToggleRow pattern as the other two profile toggles - not from a Composable event
    // handler. See NotificationPermissionBridge.
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> NotificationPermissionBridge.onResult(granted) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationPermissionBridge.launcher = {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            App()
        }
    }
}
