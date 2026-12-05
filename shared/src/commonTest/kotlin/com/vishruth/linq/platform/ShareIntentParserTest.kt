package com.vishruth.linq.platform

import com.vishruth.linq.model.ItemType
import com.vishruth.linq.platform.share.ShareIntentParser
import com.vishruth.linq.platform.share.ShareParseResult
import com.vishruth.linq.platform.share.ShareRequest
import com.vishruth.linq.platform.share.SharedStream
import com.vishruth.linq.platform.share.SharedText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ShareIntentParserTest {
    private val send = ShareIntentParser.ACTION_SEND
    private val sendMultiple = ShareIntentParser.ACTION_SEND_MULTIPLE
    private val oneMegabyte = 1024 * 1024
    private val png = SharedStream("content://media/1", "image/png")
    private val jpeg = SharedStream("content://media/2", "image/jpeg")
    private val unknownType = SharedStream("content://media/3", null)
    private val pdf = SharedStream("content://docs/4", "application/pdf")

    private fun parse(action: String?, mime: String?, vararg texts: String, streams: List<SharedStream> = emptyList()) =
        ShareIntentParser.parse(ShareRequest(action, mime, texts.toList(), streams))

    @Test
    fun textTable() {
        val cases = listOf(
            parse(send, "text/plain", "  hello  ") to ShareParseResult.Texts(listOf(SharedText("hello", ItemType.TEXT))),
            parse(send, "text/plain", " https://example.com/a ") to
                ShareParseResult.Texts(listOf(SharedText("https://example.com/a", ItemType.LINK))),
            parse(send, "text/plain", "read https://example.com") to
                ShareParseResult.Texts(listOf(SharedText("read https://example.com", ItemType.TEXT))),
            parse(sendMultiple, "text/plain", "one", " ", "https://two.example") to ShareParseResult.Texts(
                listOf(SharedText("one", ItemType.TEXT), SharedText("https://two.example", ItemType.LINK)),
            ),
            parse(send, "TEXT/PLAIN", "x") to ShareParseResult.Texts(listOf(SharedText("x", ItemType.TEXT))),
            parse(send, "text/plain", "   \n\t") to ShareParseResult.Blank,
            parse(send, "text/plain") to ShareParseResult.Blank,
            parse(sendMultiple, "text/plain", "", " ") to ShareParseResult.Blank,
            parse(send, "text/plain", "a".repeat(oneMegabyte)) to
                ShareParseResult.Texts(listOf(SharedText("a".repeat(oneMegabyte), ItemType.TEXT))),
            parse(send, "text/plain", "a".repeat(oneMegabyte + 1)) to ShareParseResult.TooLarge,
            parse(sendMultiple, "text/plain", "ok", "b".repeat(oneMegabyte + 1)) to ShareParseResult.TooLarge,
            parse(send, null, "no type") to ShareParseResult.FilesNotSupported,
            parse("android.intent.action.VIEW", "text/plain", "x") to ShareParseResult.Unsupported,
            parse(null, "text/plain", "x") to ShareParseResult.Unsupported,
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }

    @Test
    fun imageTable() {
        val cases = listOf(
            // One image.
            parse(send, "image/png", streams = listOf(png)) to ShareParseResult.Images(listOf(png)),
            // The resolver type is unknown, the intent says image.
            parse(send, "image/*", streams = listOf(unknownType)) to ShareParseResult.Images(listOf(unknownType)),
            // Several images, also under a generic intent type, order kept and duplicates dropped.
            parse(sendMultiple, "image/*", streams = listOf(png, jpeg)) to ShareParseResult.Images(listOf(png, jpeg)),
            parse(sendMultiple, "*/*", streams = listOf(jpeg, png, jpeg)) to ShareParseResult.Images(listOf(jpeg, png)),
            parse(send, "IMAGE/JPEG", streams = listOf(SharedStream("content://x", null))) to
                ShareParseResult.Images(listOf(SharedStream("content://x", null))),
            // Text plus an image: the image wins, the caption is ignored.
            parse(send, "image/png", "caption", streams = listOf(png)) to ShareParseResult.Images(listOf(png)),
            parse(send, "text/plain", "with an image", streams = listOf(png)) to ShareParseResult.Images(listOf(png)),
            // An image type without any stream has nothing to send.
            parse(send, "image/png") to ShareParseResult.Blank,
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }

    @Test
    fun nonImageStreamsAreFilesForLater() {
        val cases = listOf(
            parse(send, "application/pdf", streams = listOf(pdf)),
            parse(sendMultiple, "*/*", streams = listOf(png, pdf)),
            parse(send, "*/*", "caption", streams = listOf(unknownType)),
            parse(send, "text/plain", "with a file", streams = listOf(unknownType)),
            parse(send, null, streams = listOf(unknownType)),
            parse(send, "application/octet-stream"),
        )
        cases.forEachIndexed { index, actual -> assertEquals(ShareParseResult.FilesNotSupported, actual, "case $index") }
    }

    @Test
    fun requestToStringHidesTheTextAndUris() {
        val request = ShareRequest(send, "image/png", listOf("secret text"), listOf(SharedStream("content://secret/1", "image/png")))
        assertFalse(request.toString().contains("secret"))
    }
}
