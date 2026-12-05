package com.vishruth.linq.net.server

import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ErrorResponse
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.testing.TestImages
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

/** FILE items on the server: metadata rules, streamed upload and download, headers. */
class FileItemRoutesTest {
    private fun uuid() = Uuid.random().toString()

    private suspend fun HttpClient.token(fixture: ServerTestFixture): String =
        pairWith(fixture.pairing.startPairing().pin).body<PairResponse>().token

    private suspend fun HttpClient.postFile(
        token: String,
        id: String,
        size: Long,
        name: String = "report.pdf",
        mime: String? = "application/pdf",
    ): HttpResponse = post(ApiPaths.ITEMS) {
        bearerAuth(token)
        header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        setBody(PostItemRequest(id, 1_000, "FILE", fileName = name, mimeType = mime, sizeBytes = size))
    }

    private suspend fun HttpClient.putFile(token: String, id: String, bytes: ByteArray): HttpResponse =
        put(ApiPaths.itemFile(id)) {
            bearerAuth(token)
            setBody(bytes)
        }

    private fun leftoverFiles(fixture: ServerTestFixture): List<String> =
        fixture.filesDir.walkTopDown().filter { it.isFile }.map { it.relativeTo(fixture.filesDir).path }.toList()

    @Test
    fun aFileIsStoredWithoutSniffingAndComesBackByteIdentical() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val bytes = TestImages.pseudoPdf(300_000)
        assertEquals(PostItemResponse(id, null), client.postFile(token, id, bytes.size.toLong()).body<PostItemResponse>())
        assertEquals(FileStatus.MISSING, fixture.items.get(id)?.fileStatus)
        val put = client.putFile(token, id, bytes)
        assertEquals(HttpStatusCode.OK, put.status)
        assertEquals(PostItemResponse(id, 1), put.body<PostItemResponse>())
        val stored = assertNotNull(fixture.items.get(id))
        assertEquals(ItemType.FILE, stored.type)
        assertEquals(FileStatus.READY, stored.fileStatus)
        assertEquals("application/pdf", stored.mimeType)
        assertTrue(!fixture.filesDir.resolve("$id/$id.thumb.jpg").exists(), "files get no thumbnail")

        val page = client.get(ApiPaths.ITEMS) { bearerAuth(token) }.body<ItemsPage>()
        assertEquals("FILE", page.items.single().type)
        assertEquals("application/pdf", page.items.single().mimeType)

