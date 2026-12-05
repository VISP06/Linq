package com.vishruth.linq.net.server

import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ErrorResponse
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList

class ItemRoutesTest {
    private fun uuid() = Uuid.random().toString()

    private suspend fun HttpClient.token(fixture: ServerTestFixture): String =
        pairWith(fixture.pairing.startPairing().pin).body<PairResponse>().token

    private suspend fun HttpClient.postItem(token: String, request: PostItemRequest): HttpResponse =
        post(ApiPaths.ITEMS) {
            bearerAuth(token)
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(request)
        }

    private suspend fun HttpClient.page(token: String, query: String = ""): ItemsPage =
        get(ApiPaths.ITEMS + query) { bearerAuth(token) }.body()

    @Test
    fun postStoresANewItemAsPhoneWithASequence() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val response = client.postItem(token, PostItemRequest(id, fixture.nowMillis - 5, "TEXT", "hello"))
        assertEquals(HttpStatusCode.Created, response.status)
        assertEquals(PostItemResponse(id, 1), response.body<PostItemResponse>())

        val stored = fixture.items.get(id)
        assertEquals(DeviceSource.PHONE, stored?.source)
        assertEquals(SyncStatus.SYNCED, stored?.syncStatus)
        assertEquals("hello", stored?.text)
        assertEquals(fixture.nowMillis - 5, stored?.createdAt)
    }

    @Test
    fun postIsIdempotentAndSequencesIncrease() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val first = uuid()
        val second = uuid()
        assertEquals(1, client.postItem(token, PostItemRequest(first, 1, "TEXT", "a")).body<PostItemResponse>().syncSeq)
        assertEquals(2, client.postItem(token, PostItemRequest(second, 2, "TEXT", "b")).body<PostItemResponse>().syncSeq)

        val repeat = client.postItem(token, PostItemRequest(first, 1, "TEXT", "changed"))
        assertEquals(HttpStatusCode.OK, repeat.status)
        assertEquals(PostItemResponse(first, 1), repeat.body<PostItemResponse>())
        assertEquals("a", fixture.items.get(first)?.text)
        assertEquals(2, fixture.items.latestSeq())
    }

    @Test
    fun linksAreDetectedByTheServer() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val link = uuid()
        val text = uuid()
        client.postItem(token, PostItemRequest(link, 1, "TEXT", " https://example.com/x "))
        client.postItem(token, PostItemRequest(text, 1, "LINK", "not a link"))
        assertEquals(ItemType.LINK, fixture.items.get(link)?.type)
        assertEquals(ItemType.TEXT, fixture.items.get(text)?.type)
    }

    @Test
    fun createdAtFarInTheFutureIsClamped() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val dayMillis = 24L * 60 * 60 * 1000
        client.postItem(token, PostItemRequest(id, fixture.nowMillis + 2 * dayMillis, "TEXT", "x"))
        assertEquals(fixture.nowMillis, fixture.items.get(id)?.createdAt)
        val near = uuid()
        client.postItem(token, PostItemRequest(near, fixture.nowMillis + 1000, "TEXT", "x"))
        assertEquals(fixture.nowMillis + 1000, fixture.items.get(near)?.createdAt)
    }

    @Test
    fun invalidItemsAreRejected() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val cases = listOf(
            PostItemRequest(uuid(), 1, "TEXT", "   ") to ErrorCodes.BAD_REQUEST,
            PostItemRequest("not-a-uuid", 1, "TEXT", "x") to ErrorCodes.BAD_REQUEST,
            PostItemRequest(uuid(), -1, "TEXT", "x") to ErrorCodes.BAD_REQUEST,
            PostItemRequest(uuid(), 1, "IMAGE", "x") to ErrorCodes.BAD_REQUEST,
            PostItemRequest(uuid(), 1, "FILE", "x") to ErrorCodes.BAD_REQUEST,
            PostItemRequest(uuid(), 1, "VIDEO", "x") to ErrorCodes.UNSUPPORTED_TYPE,
            PostItemRequest(uuid(), 1, "FILE", fileName = "a.txt", mimeType = "text/plain", sizeBytes = 0) to ErrorCodes.EMPTY_FILE,
            PostItemRequest(uuid(), 1, "IMAGE", fileName = "a.png", mimeType = "image/png", sizeBytes = 0) to ErrorCodes.EMPTY_FILE,
            PostItemRequest(uuid(), 1, "FILE", fileName = " ", mimeType = "text/plain", sizeBytes = 5) to ErrorCodes.BAD_REQUEST,
            PostItemRequest(uuid(), 1, "FILE", fileName = "a.txt", sizeBytes = -1) to ErrorCodes.BAD_REQUEST,
        )
        for ((request, code) in cases) {
            val response = client.postItem(token, request)
            assertEquals(HttpStatusCode.BadRequest, response.status, request.toString())
            assertEquals(ErrorResponse(code), response.body<ErrorResponse>())
        }
        assertEquals(0, fixture.items.latestSeq())
    }

    @Test
    fun textOfOneMegabyteIsAcceptedAndOneByteMoreIsRejected() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val max = 1024 * 1024
        assertEquals(HttpStatusCode.Created, client.postItem(token, PostItemRequest(uuid(), 1, "TEXT", "a".repeat(max))).status)
        val tooBig = client.postItem(token, PostItemRequest(uuid(), 1, "TEXT", "a".repeat(max + 1)))
        assertEquals(HttpStatusCode.PayloadTooLarge, tooBig.status)
        assertEquals(ErrorResponse(ErrorCodes.PAYLOAD_TOO_LARGE), tooBig.body<ErrorResponse>())
    }

    @Test
    fun pagesIncludeTombstonesAndReportHasMore() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val ids = (1..5).map { uuid() }
        ids.forEachIndexed { i, id -> client.postItem(token, PostItemRequest(id, i.toLong(), "TEXT", "t$i")) }
        fixture.items.delete(ids[0])

        val first = client.page(token, "?afterSeq=0&limit=2")
        assertEquals(listOf(ids[1], ids[2]), first.items.map { it.id })
        assertEquals(listOf(2L, 3L), first.items.map { it.syncSeq })
        assertEquals(6, first.latestSeq)
        assertTrue(first.hasMore)

        val rest = client.page(token, "?afterSeq=3&limit=10")
        assertEquals(listOf(ids[3], ids[4], ids[0]), rest.items.map { it.id })
        val tombstone = rest.items.last()
        assertEquals(fixture.nowMillis, tombstone.deletedAt)
        assertNull(tombstone.text)
        assertEquals(false, rest.hasMore)

        val empty = client.page(token, "?afterSeq=6")
        assertEquals(emptyList(), empty.items)
        assertEquals(false, empty.hasMore)
        assertEquals(5, client.page(token).items.size)
    }

    @Test
    fun pageLimitIsClampedAndBadParametersAreRejected() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        repeat(3) { client.postItem(token, PostItemRequest(uuid(), 1, "TEXT", "x")) }
        assertEquals(1, client.page(token, "?limit=0").items.size)
        assertEquals(3, client.page(token, "?limit=100000").items.size)
        for (query in listOf("?afterSeq=abc", "?limit=x", "?afterSeq=-1")) {
            assertEquals(HttpStatusCode.BadRequest, client.get(ApiPaths.ITEMS + query) { bearerAuth(token) }.status, query)
        }
    }

    @Test
    fun localOnlyItemsAreNeverListed() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        fixture.items.insert(
            Item(uuid(), 1, DeviceSource.LAPTOP, ItemType.TEXT, text = "sample", syncStatus = SyncStatus.SYNCED, localOnly = true),
        )
        fixture.items.insert(Item(uuid(), 2, DeviceSource.LAPTOP, ItemType.TEXT, text = "real"))
        val page = client.page(token)
        assertEquals(listOf("real"), page.items.map { it.text })
        assertEquals(1, page.latestSeq)
    }

    @Test
    fun deleteTombstonesWithANewSequenceAndIsIdempotent() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        client.postItem(token, PostItemRequest(id, 1, "TEXT", "x"))

        val deleted = client.delete(ApiPaths.item(id)) { bearerAuth(token) }
        assertEquals(HttpStatusCode.OK, deleted.status)
        assertEquals(PostItemResponse(id, 2), deleted.body<PostItemResponse>())
        assertTrue(fixture.items.get(id)?.isDeleted == true)

        val again = client.delete(ApiPaths.item(id)) { bearerAuth(token) }
        assertEquals(HttpStatusCode.OK, again.status)
        assertEquals(PostItemResponse(id, 2), again.body<PostItemResponse>())
        assertEquals(2, fixture.items.latestSeq())

        val unknown = client.delete(ApiPaths.item(uuid())) { bearerAuth(token) }
        assertEquals(HttpStatusCode.NotFound, unknown.status)
        assertEquals(ErrorResponse(ErrorCodes.NOT_FOUND), unknown.body<ErrorResponse>())
        assertEquals(HttpStatusCode.BadRequest, client.delete(ApiPaths.item("nope")) { bearerAuth(token) }.status)
    }

    @Test
    fun aTombstonedItemIsNotRecreatedByALatePost() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        client.postItem(token, PostItemRequest(id, 1, "TEXT", "x"))
        client.delete(ApiPaths.item(id)) { bearerAuth(token) }
        val late = client.postItem(token, PostItemRequest(id, 1, "TEXT", "x"))
        assertEquals(HttpStatusCode.OK, late.status)
        assertEquals(2, late.body<PostItemResponse>().syncSeq)
        assertTrue(fixture.items.get(id)?.isDeleted == true)
    }

    @Test
    fun onlyNewlyInsertedPhoneItemsAreAnnounced() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val announced = CopyOnWriteArrayList<List<String>>()
        val collector = CoroutineScope(Dispatchers.Default).launch {
            fixture.dependencies.phoneItems.incomingFromPhone.collect { batch -> announced += batch.map { it.id } }
        }
        try {
            delay(50)
            val id = uuid()
            client.postItem(token, PostItemRequest(id, 1, "TEXT", "hi"))
            client.postItem(token, PostItemRequest(id, 1, "TEXT", "hi"))
            client.postItem(token, PostItemRequest(uuid(), 1, "IMAGE", "x"))
            fixture.items.insert(Item(uuid(), 1, DeviceSource.LAPTOP, ItemType.TEXT, text = "desktop"))
            withTimeout(5_000) { while (announced.isEmpty()) delay(10) }
            delay(200)
            assertEquals(listOf(listOf(id)), announced.toList())
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun itemRoutesNeedAToken() = runServerTest { client, _ ->
        assertEquals(HttpStatusCode.Unauthorized, client.get(ApiPaths.ITEMS).status)
        assertEquals(HttpStatusCode.Unauthorized, client.delete(ApiPaths.item(uuid())).status)
        val post = client.post(ApiPaths.ITEMS) {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            setBody(PostItemRequest(uuid(), 1, "TEXT", "x"))
        }
        assertEquals(HttpStatusCode.Unauthorized, post.status)
    }

    @Test
    fun numberingStaysMonotonicAfterAServerRestart() {
        val fixture = ServerTestFixture()
        val first = uuid()
        val second = uuid()
        var token = ""
        try {
            testApplication {
                application { linqModule(fixture.dependencies) }
                val client = createClient { install(ContentNegotiation) { json(ApiJson.json) } }
                token = client.token(fixture)
                assertEquals(1, client.postItem(token, PostItemRequest(first, 1, "TEXT", "a")).body<PostItemResponse>().syncSeq)
            }
            val restarted = ServerDependencies(
                deviceName = { ServerTestFixture.SERVER_NAME },
                pairing = PairingManager(fixture.clock, fixture.devices, ConsoleLogger),
                devices = fixture.devices,
                items = RoomItemRepository(fixture.database.itemDao(), fixture.files, fixture.clock, assignsSeq = true),
                files = fixture.files,
                connectedPhones = ConnectedPhones(),
                clock = fixture.clock,
                isAddressAllowed = { true },
            )
            testApplication {
                application { linqModule(restarted) }
                val client = createClient { install(ContentNegotiation) { json(ApiJson.json) } }
                assertEquals(2, client.postItem(token, PostItemRequest(second, 2, "TEXT", "b")).body<PostItemResponse>().syncSeq)
            }
        } finally {
            fixture.close()
        }
    }
}
