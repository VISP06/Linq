package com.vishruth.linq.net.client

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ServerAddressParserTest {
    private fun valid(host: String, port: Int) = AddressParseResult.Valid(ServerAddress(host, port))

    private fun invalid(reason: AddressError) = AddressParseResult.Invalid(reason)

    @Test
    fun parsesAcceptedForms() {
        val cases = listOf(
            Triple("192.168.1.5", "", valid("192.168.1.5", 48721)),
            Triple("192.168.1.5", "48721", valid("192.168.1.5", 48721)),
            Triple("192.168.1.5", "9000", valid("192.168.1.5", 9000)),
            Triple("192.168.1.5:48722", "", valid("192.168.1.5", 48722)),
            Triple("192.168.1.5:48722", "9000", valid("192.168.1.5", 48722)),
            Triple("http://192.168.1.5:48721/", "", valid("192.168.1.5", 48721)),
            Triple("HTTP://192.168.1.5", "", valid("192.168.1.5", 48721)),
            Triple("10.0.2.2", "", valid("10.0.2.2", 48721)),
            Triple("  10.0.2.2  ", " 48721 ", valid("10.0.2.2", 48721)),
            Triple("0.0.0.0", "", valid("0.0.0.0", 48721)),
            Triple("my-laptop.local", "", valid("my-laptop.local", 48721)),
            Triple("LAPTOP-0K77NHP5", "", valid("laptop-0k77nhp5", 48721)),
            Triple("localhost", "1", valid("localhost", 1)),
            Triple("localhost", "65535", valid("localhost", 65535)),
        )
        for ((host, port, expected) in cases) {
            assertEquals(expected, ServerAddressParser.parse(host, port), "parse(\"$host\", \"$port\")")
        }
    }

    @Test
    fun rejectsGarbageWithAReason() {
        val cases = listOf(
            Triple("", "", invalid(AddressError.BLANK)),
            Triple("   ", "48721", invalid(AddressError.BLANK)),
            Triple("https://192.168.1.5", "", invalid(AddressError.UNSUPPORTED_SCHEME)),
            Triple("ftp://192.168.1.5", "", invalid(AddressError.UNSUPPORTED_SCHEME)),
            Triple("192.168.1.256", "", invalid(AddressError.INVALID_HOST)),
            Triple("192.168.1", "", invalid(AddressError.INVALID_HOST)),
            Triple("192.168.01.5", "", invalid(AddressError.INVALID_HOST)),
            Triple("999.1.1.1", "", invalid(AddressError.INVALID_HOST)),
            Triple("hello world", "", invalid(AddressError.INVALID_HOST)),
            Triple("-bad.com", "", invalid(AddressError.INVALID_HOST)),
            Triple("bad-.com", "", invalid(AddressError.INVALID_HOST)),
            Triple("a..b", "", invalid(AddressError.INVALID_HOST)),
            Triple("http://", "", invalid(AddressError.INVALID_HOST)),
            Triple("192.168.1.5/api", "", invalid(AddressError.INVALID_HOST)),
            Triple("user@192.168.1.5", "", invalid(AddressError.INVALID_HOST)),
            Triple("::1", "", invalid(AddressError.INVALID_HOST)),
            Triple("192.168.1.5", "0", invalid(AddressError.INVALID_PORT)),
            Triple("192.168.1.5", "65536", invalid(AddressError.INVALID_PORT)),
            Triple("192.168.1.5", "abc", invalid(AddressError.INVALID_PORT)),
            Triple("192.168.1.5", "-1", invalid(AddressError.INVALID_PORT)),
            Triple("192.168.1.5:", "", invalid(AddressError.INVALID_PORT)),
            Triple("192.168.1.5:99999", "", invalid(AddressError.INVALID_PORT)),
            Triple("192.168.1.5:80:80", "", invalid(AddressError.INVALID_HOST)),
        )
        for ((host, port, expected) in cases) {
            assertEquals(expected, ServerAddressParser.parse(host, port), "parse(\"$host\", \"$port\")")
        }
    }

    @Test
    fun portParserAcceptsOnlyTheValidRange() {
        assertEquals(1, ServerAddressParser.parsePort("1"))
        assertEquals(48721, ServerAddressParser.parsePort(" 48721 "))
        assertNull(ServerAddressParser.parsePort(""))
        assertNull(ServerAddressParser.parsePort("100000"))
        assertNull(ServerAddressParser.parsePort("+80"))
    }

    @Test
    fun baseUrlIsPlainHttp() {
        assertEquals("http://10.0.2.2:48721", ServerAddress("10.0.2.2", 48721).baseUrl)
    }
}
