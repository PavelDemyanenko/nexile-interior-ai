package com.app.utils

data class CompressedImage(
    val bytes: ByteArray,
    val contentType: String,
    val width: Int,
    val height: Int,
)

interface ImageCompressor {
    fun compress(bytes: ByteArray, contentType: String?, maxDimension: Int = 2048, quality: Int = 85): CompressedImage
}

expect fun createImageCompressor(): ImageCompressor