        val response = client.get(ApiPaths.itemFile(id)) { bearerAuth(token) }
        assertEquals(TestImages.sha256(bytes), TestImages.sha256(response.readRawBytes()))
        assertEquals("application/pdf", response.headers[HttpHeaders.ContentType])
        assertEquals(bytes.size.toString(), response.headers[HttpHeaders.ContentLength])
    }

    @Test
    fun nonPdfFilesAreSentAsOctetStreamWithSafeHeaders() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        val html = "<script>alert(1)</script>".encodeToByteArray()
        client.postFile(token, id, html.size.toLong(), name = "M\u00FCnchen \"page\".html", mime = "text/html")
        client.putFile(token, id, html)
        assertEquals("text/html", fixture.items.get(id)?.mimeType, "the metadata keeps the real type")

        val response = client.get(ApiPaths.itemFile(id)) { bearerAuth(token) }
        assertEquals("application/octet-stream", response.headers[HttpHeaders.ContentType])
        assertEquals("nosniff", response.headers["X-Content-Type-Options"])
        assertEquals(
            // The sanitizer already dropped the quotes; AttachmentHeaderTest covers quote encoding.
            "attachment; filename=\"M_nchen page.html\"; filename*=UTF-8''M%C3%BCnchen%20page.html",
            response.headers[HttpHeaders.ContentDisposition],
        )
    }

    @Test
    fun mimeTypesAreNormalized() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val cases = listOf(
            null to "application/octet-stream",
            "" to "application/octet-stream",
            "not a type" to "application/octet-stream",
            "Text/Plain; charset=UTF-8" to "text/plain",
            "image/heic" to "image/heic",
        )
        for ((sent, expected) in cases) {
            val id = uuid()
            assertEquals(HttpStatusCode.Created, client.postFile(token, id, 10, name = "a.bin", mime = sent).status)
            assertEquals(expected, fixture.items.get(id)?.mimeType, sent.toString())
        }
    }

    @Test
    fun fileNamesAreSanitized() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val cases = listOf(
            "..\\..\\..\\evil.exe" to "evil.exe",
            "../../etc/passwd" to "passwd",
            ".." to "file",
            "CON" to "_CON",
            "nul.txt" to "_nul.txt",
            "a<b>.txt" to "ab.txt",
            "notes.txt." to "notes.txt",
            "x".repeat(300) + ".pdf" to "x".repeat(196) + ".pdf",
            "\u65E5\u672C\u8A9E.docx" to "\u65E5\u672C\u8A9E.docx",
            "invoice\u202Efdp.exe" to "invoicefdp.exe",
        )
        for ((sent, expected) in cases) {
            val id = uuid()
            client.postFile(token, id, 4, name = sent, mime = "application/octet-stream")
            assertEquals(expected, fixture.items.get(id)?.fileName, sent)
            assertEquals(HttpStatusCode.OK, client.putFile(token, id, byteArrayOf(1, 2, 3, 4)).status)
            assertEquals("$id/$expected", fixture.items.get(id)?.localPath)
        }
        assertTrue(fixture.filesDir.parentFile.listFiles()?.none { it.name == "evil.exe" || it.name == "passwd" } == true)
    }

    @Test
    fun twentyFiveMegabytesPassAndOneByteMoreIsRefusedWithoutAPartialFile() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val cap = 25 * 1024 * 1024
        val ok = uuid()
        val bytes = TestImages.pseudoPdf(cap)
        client.postFile(token, ok, cap.toLong())
        assertEquals(HttpStatusCode.OK, client.putFile(token, ok, bytes).status)
        assertEquals(cap.toLong(), fixture.filesDir.resolve("$ok/report.pdf").length())

        val tooBig = client.postFile(token, uuid(), cap + 1L)
        assertEquals(HttpStatusCode.PayloadTooLarge, tooBig.status)
        assertEquals(ErrorResponse(ErrorCodes.FILE_TOO_LARGE), tooBig.body<ErrorResponse>())

        val sneaky = uuid()
        client.postFile(token, sneaky, cap.toLong(), name = "sneaky.pdf")
        assertEquals(HttpStatusCode.PayloadTooLarge, client.putFile(token, sneaky, TestImages.pseudoPdf(cap + 1)).status)
        assertEquals(listOf("$ok${java.io.File.separator}report.pdf"), leftoverFiles(fixture))
    }

    @Test
    fun emptyAndIncompleteUploadsAreRejected() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val empty = client.postFile(token, uuid(), 0)
        assertEquals(HttpStatusCode.BadRequest, empty.status)
        assertEquals(ErrorResponse(ErrorCodes.EMPTY_FILE), empty.body<ErrorResponse>())

        val id = uuid()
        client.postFile(token, id, 100)
        val short = client.putFile(token, id, ByteArray(60))
        assertEquals(HttpStatusCode.BadRequest, short.status)
        assertEquals(ErrorResponse(ErrorCodes.INCOMPLETE_UPLOAD), short.body<ErrorResponse>())
        assertEquals(FileStatus.MISSING, fixture.items.get(id)?.fileStatus)
        assertEquals(emptyList(), leftoverFiles(fixture))
    }

    @Test
    fun aFullDiskRefusesTheUploadBeforeReading() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        client.postFile(token, id, 1_000)
        fixture.freeBytes = 10L * 1024 * 1024
        val response = client.putFile(token, id, ByteArray(1_000))
        assertEquals(HttpStatusCode.InsufficientStorage, response.status)
        assertEquals(ErrorResponse(ErrorCodes.INSUFFICIENT_STORAGE), response.body<ErrorResponse>())
        assertEquals(emptyList(), leftoverFiles(fixture))
        fixture.freeBytes = 51L * 1024 * 1024
        assertEquals(HttpStatusCode.OK, client.putFile(token, id, ByteArray(1_000)).status)
    }

    @Test
    fun riskyNamesTransferNormally() = runServerTest { client, fixture ->
        val token = client.token(fixture)
        val id = uuid()
        client.postFile(token, id, 3, name = "x.pdf.exe", mime = "application/x-msdownload")
        assertEquals(HttpStatusCode.OK, client.putFile(token, id, byteArrayOf(0x4D, 0x5A, 0)).status)
        assertEquals("x.pdf.exe", fixture.items.get(id)?.fileName)
        val response = client.get(ApiPaths.itemFile(id)) { bearerAuth(token) }
        assertEquals("application/octet-stream", response.headers[HttpHeaders.ContentType])
    }
}
