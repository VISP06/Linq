package com.vishruth.linq.core

import java.io.File
import java.nio.file.Files
import java.time.ZoneOffset
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RotatingFileLoggerTest {
    private val dir: File = Files.createTempDirectory("linq-logs").toFile()

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    private fun logger(maxBytes: Long = 1_000, maxFiles: Int = 3) =
        RotatingFileLogger(File(dir, "logs"), Clock { 1_710_115_200_000L }, maxBytes, maxFiles, ZoneOffset.UTC)

    private fun logFiles(): List<String> = File(dir, "logs").list()?.sorted().orEmpty()

    @Test
    fun writesOneTimestampedLinePerEvent() {
        val logger = logger()
        logger.info("Server", "Server listening on port 48721")
        logger.warn("Sync", "two\nlines\r\nhere")
        logger.close()
        val lines = File(dir, "logs/linq.log").readLines()
        assertEquals(
            listOf(
                "2024-03-11 00:00:00.000 INFO Server: Server listening on port 48721",
                "2024-03-11 00:00:00.000 WARN Sync: two lines  here",
            ),
            lines,
        )
    }

    @Test
    fun throwablesAreWrittenWithoutTheirMessage() {
        val logger = logger(maxBytes = 100_000)
        logger.error("Api", "Request failed", IllegalStateException("secret clipboard text {\"token\":\"abc\"}"))
        logger.close()
        val text = File(dir, "logs/linq.log").readText()
        assertTrue(text.contains("[java.lang.IllegalStateException]"))
        assertTrue(text.contains(" at "), "stack frames help find the bug")
        assertFalse(text.contains("secret"))
        assertFalse(text.contains("abc"))
    }

    @Test
    fun rotatesAndKeepsAtMostMaxFiles() {
        val logger = logger(maxBytes = 200, maxFiles = 3)
        repeat(40) { logger.info("Tag", "event number $it with some padding to fill the file") }
        logger.close()
        assertEquals(listOf("linq.1.log", "linq.2.log", "linq.log"), logFiles())
        logFiles().forEach { name -> assertTrue(File(dir, "logs/$name").length() <= 200, "$name stays under the limit") }
        assertTrue(File(dir, "logs/linq.log").readText().contains("event number 39 "))
        assertFalse(File(dir, "logs/linq.2.log").readText().contains("event number 0 "), "the oldest lines are gone")
    }

    @Test
    fun appendsToAnExistingFileAfterARestart() {
        val first = logger()
        first.info("Main", "first run")
        first.close()
        val second = logger()
        second.info("Main", "second run")
        second.close()
        assertEquals(2, File(dir, "logs/linq.log").readLines().size)
    }

    @Test
    fun anUnwritableFolderNeverThrows() {
        val blocker = File(dir, "logs").apply { writeText("a file where the folder should be") }
        val logger = logger()
        logger.info("Main", "dropped")
        logger.close()
        assertTrue(blocker.isFile)
    }

    @Test
    fun compositeLoggerSendsToEveryLogger() {
        val seen = mutableListOf<String>()
        val recorder = object : Logger {
            override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
                seen += "$level $tag $message"
            }
        }
        CompositeLogger(recorder, recorder).info("T", "m")
        assertEquals(listOf("INFO T m", "INFO T m"), seen)
    }
}
