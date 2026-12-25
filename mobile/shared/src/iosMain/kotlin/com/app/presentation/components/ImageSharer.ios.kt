@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.app.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImage

@Composable
actual fun rememberImageSharer(
    onResult: (success: Boolean) -> Unit,
): ImageSharerActions {
    val client: HttpClient = koinInject()
    val scope = rememberCoroutineScope()

    return ImageSharerActions(
        share = { url, text ->
            scope.launch {
                val bytes = try {
                    client.get(url).body<ByteArray>()
                } catch (e: Throwable) {
                    null
                }
                val image = bytes?.let { UIImage.imageWithData(it.toNSData()) }
                val rootViewController = UIApplication.sharedApplication.keyWindow?.rootViewController
                if (image == null || rootViewController == null) {
                    onResult(false)
                    return@launch
                }
                val activityController = UIActivityViewController(
                    activityItems = listOf(image, text),
                    applicationActivities = null,
                )
                rootViewController.presentViewController(activityController, animated = true, completion = null)
                onResult(true)
            }
        }
    )
}

private fun ByteArray.toNSData(): NSData = usePinned {
    NSData.create(bytes = it.addressOf(0), length = this.size.toULong())
}
