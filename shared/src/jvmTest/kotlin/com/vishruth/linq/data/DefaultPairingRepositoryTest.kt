package com.vishruth.linq.data

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.client.ApiError
import com.vishruth.linq.net.client.FakeLinqApiFactory
import com.vishruth.linq.net.client.ServerAddress
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class DefaultPairingRepositoryTest {
    private val dir = Files.createTempDirectory("linq-pairing").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val settings = SettingsStore(
        createSettingsDataStore(dir.resolve("settings.preferences_pb").absolutePath, scope),
        defaultDeviceName = "Pixel 8",
    ) { "device-1" }
    private val factory = FakeLinqApiFactory()
    private val repository = DefaultPairingRepository(settings, factory, ConsoleLogger)
    private val address = ServerAddress("10.0.2.2", 48721)

    @AfterTest
    fun tearDown() {
        scope.cancel()
        dir.deleteRecursively()
    }

    @Test
    fun successfulPairingIsSaved() = runTest {
        assertEquals(PairingState.Unpaired, repository.pairingState.first())
        factory.api.nextPair = AppResult.Success(PairResponse("tok", "LAPTOP-1"))

        val result = assertIs<AppResult.Success<PairingInfo>>(repository.pair(address, "123456"))
        val expected = PairingInfo("10.0.2.2", 48721, "tok", "LAPTOP-1")
        assertEquals(expected, result.value)
        assertEquals(expected, settings.pairing.first())
        assertEquals(PairingState.Paired(expected), repository.pairingState.first())
        assertEquals(Triple("123456", "device-1", "Pixel 8"), factory.api.lastPair)
        assertEquals(address to null, factory.created.single())
    }

    @Test
    fun failedPairingSavesNothing() = runTest {
        factory.api.nextPair = AppResult.Failure(ApiError.WrongPin)
        val failure = assertIs<AppResult.Failure>(repository.pair(address, "000000"))
        assertEquals(ApiError.WrongPin, failure.error)
        assertNull(settings.pairing.first())
    }

    @Test
    fun unpairTellsTheLaptopAndClears() = runTest {
        settings.setPairing(PairingInfo("10.0.2.2", 48721, "tok", "LAPTOP-1"))
        repository.unpair()
        assertEquals(listOf("unpair"), factory.api.calls)
        assertEquals(address to "tok", factory.created.single())
        assertNull(settings.pairing.first())
    }

    @Test
    fun unpairClearsEvenWhenTheLaptopIsUnreachable() = runTest {
        settings.setPairing(PairingInfo("10.0.2.2", 48721, "tok", "LAPTOP-1"))
        factory.api.nextUnpair = AppResult.Failure(ApiError.Unreachable)
        repository.unpair()
        assertNull(settings.pairing.first())

        settings.setPairing(PairingInfo("10.0.2.2", 48721, "tok", "LAPTOP-1"))
        factory.api.nextUnpair = AppResult.Failure(ApiError.Unauthorized)
        repository.unpair()
        assertNull(settings.pairing.first())
    }

    @Test
    fun unpairWithoutPairingDoesNothing() = runTest {
        repository.unpair()
        assertTrue(factory.api.calls.isEmpty())
    }

    @Test
    fun revocationClearsOnlyTheMatchingPairingAndRaisesTheNotice() = runTest {
        settings.setPairing(PairingInfo("10.0.2.2", 48721, "new-token", "LAPTOP-1"))
        assertFalse(repository.onRevoked("old-token"))
        assertEquals("new-token", settings.pairing.first()?.token)
        assertFalse(repository.revokedNotice.value)

        assertTrue(repository.onRevoked("new-token"))
        assertNull(settings.pairing.first())
        assertTrue(repository.revokedNotice.value)
        assertFalse(repository.onRevoked("new-token"))

        repository.consumeRevokedNotice()
        assertFalse(repository.revokedNotice.value)
    }

    @Test
    fun rememberedInputSurvivesButHoldsNoPin() = runTest {
        assertNull(repository.lastInput())
        repository.rememberInput("192.168.1.5", "48721")
        assertEquals("192.168.1.5" to "48721", repository.lastInput())
    }

    @Test
    fun testConnectionUsesNoToken() = runTest {
        assertIs<AppResult.Success<*>>(repository.testConnection(address))
        assertEquals(address to null, factory.created.single())
    }
}
