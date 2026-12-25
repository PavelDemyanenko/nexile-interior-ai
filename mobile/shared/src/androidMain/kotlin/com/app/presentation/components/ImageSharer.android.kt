package com.app.presentation.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
actual fun rememberImageSharer(
    onResult: (success: Boolean) -> Unit,
): ImageSharerActions {
    val context = LocalContext.current
    val client: HttpClient = koinInject()
    val scope = rememberCoroutineScope()

    return ImageSharerActions(
        share = { url, text ->
            scope.launch {
                val uri = withContext(Dispatchers.IO) {
                    try {
                        val bytes = client.get(url).body<ByteArray>()
                        val shareDir = File(context.cacheDir, "shared_images").apply { mkdirs() }
                        val file = File(shareDir, "interior_ai_${System.currentTimeMillis()}.jpg")
                        file.writeBytes(bytes)
                        androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                    } catch (e: Throwable) {
                        null
                    }
                }
                if (uri == null) {
                    Toast.makeText(context, "Не удалось подготовить изображение для отправки", Toast.LENGTH_LONG).show()
                    onResult(false)
                    return@launch
                }
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, text)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(sendIntent, "Поделиться дизайном").apply {
                    if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(chooser) }
                    .onSuccess { onResult(true) }
                    .onFailure {
                        Toast.makeText(context, "Нет приложений для отправки", Toast.LENGTH_LONG).show()
                        onResult(false)
                    }
            }
        }
    )
}
