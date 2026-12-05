package com.vishruth.linq.platform

import com.vishruth.linq.model.ItemType
import com.vishruth.linq.platform.share.ShareIntentParser
import com.vishruth.linq.platform.share.ShareParseResult
import com.vishruth.linq.platform.share.ShareRequest
import com.vishruth.linq.platform.share.SharedText
import kotlin.test.Test
import kotlin.test.assertEquals

class ShareIntentParserTest {
    private val send = ShareIntentParser.ACTION_SEND
    private val sendMultiple = ShareIntentParser.ACTION_SEND_MULTIPLE
    private val oneMegabyte = 1024 * 1024

    private fun parse(action: String?, mime: String?, vararg texts: String, stream: Boolean = false) =
        ShareIntentParser.parse(ShareRequest(action, mime, texts.toList(), stream))

    @Test
    fun table() {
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
            parse(send, "image/png", stream = true) to ShareParseResult.FilesNotSupported,
            parse(send, "application/pdf", stream = true) to ShareParseResult.FilesNotSupported,
            parse(send, "*/*", "caption", stream = true) to ShareParseResult.FilesNotSupported,
            parse(send, "text/plain", "with a file", stream = true) to ShareParseResult.FilesNotSupported,
            parse(send, null, "no type") to ShareParseResult.FilesNotSupported,
            parse("android.intent.action.VIEW", "text/plain", "x") to ShareParseResult.Unsupported,
            parse(null, "text/plain", "x") to ShareParseResult.Unsupported,
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }

    @Test
    fun requestToStringHidesTheText() {
        val request = ShareRequest(send, "text/plain", listOf("secret text"), false)
        assertEquals(false, request.toString().contains("secret"))
    }
}
