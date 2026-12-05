package com.vishruth.linq.data

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SettingsStoreTest {
    private val dir = Files.createTempDirectory("linq-settings").toFile()
    private val file = dir.resolve("settings.preferences_pb")
    private lateinit var scope: CoroutineScope
    private var counter = 0

    @BeforeTest
    fun setUp() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        dir.deleteRecursively()
    }

    private fun newStore(): SettingsStore =
        SettingsStore(createSettingsDataStore(file.absolutePath, scope), "Test PC") { "id-${++counter}" }

    @Test
    fun deviceIdIsGeneratedOnceAndPersisted() = runTest {
        val store = newStore()
        assertEquals("id-1", store.deviceId.first())
        assertEquals("id-1", store.deviceId.first())
        assertEquals("id-1", store.ensureDeviceId())
    }

    @Test
    fun defaultsMatchTheSpec() = runTest {
        val store = newStore()
        assertEquals("Test PC", store.deviceName.first())
        assertNull(store.pairing.first())
        assertEquals(0L, store.lastSyncCursor.first())
        assertTrue(store.autoCopyIncoming.first())
        assertTrue(store.captureClipboard.first())
        assertFalse(store.startWithWindows.first())
        assertTrue(store.startOnBoot.first())
        assertFalse(store.notificationPromptDone.first())
    }

    @Test
    fun phoneTogglesPersist() = runTest {
        val store = newStore()
        store.setStartOnBoot(false)
        store.setNotificationPromptDone()
        assertFalse(store.startOnBoot.first())
        assertTrue(store.notificationPromptDone.first())
    }

    @Test
    fun settersUpdateFlows() = runTest {
        val store = newStore()
        store.setDeviceName("My Laptop")
        store.setLastSyncCursor(1234L)
        store.setAutoCopyIncoming(false)
        store.setCaptureClipboard(false)
        store.setStartWithWindows(true)
        assertEquals("My Laptop", store.deviceName.first())
        assertEquals(1234L, store.lastSyncCursor.first())
        assertFalse(store.autoCopyIncoming.first())
        assertFalse(store.captureClipboard.first())
        assertTrue(store.startWithWindows.first())
    }

    @Test
    fun pairingCanBeSetAndCleared() = runTest {
        val store = newStore()
        val info = PairingInfo("10.0.2.2", 48721, "token-value", "Laptop")
        store.setPairing(info)
        assertEquals(info, store.pairing.first())
        store.clearPairing()
        assertNull(store.pairing.first())
    }

    @Test
    fun pairingToStringHidesToken() {
        assertFalse(PairingInfo("h", 1, "super-secret", "p").toString().contains("super-secret"))
    }

    @Test
    fun valuesSurviveANewStoreOnTheSameFile() = runTest {
        val first = newStore()
        first.setDeviceName("Persisted")
        first.ensureDeviceId()
        first.setPairing(PairingInfo("h", 5, "t", "p"))
        scope.cancel()

        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val second = newStore()
        assertEquals("Persisted", second.deviceName.first())
        assertEquals("id-1", second.deviceId.first())
        assertEquals(PairingInfo("h", 5, "t", "p"), second.pairing.first())
    }
}
