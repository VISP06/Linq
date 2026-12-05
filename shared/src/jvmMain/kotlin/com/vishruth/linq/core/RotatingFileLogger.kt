package com.vishruth.linq.core

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Desktop log file: `linq.log` in [dir], rolled to `linq.1.log` ... `linq.<maxFiles-1>.log` when it would pass
 * [maxBytes], so at most [maxFiles] files of about [maxBytes] each exist. Each line is one event with a timestamp.
 *
 * Callers already log only ids, types, sizes and states (see [Logger]). As a second line of defence a throwable is
 * written as its class and stack frames only, never its message (messages can quote request bodies), and
 * line breaks in messages are flattened so one event is always one line. Writing never throws: if the folder is
 * not writable the line is dropped.
 */
class RotatingFileLogger(
    private val dir: File,
    private val clock: Clock = SystemClock,
    private val maxBytes: Long = MAX_BYTES,
    private val maxFiles: Int = MAX_FILES,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : Logger {
    private val lock = Any()
    private var stream: FileOutputStream? = null
    private var size = 0L

    init {
        require(maxFiles >= 1) { "maxFiles must be at least 1" }
        require(maxBytes > 0) { "maxBytes must be positive" }
    }

    /** The file being written now. */
    val currentFile: File get() = File(dir, FILE_NAME)

    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val line = format(level, tag, message, throwable).toByteArray(Charsets.UTF_8)
        synchronized(lock) {
            try {
                openIfNeeded()
                if (size > 0 && size + line.size > maxBytes) rotate()
                val out = openIfNeeded()
                out.write(line)
                out.flush()
                size += line.size
            } catch (_: IOException) {
                closeQuietly()
            } catch (_: SecurityException) {
                closeQuietly()
            }
        }
    }

    fun close() {
        synchronized(lock) { closeQuietly() }
    }

    private fun format(level: LogLevel, tag: String, message: String, throwable: Throwable?): String = buildString {
        append(TIME_FORMAT.format(Instant.ofEpochMilli(clock.nowMillis()).atZone(zone)))
        append(' ').append(level.name).append(' ').append(flatten(tag)).append(": ").append(flatten(message).take(MAX_MESSAGE_CHARS))
        if (throwable != null) {
            append(" [").append(throwable::class.qualifiedName ?: "Throwable").append(']')
            throwable.stackTrace.take(MAX_FRAMES).forEach { frame -> append(" at ").append(frame.toString()) }
        }
        append(System.lineSeparator())
    }

    private fun flatten(text: String): String = text.replace('\r', ' ').replace('\n', ' ')

    private fun openIfNeeded(): FileOutputStream {
        stream?.let { return it }
        dir.mkdirs()
        val file = currentFile
        size = if (file.isFile) file.length() else 0L
        return FileOutputStream(file, true).also { stream = it }
    }

    private fun rotate() {
        closeQuietly()
        File(dir, rolledName(maxFiles - 1)).delete()
        for (index in maxFiles - 2 downTo 1) {
            val from = File(dir, rolledName(index))
            if (from.exists()) from.renameTo(File(dir, rolledName(index + 1)))
        }
        if (maxFiles > 1) currentFile.renameTo(File(dir, rolledName(1))) else currentFile.delete()
        openIfNeeded()
    }

    private fun closeQuietly() {
        try {
            stream?.close()
        } catch (_: IOException) {
            // Nothing else to do when the log file cannot be closed.
        }
        stream = null
    }

    companion object {
        const val FILE_NAME = "linq.log"
        const val MAX_BYTES = 1024L * 1024
        const val MAX_FILES = 5
        private const val MAX_MESSAGE_CHARS = 2_000
        private const val MAX_FRAMES = 12
        private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

        /** `linq.1.log` for [index] 1, and so on. */
        fun rolledName(index: Int): String = "linq.$index.log"
    }
}