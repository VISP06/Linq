package com.vishruth.linq.data

import com.vishruth.linq.core.TestDispatchers
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer

class LocalFileStoreCleanupTest {
    private lateinit var rootDir: File
    private lateinit var store: LocalFileStore

    @BeforeTest
    fun setUp() {
        rootDir = Files.createTempDirectory("linq-files").toFile()
        store = LocalFileStore(rootDir.absolutePath, TestDispatchers)
    }

    @AfterTest
    fun tearDown() {
        rootDir.deleteRecursively()
    }

    private suspend fun save(id: String) {
        store.save(id, "a.txt", "text/plain", Buffer().apply { write(byteArrayOf(1, 2, 3)) })
    }

    @Test
    fun storedIdsListsItemFoldersWithTheirTimesButNotTemp() = runTest {
        save("one")
        save("two")
        File(rootDir, ".tmp").mkdirs()
        File(rootDir, "stray.txt").writeText("x")
        File(rootDir, "one").setLastModified(1_000_000_000_000L)

        val folders = store.storedIds().associateBy { it.id }
        assertEquals(setOf("one", "two"), folders.keys)
        assertEquals(1_000_000_000_000L, folders.getValue("one").lastModifiedMillis)
    }

    @Test
    fun deleteStoredRemovesTheWholeFolderAndIgnoresInvalidIds() = runTest {
        save("one")
        File(rootDir, "one/one.thumb.jpg").writeText("thumb")
        store.deleteStored("one")
        assertFalse(File(rootDir, "one").exists())

        save("two")
        store.deleteStored("..")
        store.deleteStored("two/../two")
        assertTrue(File(rootDir, "two/a.txt").exists())
    }

    @Test
    fun clearRemovesEverythingUnderTheRoot() = runTest {
        save("one")
        save("two")
        File(rootDir, ".tmp").mkdirs()
        store.clear()
        assertEquals(0L, store.totalSize())
        assertTrue(rootDir.listFiles().orEmpty().isEmpty())
        save("three")
        assertTrue(File(rootDir, "three/a.txt").exists())
    }

    @Test
    fun sweepTempWithoutATempFolderIsZero() = runTest {
        assertEquals(0, store.sweepTemp(Long.MAX_VALUE))
    }
}
