package com.app.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import java.io.File
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
actual fun rememberImageDownloader(
    onResult: (success: Boolean) -> Unit,
): ImageDownloaderActions {
    val client: HttpClient = koinInject()
    val scope = rememberCoroutineScope()

    return ImageDownloaderActions(
        downloadImage = { url, filename ->
            scope.launch {
                val success = try {
                    val bytes = client.get(url).body<ByteArray>()
                    val downloadsDir = File(System.getProperty("user.home"), "Downloads")
                    downloadsDir.mkdirs()
                    File(downloadsDir, filename).writeBytes(bytes)
                    true
                } catch (e: Throwable) {
                    false
                }
                onResult(success)
            }
        }
    )
}
