package com.vishruth.linq.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LinkDetectorTest {

    @Test
    fun detectsSingleHttpAndHttpsUrls() {
        assertTrue(LinkDetector.isLink("https://example.com"))
        assertTrue(LinkDetector.isLink("http://example.com/path?q=1#frag"))
        assertTrue(LinkDetector.isLink("  https://example.com/a  \n"))
        assertTrue(LinkDetector.isLink("HTTPS://EXAMPLE.COM"))
    }

    @Test
    fun rejectsEverythingElse() {
        assertFalse(LinkDetector.isLink(""))
        assertFalse(LinkDetector.isLink("https://"))
        assertFalse(LinkDetector.isLink("example.com"))
        assertFalse(LinkDetector.isLink("ftp://example.com"))
        assertFalse(LinkDetector.isLink("see https://example.com"))
        assertFalse(LinkDetector.isLink("https://example.com and more"))
        assertFalse(LinkDetector.isLink("https://a.com\nhttps://b.com"))
    }

    @Test
    fun typeOfMapsToLinkOrText() {
        assertEquals(ItemType.LINK, LinkDetector.typeOf("https://example.com"))
        assertEquals(ItemType.TEXT, LinkDetector.typeOf("hello"))
    }
}
