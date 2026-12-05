package com.vishruth.linq.net.server

import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ErrorResponse
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.net.WsEvent
import com.vishruth.linq.testing.TestImages
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class FileRoutesTest {
    private fun uuid() = Uuid.random().toString()

    private suspend fun HttpClient.token(fixture: ServerTestFixture): String =
        pairWith(fixture.pairing.startPairing().pin).body<PairResponse>().token

    private suspend fun HttpClient.postImage(
        token: String,
        id: String,
        size: Long,
        name: String = "shot.png",
        mime: String = "image/png",
    ): HttpResponse = post(ApiPaths.ITEMS) {
        bearerAuth(token)
        header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        setBody(PostItemRequest(id, 1_000, "IMAGE", fileName = name, mimeType = mime, sizeBytes = size))
    }

    private suspend fun HttpClient.putFile(token: String, id: String, bytes: ByteArray): HttpResponse =
        put(ApiPaths.itemFile(id)) {
            bearerAuth(token)
            setBody(bytes)
        }

    private fun leftoverFiles(fixture: ServerTestFixture): List<String> =
        fixture.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(fixture.filesDir).path }.toList()

    @Test
    fun anImageIsInvisibleUntilItsBytesArriveThenPublished() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val png = TestImages.png(80, 60)

        val posted = client.postImage(token, id, png.size.toLong())
        assertEquals(HttpStatusCode.Created, posted.status)
        assertEquals(PostItemResponse(id, null), posted.body<PostItemResponse>())
        assertEquals(FileStatus.MISSING, fixture.items.get(id)?.fileStatus)
        assertEquals(0, fixture.items.latestSeq())
        assertTrue(client.get(ApiPaths.ITEMS) { bearerAuth(token) }.body<ItemsPage>().items.isEmpty())
        assertTrue(fixture.items.observeAll().first().isEmpty())
        assertEquals(PostItemResponse(id, null), client.postImage(token, id, png.size.toLong()).body<PostItemResponse>())

        val session = client.webSocketSession(ApiPaths.WS) { bearerAuth(token) }
        withTimeout(5_000) { while (fixture.connectedPhones.ids.value.isEmpty()) delay(10) }

        val put = client.putFile(token, id, png)
        assertEquals(HttpStatusCode.OK, put.status)
        assertEquals(PostItemResponse(id, 1), put.body<PostItemResponse>())
        val stored = assertNotNull(fixture.items.get(id))
        assertEquals(FileStatus.READY, stored.fileStatus)
        assertEquals("image/png", stored.mimeType)
        assertEquals(png.size.toLong(), stored.sizeBytes)

        val event = withTimeout(5_000) {
            var found: WsEvent? = null
            while (found == null) {
                val frame = session.incoming.receive()
                if (frame is Frame.Text) found = ApiJson.json.decodeFromString(WsEvent.serializer(), frame.readText())
            }
            found
        }
        val created = event as WsEvent.ItemCreated
        assertEquals("shot.png", created.item.fileName)
        assertEquals(png.size.toLong(), created.item.sizeBytes)
        assertEquals(1, created.item.syncSeq)
        session.close()

        val page = client.get(ApiPaths.ITEMS) { bearerAuth(token) }.body<ItemsPage>()
        assertEquals(listOf(id), page.items.map { it.id })
        assertTrue(fixture.filesDir.resolve("$id/$id.thumb.jpg").isFile)
    }

    @Test
    fun repeatedPostAndPutAreIdempotentAndAnnouncedOnce() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val announced = CopyOnWriteArrayList<String>()
        val collector = CoroutineScope(Dispatchers.Default).launch {
            fixture.dependencies.phoneItems.incomingFromPhone.collect { batch -> announced += batch.map { it.id } }
        }
        try {
            delay(50)
            val id = uuid()
            val png = TestImages.png()
            client.postImage(token, id, png.size.toLong())
            delay(100)
            assertTrue(announced.isEmpty())
            assertEquals(1, client.putFile(token, id, png).body<PostItemResponse>().syncSeq)
            val again = client.putFile(token, id, png)
            assertEquals(HttpStatusCode.OK, again.status)
            assertEquals(1, again.body<PostItemResponse>().syncSeq)
            assertEquals(PostItemResponse(id, 1), client.postImage(token, id, png.size.toLong()).body<PostItemResponse>())
            withTimeout(5_000) { while (announced.isEmpty()) delay(10) }
            delay(200)
            assertEquals(listOf(id), announced.toList())
            assertEquals(1, fixture.items.latestSeq())
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun overTheCapIsAbortedWithoutAPartialFile() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val cap = 25L * 1024 * 1024
        val tooBigPost = client.postImage(token, uuid(), cap + 1)
        assertEquals(HttpStatusCode.PayloadTooLarge, tooBigPost.status)
        assertEquals(ErrorResponse(ErrorCodes.FILE_TOO_LARGE), tooBigPost.body<ErrorResponse>())

        val id = uuid()
        client.postImage(token, id, cap)
        val response = client.putFile(token, id, TestImages.bigPngLike((cap + 1).toInt()))
        assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
        assertEquals(ErrorResponse(ErrorCodes.FILE_TOO_LARGE), response.body<ErrorResponse>())
        assertEquals(FileStatus.MISSING, fixture.items.get(id)?.fileStatus)
        assertEquals(emptyList(), leftoverFiles(fixture))
    }

    @Test
    fun aChunkedBodyIsAbortedTheMomentItPassesTheDeclaredSize() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val declared = 2L * 1024 * 1024
        client.postImage(token, id, declared)
        val chunked = object : OutgoingContent.WriteChannelContent() {
            override suspend fun writeTo(channel: ByteWriteChannel) {
                val chunk = TestImages.bigPngLike(64 * 1024)
                repeat(40) { channel.writeFully(chunk) }
            }
        }
        val response = client.put(ApiPaths.itemFile(id)) {
            bearerAuth(token)
            setBody(chunked)
        }
        assertEquals(HttpStatusCode.PayloadTooLarge, response.status)
        assertNull(response.request.headers[HttpHeaders.ContentLength])
        assertEquals(emptyList(), leftoverFiles(fixture))
        assertEquals(FileStatus.MISSING, fixture.items.get(id)?.fileStatus)
    }

    @Test
    fun aBodyDifferentFromTheDeclaredSizeIsRejected() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val png = TestImages.png()
        val shorter = uuid()
        client.postImage(token, shorter, png.size + 10L)
        val short = client.putFile(token, shorter, png)
        assertEquals(HttpStatusCode.BadRequest, short.status)
        assertEquals(ErrorResponse(ErrorCodes.INCOMPLETE_UPLOAD), short.body<ErrorResponse>())

        val longer = uuid()
        client.postImage(token, longer, png.size - 10L)
        assertEquals(HttpStatusCode.PayloadTooLarge, client.putFile(token, longer, png).status)
        assertEquals(emptyList(), leftoverFiles(fixture))
        assertEquals(0, fixture.items.latestSeq())
    }

    @Test
    fun wrongMagicBytesAndBombsAreRejected() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val notImage = "this is not an image at all, just text".encodeToByteArray()
        val fake = uuid()
        client.postImage(token, fake, notImage.size.toLong())
        val response = client.putFile(token, fake, notImage)
        assertEquals(HttpStatusCode.UnsupportedMediaType, response.status)
        assertEquals(ErrorResponse(ErrorCodes.UNSUPPORTED_MEDIA_TYPE), response.body<ErrorResponse>())

        val bomb = TestImages.pngHeader(15_000, 10_000)
        val bombId = uuid()
        client.postImage(token, bombId, bomb.size.toLong())
        assertEquals(HttpStatusCode.UnsupportedMediaType, client.putFile(token, bombId, bomb).status)
        assertEquals(emptyList(), leftoverFiles(fixture))

        val wrongMime = client.postImage(token, uuid(), 10, mime = "application/pdf")
        assertEquals(HttpStatusCode.UnsupportedMediaType, wrongMime.status)
    }

    @Test
    fun theSniffedMimeTypeWins() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val png = TestImages.png()
        client.postImage(token, id, png.size.toLong(), name = "photo.jpg", mime = "image/jpeg")
        client.putFile(token, id, png)
        assertEquals("image/png", fixture.items.get(id)?.mimeType)
    }

    @Test
    fun unknownTombstonedAndUnauthenticatedUploads() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val png = TestImages.png()
        assertEquals(HttpStatusCode.NotFound, client.putFile(token, uuid(), png).status)
        assertEquals(HttpStatusCode.NotFound, client.get(ApiPaths.itemFile(uuid())) { bearerAuth(token) }.status)

        val gone = uuid()
        client.postImage(token, gone, png.size.toLong())
        client.delete(ApiPaths.item(gone)) { bearerAuth(token) }
        val put = client.putFile(token, gone, png)
        assertEquals(HttpStatusCode.Gone, put.status)
        assertEquals(ErrorResponse(ErrorCodes.GONE), put.body<ErrorResponse>())
        assertEquals(HttpStatusCode.Gone, client.get(ApiPaths.itemFile(gone)) { bearerAuth(token) }.status)

        val pending = uuid()
        client.postImage(token, pending, png.size.toLong())
        assertEquals(HttpStatusCode.NotFound, client.get(ApiPaths.itemFile(pending)) { bearerAuth(token) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.put(ApiPaths.itemFile(pending)) { setBody(png) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get(ApiPaths.itemFile(pending)).status)
    }

    @Test
    fun getStreamsTheSameBytesWithSafeHeaders() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val png = TestImages.png(200, 100, seed = 3)
        client.postImage(token, id, png.size.toLong(), name = "M\u00FCnchen \"quoted\".png")
        client.putFile(token, id, png)

        val response = client.get(ApiPaths.itemFile(id)) { bearerAuth(token) }
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(TestImages.sha256(png), TestImages.sha256(response.readRawBytes()))
        assertEquals("image/png", response.headers[HttpHeaders.ContentType])
        assertEquals(png.size.toString(), response.headers[HttpHeaders.ContentLength])
        val disposition = assertNotNull(response.headers[HttpHeaders.ContentDisposition])
        assertTrue(disposition.startsWith("attachment"), disposition)
        assertTrue(disposition.all { it.code in 0x20..0x7E }, disposition)
        assertEquals("nosniff", response.headers["X-Content-Type-Options"])
    }

    @Test
    fun fileNamesCannotEscapeTheStore() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val png = TestImages.png()
        client.postImage(token, id, png.size.toLong(), name = "..\\..\\..\\evil.png")
        assertEquals(HttpStatusCode.OK, client.putFile(token, id, png).status)
        val stored = assertNotNull(fixture.items.get(id))
        assertEquals("evil.png", stored.fileName)
        assertEquals("$id/evil.png", stored.localPath)
        assertTrue(fixture.filesDir.resolve("$id/evil.png").isFile)
        assertNull(fixture.filesDir.parentFile.listFiles()?.firstOrNull { it.name == "evil.png" })
    }

    @Test
    fun deletingAPublishedImageRemovesItsFileAndThumbnail() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val png = TestImages.png()
        client.postImage(token, id, png.size.toLong())
        client.putFile(token, id, png)
        assertTrue(leftoverFiles(fixture).isNotEmpty())
        client.delete(ApiPaths.item(id)) { bearerAuth(token) }
        assertEquals(emptyList(), leftoverFiles(fixture))
    }
}
