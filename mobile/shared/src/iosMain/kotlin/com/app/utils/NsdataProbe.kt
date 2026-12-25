package com.app.utils

import platform.Foundation.NSData
import platform.Foundation.NSMutableData
import kotlinx.cinterop.*

@OptIn(ExperimentalForeignApi::class)
fun probeNSData() {
    val d = NSData()
    val len = d.length.toInt()
    val b = d.bytes
    val bTyped = d.bytes as? CPointer<ByteVar>
    val readArr = bTyped?.readBytes(len)
    val md = NSMutableData()
    val mb = md.mutableBytes
    val mbTyped = mb as? CPointer<ByteVar>
    val arr = byteArrayOf(1, 2, 3)
    if (mbTyped != null) mbTyped.writeBytes(arr)
    memScoped {
        val cArr = allocArray<ByteVar>(10)
        d.getBytes(cArr, len.toULong())
        val ba = cArr.readBytes(len)
    }
}
