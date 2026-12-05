package com.vishruth.linq.debug

import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/** Minimal PNG writer (8-bit RGB, uncompressed deflate). Used to generate debug sample images in code. */
object PngEncoder {
    private val signature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private const val MAX_STORED_BLOCK = 65_535
    private const val ADLER_MOD = 65_521
    private val crcTable = IntArray(256) { n ->
        var c = n
        repeat(8) { c = if (c and 1 != 0) 0xEDB88320.toInt() xor (c ushr 1) else c ushr 1 }
        c
    }

    /** [rgb] returns 0xRRGGBB for pixel (x, y). */
    fun encodeRgb(width: Int, height: Int, rgb: (x: Int, y: Int) -> Int): ByteArray {
        require(width > 0 && height > 0) { "Image size must be positive" }
        val out = Buffer()
        out.write(signature)
        writeChunk(out, "IHDR", header(width, height))
        writeChunk(out, "IDAT", zlibStored(rawScanlines(width, height, rgb)))
        writeChunk(out, "IEND", ByteArray(0))
        return out.readByteArray()
    }

    private fun header(width: Int, height: Int): ByteArray = Buffer().apply {
        writeInt(width)
        writeInt(height)
        writeByte(8)
        writeByte(2)
        writeByte(0)
        writeByte(0)
        writeByte(0)
    }.readByteArray()

    private fun rawScanlines(width: Int, height: Int, rgb: (Int, Int) -> Int): ByteArray {
        val raw = ByteArray(height * (1 + width * 3))
        var i = 0
        for (y in 0 until height) {
            raw[i++] = 0
            for (x in 0 until width) {
                val c = rgb(x, y)
                raw[i++] = (c shr 16).toByte()
                raw[i++] = (c shr 8).toByte()
                raw[i++] = c.toByte()
            }
        }
        return raw
    }

    private fun zlibStored(data: ByteArray): ByteArray {
        val out = Buffer()
        out.writeByte(0x78)
        out.writeByte(0x01)
        var offset = 0
        do {
            val length = minOf(MAX_STORED_BLOCK, data.size - offset)
            val isLast = offset + length >= data.size
            out.writeByte(if (isLast) 1 else 0)
            out.writeShortLe(length)
            out.writeShortLe(length.inv() and 0xFFFF)
            out.write(data, offset, offset + length)
            offset += length
        } while (!isLast)
        out.writeInt(adler32(data))
        return out.readByteArray()
    }

    private fun Buffer.writeShortLe(value: Int) {
        writeByte(value.toByte())
        writeByte((value shr 8).toByte())
    }

    private fun adler32(data: ByteArray): Int {
        var a = 1
        var b = 0
        for (byte in data) {
            a = (a + (byte.toInt() and 0xFF)) % ADLER_MOD
            b = (b + a) % ADLER_MOD
        }
        return (b shl 16) or a
    }

    private fun writeChunk(out: Buffer, type: String, data: ByteArray) {
        val typed = type.encodeToByteArray() + data
        out.writeInt(data.size)
        out.write(typed)
        out.writeInt(crc32(typed))
    }

    private fun crc32(bytes: ByteArray): Int {
        var c = -1
        for (byte in bytes) c = crcTable[(c xor byte.toInt()) and 0xFF] xor (c ushr 8)
        return c.inv()
    }
}
