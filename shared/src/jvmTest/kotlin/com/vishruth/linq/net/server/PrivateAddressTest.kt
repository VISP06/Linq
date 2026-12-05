package com.vishruth.linq.net.server

import kotlin.test.Test
import kotlin.test.assertEquals

class PrivateAddressTest {
    private val cases = listOf(
        "127.0.0.1" to true,
        "127.255.255.254" to true,
        "10.0.0.1" to true,
        "10.255.255.255" to true,
        "172.15.255.255" to false,
        "172.16.0.0" to true,
        "172.31.255.255" to true,
        "172.32.0.0" to false,
        "192.168.0.1" to true,
        "192.168.255.255" to true,
        "192.167.1.1" to false,
        "192.169.1.1" to false,
        "169.254.10.10" to true,
        "169.253.1.1" to false,
        "11.0.0.1" to false,
        "8.8.8.8" to false,
        "100.64.0.1" to false,
        "0.0.0.0" to false,
        "255.255.255.255" to false,
        "::1" to true,
        "[::1]" to true,
        "0:0:0:0:0:0:0:1" to true,
        "::" to false,
        "fe80::1" to true,
        "fe80::1%eth0" to true,
        "febf::1" to true,
        "fec0::1" to false,
        "fc00::1" to true,
        "fd12:3456:789a::1" to true,
        "fe00::1" to false,
        "2001:4860:4860::8888" to false,
        "::ffff:192.168.1.5" to true,
        "::ffff:8.8.8.8" to false,
        "" to false,
        "localhost" to false,
        "example.com" to false,
        "192.168.1" to false,
        "192.168.1.1.1" to false,
        "192.168.1.256" to false,
        "192.168.1.-1" to false,
        "192.168.1.x" to false,
        "1927.168.1.1" to false,
        "fe80::zzzz" to false,
        " 192.168.1.1 " to true,
    )

    @Test
    fun matchesTheExpectedTable() {
        for ((address, expected) in cases) {
            assertEquals(expected, isPrivateAddress(address), "isPrivateAddress(\"$address\")")
        }
    }
}
