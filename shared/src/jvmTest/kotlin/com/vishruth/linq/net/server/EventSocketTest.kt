package com.vishruth.linq.net.server

import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.WsClientMessage
import com.vishruth.linq.net.WsEvent
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

class EventSocketTest {
    private fun uuid() = Uuid.random().toString()

    private fun laptopItem(text: String, localOnly: Boolean = false) = Item(
        id = uuid(),
        createdAt = 1,
        source = DeviceSource.LAPTOP,
        type = ItemType.TEXT,
        text = text,
        syncStatus = SyncStatus.SYNCED,
        localOnly = localOnly,
    )

    private suspend fun HttpClient.token(fixture: ServerTestFixture, deviceId: String = "phone-1"): String =
        pairWith(fixture.pairing.startPairing().pin, deviceId).body<PairResponse>().token

    private suspend fun HttpClient.events(token: String, name: String? = null): DefaultClientWebSocketSession =
        webSocketSession(ApiPaths.WS) {
            bearerAuth(token)
            name?.let { header(ApiPaths.HEADER_DEVICE_NAME, it) }
        }

    private suspend fun DefaultClientWebSocketSession.next(): WsEvent = withTimeout(5_000) {
        var event: WsEvent? = null
        while (event == null) {
            val frame = incoming.receive()
            if (frame is Frame.Text) event = ApiJson.json.decodeFromString(WsEvent.serializer(), frame.readText())
        }
        event
    }

    private suspend fun DefaultClientWebSocketSession.nothingWithin(millis: Long): Boolean =
        withTimeoutOrNull(millis) { incoming.receive() } == null

    private suspend fun waitUntil(condition: suspend () -> Boolean) = withTimeout(5_000) {
        while (!condition()) delay(10)
    }

    @Test
    fun deliversDesktopItemsAndTombstonesLive() = runServerTest { client, fixture ->
        val old = laptopItem("before connect")
        fixture.items.insert(old)
        val session = client.events(client.token(fixture))
        waitUntil { fixture.connectedPhones.ids.value.isNotEmpty() }

        val item = laptopItem("hello phone")
        fixture.items.insert(item)
        val created = assertIs<WsEvent.ItemCreated>(session.next())
        assertEquals(item.id, created.item.id)
        assertEquals("hello phone", created.item.text)
        assertEquals("LAPTOP", created.item.source)
        assertEquals(2, created.item.syncSeq)

        fixture.items.delete(item.id)
        val deleted = assertIs<WsEvent.ItemDeleted>(session.next())
        assertEquals(WsEvent.ItemDeleted(item.id, 3, fixture.nowMillis), deleted)
        session.close()
    }

    @Test
    fun localOnlyItemsAreNotDelivered() = runServerTest { client, fixture ->
        val session = client.events(client.token(fixture))
        waitUntil { fixture.connectedPhones.ids.value.isNotEmpty() }
        fixture.items.insert(laptopItem("sample", localOnly = true))
        assertTrue(session.nothingWithin(300))
        val real = laptopItem("real")
        fixture.items.insert(real)
        assertEquals(real.id, assertIs<WsEvent.ItemCreated>(session.next()).item.id)
        session.close()
    }

    @Test
    fun twoSessionsBothReceiveEvents() = runServerTest { client, fixture ->
        val first = client.events(client.token(fixture, "phone-1"))
        val second = client.events(client.token(fixture, "phone-2"))
        waitUntil { fixture.connectedPhones.ids.value == setOf("phone-1", "phone-2") }
        val item = laptopItem("both")
        fixture.items.insert(item)
        assertEquals(item.id, assertIs<WsEvent.ItemCreated>(first.next()).item.id)
        assertEquals(item.id, assertIs<WsEvent.ItemCreated>(second.next()).item.id)
        first.close()
        waitUntil { fixture.connectedPhones.ids.value == setOf("phone-2") }
        second.close()
        waitUntil { fixture.connectedPhones.ids.value.isEmpty() }
    }

    @Test
    fun manyChangesArriveInSequenceOrder() = runServerTest { client, fixture ->
        val session = client.events(client.token(fixture))
        waitUntil { fixture.connectedPhones.ids.value.isNotEmpty() }
        val items = (1..30).map { laptopItem("n$it") }
        items.forEach { fixture.items.insert(it) }
        val received = (1..30).map { assertIs<WsEvent.ItemCreated>(session.next()).item.syncSeq }
        assertEquals((1L..30L).toList(), received)
        session.close()
    }

    @Test
    fun pingIsAnsweredWithPong() = runServerTest { client, fixture ->
        val session = client.events(client.token(fixture))
        session.send(Frame.Text(ApiJson.json.encodeToString(WsClientMessage.serializer(), WsClientMessage.Ping)))
        assertEquals(WsEvent.Pong, session.next())
        session.send(Frame.Text("{\"type\":\"unknown\"}"))
        session.send(Frame.Text(ApiJson.json.encodeToString(WsClientMessage.serializer(), WsClientMessage.Ping)))
        assertEquals(WsEvent.Pong, session.next())
        session.close()
    }

    @Test
    fun upgradeWithoutAValidTokenIsRefused() = runServerTest { client, fixture ->
        client.token(fixture)
        assertFailsWith<Exception> { client.webSocketSession(ApiPaths.WS) }
        assertFailsWith<Exception> { client.events("wrong-token") }
        assertTrue(fixture.connectedPhones.ids.value.isEmpty())
    }

    @Test
    fun deviceNameHeaderRenamesTheDeviceWhenValid() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        client.events(token, name = "  Pixel 9  ").close()
        waitUntil { fixture.realDevices.getAll().single().deviceName == "Pixel 9" }

        client.events(token, name = "x".repeat(41)).close()
        client.events(token, name = "   ").close()
        delay(200)
        assertEquals("Pixel 9", fixture.realDevices.getAll().single().deviceName)
        assertNull(fixture.realDevices.getAll().firstOrNull { it.deviceName.isBlank() })
        assertEquals(1, fixture.devices.observeAll().first().size)
    }
}
