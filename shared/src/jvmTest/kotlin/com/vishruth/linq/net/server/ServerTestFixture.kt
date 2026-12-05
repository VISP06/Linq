package com.vishruth.linq.net.server

import androidx.room.Room
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.TestDispatchers
import com.vishruth.linq.data.LinqDatabase
import com.vishruth.linq.data.LocalFileStore
import com.vishruth.linq.data.PairedDeviceRepository
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.RoomPairedDeviceRepository
import com.vishruth.linq.data.buildLinqDatabase
import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.PairRequest
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.io.File
import java.nio.file.Files

/** A server wired to an in-memory database and a settable clock. */
class ServerTestFixture(
    serverId: String? = null,
    devicesOverride: ((PairedDeviceRepository) -> PairedDeviceRepository)? = null,
) {
    var nowMillis = 1_000_000L
    val clock = Clock { nowMillis }
    val database: LinqDatabase = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
    val realDevices: PairedDeviceRepository = RoomPairedDeviceRepository(database.pairedDeviceDao())
    val devices: PairedDeviceRepository = devicesOverride?.invoke(realDevices) ?: realDevices
    val pairing = PairingManager(clock, devices, ConsoleLogger)
    val filesDir: File = Files.createTempDirectory("linq-server-files").toFile()
    /** Usable bytes reported for the files volume; null means unknown (always enough). */
    var freeBytes: Long? = null
    val files = LocalFileStore(filesDir.absolutePath, TestDispatchers, freeSpace = { freeBytes })
    val items = RoomItemRepository(database.itemDao(), files, clock, zoneId = { "UTC" }, assignsSeq = true)
    val connectedPhones = ConnectedPhones()

    /** Source addresses seen by the network guard. */
    val seenAddresses = mutableListOf<String>()
    var addressAllowed = true

    val dependencies = ServerDependencies(
        deviceName = { SERVER_NAME },
        pairing = pairing,
        devices = devices,
        items = items,
        files = files,
        connectedPhones = connectedPhones,
        clock = clock,
        serverId = { serverId },
        isAddressAllowed = { address ->
            seenAddresses += address
            addressAllowed
        },
    )

    fun close() {
        database.close()
        filesDir.deleteRecursively()
    }

    fun advanceSeconds(seconds: Long) {
        nowMillis += seconds * 1000
    }

    companion object {
        const val SERVER_NAME = "Test Laptop"
    }
}

/** Runs [block] against a test server and closes the fixture afterwards. */
fun runServerTest(
    fixture: ServerTestFixture = ServerTestFixture(),
    block: suspend ApplicationTestBuilder.(HttpClient, ServerTestFixture) -> Unit,
) {
    try {
        testApplication {
            application { linqModule(fixture.dependencies) }
            val client = createClient {
                install(ContentNegotiation) { json(ApiJson.json) }
                install(WebSockets)
            }
            block(client, fixture)
        }
    } finally {
        fixture.close()
    }
}

suspend fun HttpClient.pairWith(pin: String, deviceId: String = "phone-1", deviceName: String = "Pixel"): HttpResponse =
    post(ApiPaths.PAIR) {
        header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        setBody(PairRequest(pin, deviceId, deviceName))
    }
