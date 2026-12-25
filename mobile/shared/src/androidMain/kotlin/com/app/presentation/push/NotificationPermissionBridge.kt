package com.app.presentation.push

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Bridges the `POST_NOTIFICATIONS` (Android 13+) runtime permission request into a plain suspend
 * function, so it can be triggered from a ViewModel method (`ProfileEditViewModel.
 * setPushNotificationsEnabled`, called as a bare `(Boolean) -> Unit` reference from the same
 * SettingToggleRow pattern as the other two toggles) rather than only from a Composable event
 * handler. `MainActivity` registers the actual `ActivityResultLauncher` once at creation (the
 * standard `ActivityResultContracts.RequestPermission()` API, same contract `ImagePicker.
 * android.kt` already uses for CAMERA) and stores a trigger function here; this object resumes
 * the pending suspend call when the result comes back.
 */
object NotificationPermissionBridge {

    var launcher: (() -> Unit)? = null

    private var pendingContinuation: CancellableContinuation<Boolean>? = null

    suspend fun request(context: Context): Boolean {
        // No runtime permission concept below Android 13 - notifications are granted by default.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true
        }
        val alreadyGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (alreadyGranted) {
            return true
        }
        val launch = launcher ?: return false
        return suspendCancellableCoroutine { continuation ->
            pendingContinuation = continuation
            launch()
        }
    }

    /** Called by MainActivity's ActivityResultLauncher callback once the user responds. */
    fun onResult(granted: Boolean) {
        pendingContinuation?.resume(granted)
        pendingContinuation = null
    }
}
