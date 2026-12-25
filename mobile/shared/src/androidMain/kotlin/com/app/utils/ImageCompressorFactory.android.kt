package com.app.utils

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.io.ByteArrayOutputStream

actual fun createImageCompressor(): ImageCompressor = AndroidImageCompressor()

private class AndroidImageCompressor : ImageCompressor {
    override fun compress(
        bytes: ByteArray,
        contentType: String?,
        maxDimension: Int,
        quality: Int,
    ): CompressedImage {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        val (w, h) = scaleDimensions(opts.outWidth, opts.outHeight, maxDimension)
        val sampleSize = calculateSampleSize(opts.outWidth, opts.outHeight, w, h)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            ?: return CompressedImage(bytes, contentType ?: "image/jpeg", 0, 0)
        val scaled = if (bitmap.width != w || bitmap.height != h) {
            val matrix = Matrix().apply { setScale(w.toFloat() / bitmap.width, h.toFloat() / bitmap.height) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } else bitmap
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled != bitmap) bitmap.recycle()
        return CompressedImage(out.toByteArray(), "image/jpeg", w, h)
    }

    private fun scaleDimensions(w: Int, h: Int, max: Int): Pair<Int, Int> {
        if (w <= max && h <= max) return w to h
        val ratio = max.toFloat() / maxOf(w, h)
        return (w * ratio).toInt() to (h * ratio).toInt()
    }

    private fun calculateSampleSize(srcW: Int, srcH: Int, dstW: Int, dstH: Int): Int {
        var sample = 1
        while (srcW / (sample * 2) >= dstW && srcH / (sample * 2) >= dstH) sample *= 2
        return sample
    }
}
