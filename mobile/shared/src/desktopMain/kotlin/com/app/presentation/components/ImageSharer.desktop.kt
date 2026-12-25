package com.app.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import java.awt.Desktop
import java.io.File
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
actual fun rememberImageSharer(
    onResult: (success: Boolean) -> Unit,
): ImageSharerActions {
    val client: HttpClient = koinInject()
    val scope = rememberCoroutineScope()

    return ImageSharerActions(
        share = { url, _ ->
            scope.launch {
                val success = try {
                    val bytes = client.get(url).body<ByteArray>()
                    val file = File.createTempFile("interior_ai_", ".jpg")
                    file.writeBytes(bytes)
                    file.deleteOnExit()
                    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                        Desktop.getDesktop().open(file)
                        true
                    } else {
                        false
                    }
                } catch (e: Throwable) {
                    false
                }
                onResult(success)
            }
        }
    )
}
