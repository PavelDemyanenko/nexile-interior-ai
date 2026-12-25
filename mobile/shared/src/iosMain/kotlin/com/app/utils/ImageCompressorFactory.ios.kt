@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.app.utils

import kotlinx.cinterop.*
import platform.Foundation.NSData
import platform.Foundation.NSMutableData
import platform.posix.memcpy
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext

actual fun createImageCompressor(): ImageCompressor = IosImageCompressor()

private class IosImageCompressor : ImageCompressor {
    override fun compress(
        bytes: ByteArray,
        contentType: String?,
        maxDimension: Int,
        quality: Int,
    ): CompressedImage {
        val nsData = bytes.toNSData()
        val image = UIImage.imageWithData(nsData)
            ?: return CompressedImage(bytes, contentType ?: "image/jpeg", 0, 0)
        val (origW, origH) = image.size.useContents { width.toInt() to height.toInt() }
        val (w, h) = scaleDimensions(origW, origH, maxDimension)
        val scaled = if (w == origW && h == origH) {
            image
        } else {
            UIGraphicsBeginImageContextWithOptions(platform.CoreGraphics.CGSizeMake(w.toDouble(), h.toDouble()), true, 1.0)
            image.drawInRect(platform.CoreGraphics.CGRectMake(0.0, 0.0, w.toDouble(), h.toDouble()))
            val result = UIGraphicsGetImageFromCurrentImageContext()
            UIGraphicsEndImageContext()
            result ?: image
        }
        val jpegData = UIImageJPEGRepresentation(scaled, (quality / 100.0))
            ?: return CompressedImage(bytes, contentType ?: "image/jpeg", 0, 0)
        return CompressedImage(jpegData.toByteArray(), "image/jpeg", w, h)
    }

    private fun scaleDimensions(w: Int, h: Int, max: Int): Pair<Int, Int> {
        if (w <= max && h <= max) return w to h
        val ratio = max.toFloat() / maxOf(w, h)
        return (w * ratio).toInt() to (h * ratio).toInt()
    }

    private fun ByteArray.toNSData(): NSData {
        val arr = this
        return memScoped {
            val srcPtr = arr.toCValues().getPointer(this)
            val md = NSMutableData()
            val destPtr = md.mutableBytes as? CPointer<ByteVar>
            if (destPtr != null) {
                memcpy(destPtr, srcPtr, arr.size.toULong())
            }
            md as NSData
        }
    }

    private fun NSData.toByteArray(): ByteArray {
        val length = this.length.toInt()
        val ptr = this.bytes as? CPointer<ByteVar>
        return ptr?.readBytes(length) ?: ByteArray(0)
    }
}
