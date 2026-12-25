package com.app.presentation.components

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
actual fun rememberImageDownloader(
    onResult: (success: Boolean) -> Unit,
): ImageDownloaderActions {
    val context = LocalContext.current
    val client: HttpClient = koinInject()
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<String, String>?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val request = pending
        pending = null
        if (granted && request != null) {
            scope.launch { downloadAndSave(context, client, request.first, request.second, onResult) }
        } else if (!granted) {
            onResult(false)
        }
    }

    return remember(context, client, scope, permissionLauncher) {
        ImageDownloaderActions(
            downloadImage = { url, filename ->
                val needsLegacyPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                    context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
                if (needsLegacyPermission) {
                    pending = url to filename
                    permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    scope.launch { downloadAndSave(context, client, url, filename, onResult) }
                }
            }
        )
    }
}

private suspend fun downloadAndSave(
    context: Context,
    client: HttpClient,
    url: String,
    filename: String,
    onResult: (Boolean) -> Unit,
) {
    val success = withContext(Dispatchers.IO) {
        try {
            val bytes = client.get(url).body<ByteArray>()
            saveImageToMediaStore(context, bytes, filename)
        } catch (e: Throwable) {
            false
        }
    }
    Toast.makeText(
        context,
        if (success) "Сохранено в Фото → альбом \"Interior AI\"" else "Не удалось скачать изображение",
        Toast.LENGTH_LONG,
    ).show()
    onResult(success)
}

private fun saveImageToMediaStore(context: Context, bytes: ByteArray, filename: String): Boolean {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Interior AI")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    val written = resolver.openOutputStream(uri)?.use { it.write(bytes) }
    if (written == null) {
        resolver.delete(uri, null, null)
        return false
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }
    return true
}
