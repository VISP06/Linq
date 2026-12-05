package com.vishruth.linq.data

import kotlin.test.Test
import kotlin.test.assertEquals

class MimeTypesTest {
    @Test
    fun table() {
        val cases = listOf(
            "application/pdf" to "application/pdf",
            " Application/PDF " to "application/pdf",
            "text/plain; charset=utf-8" to "text/plain",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "image/svg+xml" to "image/svg+xml",
            null to MimeTypes.OCTET_STREAM,
            "" to MimeTypes.OCTET_STREAM,
            "   " to MimeTypes.OCTET_STREAM,
            "pdf" to MimeTypes.OCTET_STREAM,
            "text/" to MimeTypes.OCTET_STREAM,
            "/plain" to MimeTypes.OCTET_STREAM,
            "a b/c" to MimeTypes.OCTET_STREAM,
            "text/plain/extra" to MimeTypes.OCTET_STREAM,
            "text/pl\u00E4in" to MimeTypes.OCTET_STREAM,
            "a/" + "b".repeat(200) to MimeTypes.OCTET_STREAM,
        )
        cases.forEach { (input, expected) -> assertEquals(expected, MimeTypes.normalize(input), input.toString()) }
    }
}
