package com.app.presentation.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream

@Composable
actual fun rememberImagePicker(onPicked: (PickedImage) -> Unit): ImagePickerActions {
    val context = LocalContext.current
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraLaunch by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val (bytes, contentType) = readUri(context, uri)
            onPicked(PickedImage(uri.toString(), bytes, contentType))
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && cameraUri != null) {
            val uri = cameraUri!!
            val (bytes, contentType) = readUri(context, uri)
            onPicked(PickedImage(uri.toString(), bytes, contentType))
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingCameraLaunch) {
            val photoFile = java.io.File.createTempFile("photo_", ".jpg", context.cacheDir)
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            cameraUri = uri
            cameraLauncher.launch(uri)
        }
        pendingCameraLaunch = false
    }

    return remember(galleryLauncher, cameraLauncher, cameraPermissionLauncher) {
        ImagePickerActions(
            pickFromGallery = {
                galleryLauncher.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                )
            },
            takePhoto = {
                val hasCameraPermission = context.checkSelfPermission(Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (hasCameraPermission) {
                    val photoFile = java.io.File.createTempFile("photo_", ".jpg", context.cacheDir)
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        photoFile
                    )
                    cameraUri = uri
                    cameraLauncher.launch(uri)
                } else {
                    pendingCameraLaunch = true
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
        )
    }
}

private fun readUri(context: Context, uri: Uri): Pair<ByteArray, String> {
    val contentType = context.contentResolver.getType(uri) ?: "image/jpeg"
    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
        val buffer = ByteArrayOutputStream()
        stream.copyTo(buffer)
        buffer.toByteArray()
    } ?: ByteArray(0)
    return bytes to contentType
}
