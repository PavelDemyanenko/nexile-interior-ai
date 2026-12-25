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
import platform.Photos.PHAssetChangeRequest
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIImage
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@Composable
actual fun rememberImageDownloader(
    onResult: (success: Boolean) -> Unit,
): ImageDownloaderActions {
    val client: HttpClient = koinInject()
    val scope = rememberCoroutineScope()

    return ImageDownloaderActions(
        downloadImage = { url, _ ->
            scope.launch {
                val bytes = try {
                    client.get(url).body<ByteArray>()
                } catch (e: Throwable) {
                    null
                }
                if (bytes == null) {
                    onResult(false)
                } else {
                    saveToPhotoLibrary(bytes, onResult)
                }
            }
        }
    )
}

private fun saveToPhotoLibrary(bytes: ByteArray, onResult: (Boolean) -> Unit) {
    PHPhotoLibrary.requestAuthorization { status ->
        if (status != PHAuthorizationStatusAuthorized && status != PHAuthorizationStatusLimited) {
            dispatch_async(dispatch_get_main_queue()) { onResult(false) }
            return@requestAuthorization
        }
        val image = UIImage.imageWithData(bytes.toNSData())
        if (image == null) {
            dispatch_async(dispatch_get_main_queue()) { onResult(false) }
            return@requestAuthorization
        }
        PHPhotoLibrary.sharedPhotoLibrary().performChanges(
            {
                PHAssetChangeRequest.creationRequestForAssetFromImage(image)
            },
            completionHandler = { success, _ ->
                dispatch_async(dispatch_get_main_queue()) { onResult(success) }
            }
        )
    }
}

private fun ByteArray.toNSData(): NSData = usePinned {
    NSData.create(bytes = it.addressOf(0), length = this.size.toULong())
}
