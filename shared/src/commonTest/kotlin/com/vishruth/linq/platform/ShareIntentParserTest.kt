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
    private val png = SharedStream("content://media/1", "image/png", "IMG_1.png")
    private val jpeg = SharedStream("content://media/2", "image/jpeg", "IMG_2.jpg")
    private val unknownType = SharedStream("content://media/3", null)
    private val pdf = SharedStream("content://docs/4", "application/pdf", "Report.pdf")
    private val heic = SharedStream("content://media/5", "image/heic", "IMG_5.HEIC")

    private fun parse(action: String?, mime: String?, vararg texts: String, streams: List<SharedStream> = emptyList()) =
        ShareIntentParser.parse(ShareRequest(action, mime, texts.toList(), streams))

    private fun text(value: String, type: ItemType = ItemType.TEXT) = SharedText(value, type)

    @Test
    fun textTable() {
        val cases = listOf(
            parse(send, "text/plain", "  hello  ") to ShareParseResult.Texts(listOf(text("hello"))),
            parse(send, "text/plain", " https://example.com/a ") to ShareParseResult.Texts(listOf(text("https://example.com/a", ItemType.LINK))),
            parse(send, "text/plain", "read https://example.com") to ShareParseResult.Texts(listOf(text("read https://example.com"))),
            parse(sendMultiple, "text/plain", "one", " ", "https://two.example") to
                ShareParseResult.Texts(listOf(text("one"), text("https://two.example", ItemType.LINK))),
            parse(send, "TEXT/PLAIN", "x") to ShareParseResult.Texts(listOf(text("x"))),
            parse(send, null, "no type") to ShareParseResult.Texts(listOf(text("no type"))),
            parse(send, "text/plain", "   \n\t") to ShareParseResult.Blank,
            parse(send, "text/plain") to ShareParseResult.Blank,
            parse(sendMultiple, "text/plain", "", " ") to ShareParseResult.Blank,
            parse(send, "image/png") to ShareParseResult.Blank,
            parse(send, "application/octet-stream") to ShareParseResult.Blank,
            parse(send, "text/plain", "a".repeat(oneMegabyte)) to ShareParseResult.Texts(listOf(text("a".repeat(oneMegabyte)))),
            parse(send, "text/plain", "a".repeat(oneMegabyte + 1)) to ShareParseResult.TooLarge,
            parse(sendMultiple, "text/plain", "ok", "b".repeat(oneMegabyte + 1)) to ShareParseResult.TooLarge,
            parse("android.intent.action.VIEW", "text/plain", "x") to ShareParseResult.Unsupported,
            parse(null, "text/plain", "x") to ShareParseResult.Unsupported,
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }

    @Test
    fun streamTable() {
        val cases = listOf(
            // Any type is accepted; the bytes decide IMAGE or FILE later.
            parse(send, "image/png", streams = listOf(png)) to ShareParseResult.Streams(listOf(png)),
            parse(send, "application/pdf", streams = listOf(pdf)) to ShareParseResult.Streams(listOf(pdf)),
            parse(send, "image/heic", streams = listOf(heic)) to ShareParseResult.Streams(listOf(heic)),
            parse(send, null, streams = listOf(unknownType)) to ShareParseResult.Streams(listOf(unknownType)),
            parse(send, "*/*", streams = listOf(unknownType)) to ShareParseResult.Streams(listOf(unknownType)),
            // Several streams, mixed types, order kept, duplicates dropped.
            parse(sendMultiple, "*/*", streams = listOf(jpeg, pdf, png, jpeg)) to ShareParseResult.Streams(listOf(jpeg, pdf, png)),
            // Text that only repeats the URI or the file name is not sent as its own item.
            parse(send, "application/pdf", "Report.pdf", streams = listOf(pdf)) to ShareParseResult.Streams(listOf(pdf)),
            parse(send, "application/pdf", " content://docs/4 ", streams = listOf(pdf)) to ShareParseResult.Streams(listOf(pdf)),
            parse(send, "image/png", "  ", streams = listOf(png)) to ShareParseResult.Streams(listOf(png)),
            // Real text next to a stream becomes a separate item.
            parse(send, "image/png", "Look at this", streams = listOf(png)) to
                ShareParseResult.Streams(listOf(png), listOf(text("Look at this"))),
            parse(send, "text/plain", "https://example.com/doc", streams = listOf(pdf)) to
                ShareParseResult.Streams(listOf(pdf), listOf(text("https://example.com/doc", ItemType.LINK))),
            // An oversized caption is dropped, the stream still goes.
            parse(send, "image/png", "c".repeat(oneMegabyte + 1), streams = listOf(png)) to ShareParseResult.Streams(listOf(png)),
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }

    @Test
    fun requestToStringHidesTheTextAndUris() {
        val request = ShareRequest(send, "image/png", listOf("secret text"), listOf(SharedStream("content://secret/1", "image/png", "secret.png")))
        assertFalse(request.toString().contains("secret"))
    }
}
