package com.app.utils

import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

actual fun createImageCompressor(): ImageCompressor = DesktopImageCompressor()

private class DesktopImageCompressor : ImageCompressor {
    override fun compress(
        bytes: ByteArray,
        contentType: String?,
        maxDimension: Int,
        quality: Int,
    ): CompressedImage {
        val img = ImageIO.read(ByteArrayInputStream(bytes))
            ?: return CompressedImage(bytes, contentType ?: "image/jpeg", 0, 0)
        val (w, h) = scaleDimensions(img.width, img.height, maxDimension)
        val scaled = if (w == img.width && h == img.height) img else resize(img, w, h)
        val out = ByteArrayOutputStream()
        val writers = ImageIO.getImageWritersByMIMEType("image/jpeg")
        val writer = if (writers.hasNext()) writers.next() else null
        if (writer != null) {
            val writeParam = writer.defaultWriteParam
            writeParam.compressionMode = javax.imageio.ImageWriteParam.MODE_EXPLICIT
            writeParam.compressionQuality = quality / 100f
            val stream = javax.imageio.stream.MemoryCacheImageOutputStream(out)
            writer.output = stream
            writer.write(null, javax.imageio.IIOImage(scaled, null, null), writeParam)
            writer.dispose()
            stream.close()
        } else {
            ImageIO.write(scaled, "jpg", out)
        }
        return CompressedImage(out.toByteArray(), "image/jpeg", w, h)
    }

    private fun scaleDimensions(w: Int, h: Int, max: Int): Pair<Int, Int> {
        if (w <= max && h <= max) return w to h
        val ratio = max.toFloat() / maxOf(w, h)
        return (w * ratio).toInt() to (h * ratio).toInt()
    }

    private fun resize(src: BufferedImage, w: Int, h: Int): BufferedImage {
        val dst = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = dst.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(src, 0, 0, w, h, null)
        g.dispose()
        return dst
    }
}
