package com.vishruth.linq.net.discovery

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiscoveryParsingTest {
    private val id = "6f1c2b9a-3d4e-4f5a-8b6c-7d8e9f0a1b2c"
    private val wifi = listOf(LocalNetwork("192.168.1.23", 24))

    private fun record(
        addresses: List<String> = listOf("192.168.1.20"),
        txt: Map<String, String> = mapOf("v" to "1", "id" to id, "name" to "LAPTOP-1"),
        port: Int = 48721,
        instance: String = "LAPTOP-1",
    ) = ResolvedService(instance, addresses, port, txt)

    @Test
    fun chooseHostPrefersTheSameSubnetThenAnyPrivateAddress() {
        val cases = listOf(
            // Multi-NIC laptop: Docker, VPN and Wi-Fi addresses; the phone is on the Wi-Fi.
            chooseHost(listOf("172.17.0.1", "10.8.0.6", "192.168.1.20"), wifi) to "192.168.1.20",
            // Phone on a 10.x network, laptop on two private networks.
            chooseHost(listOf("192.168.56.1", "10.0.5.7"), listOf(LocalNetwork("10.0.5.99", 16))) to "10.0.5.7",
            // No subnet in common (phone on hotspot or VPN): any RFC 1918 address, in record order.
            chooseHost(listOf("172.17.0.1", "192.168.1.20"), listOf(LocalNetwork("100.64.3.2", 10))) to "172.17.0.1",
            chooseHost(listOf("192.168.1.20"), emptyList()) to "192.168.1.20",
            // Docker-like 172.17.x is chosen only when it really is the phone's subnet.
            chooseHost(listOf("192.168.1.20", "172.17.0.5"), listOf(LocalNetwork("172.17.0.9", 16))) to "172.17.0.5",
            // A /22 subnet spans several third octets.
            chooseHost(listOf("10.1.0.4", "192.168.5.9"), listOf(LocalNetwork("192.168.4.1", 22))) to "192.168.5.9",
            // Never public, loopback, link-local, CGNAT or IPv6 addresses.
            chooseHost(listOf("8.8.8.8", "127.0.0.1", "169.254.3.4", "100.64.0.1", "fe80::1", "fd00::5"), wifi) to null,
            chooseHost(listOf("8.8.8.8", " 192.168.1.20 "), wifi) to "192.168.1.20",
            chooseHost(emptyList(), wifi) to null,
            chooseHost(listOf("192.168.1.300", "not-an-ip"), wifi) to null,
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }

    @Test
    fun aValidRecordParses() {
        val server = MdnsContract.parse(record(addresses = listOf("fe80::1", "169.254.9.9", "10.8.0.6", "192.168.1.20")), wifi)
        assertEquals(DiscoveredServer(id, "LAPTOP-1", "192.168.1.20", 48721, "1"), server)
        assertEquals(id, MdnsContract.parse(record(txt = mapOf("v" to "1", "id" to id.uppercase())), wifi)?.serverId)
        assertEquals("LAPTOP-1", MdnsContract.parse(record(txt = mapOf("v" to "1", "id" to id)), wifi)?.name, "name from the instance")
    }

    @Test
    fun badRecordsAreRejected() {
        val cases = listOf(
            record(txt = mapOf("v" to "2", "id" to id)),
            record(txt = mapOf("id" to id)),
            record(txt = mapOf("v" to "1")),
            record(txt = mapOf("v" to "1", "id" to "not-a-uuid")),
            record(txt = mapOf("v" to "1", "id" to "")),
            record(addresses = listOf("8.8.8.8")),
            record(addresses = listOf("fe80::1234", "2001:db8::1")),
            record(addresses = listOf("169.254.1.1")),
            record(addresses = listOf("127.0.0.1")),
            record(addresses = emptyList()),
            record(port = 0),
            record(port = 70_000),
        )
        cases.forEachIndexed { index, service -> assertNull(MdnsContract.parse(service, wifi), "case $index") }
    }

    @Test
    fun txtAndInstanceNameFollowTheContract() {
        assertEquals(mapOf("v" to "1", "id" to id, "name" to "LAPTOP-1"), MdnsContract.txt(id, "LAPTOP-1"))
        assertEquals("x".repeat(40), MdnsContract.instanceName("x".repeat(60)))
        assertEquals("MyPC local", MdnsContract.instanceName("  My.PC\u0000 local  "))
        assertEquals("Linq", MdnsContract.instanceName(" .. "))
        val name = MdnsContract.parse(record(txt = mapOf("v" to "1", "id" to id, "name" to "Evil\nName" + "y".repeat(80))), wifi)?.name
        assertEquals(40, name?.length)
    }

    @Test
    fun ipv4Helpers() {
        assertEquals(3232235796L, Ipv4.parse("192.168.1.20"))
        assertNull(Ipv4.parse("1.2.3"))
        assertNull(Ipv4.parse("01.2.3.256"))
        assertEquals(true, Ipv4.isRfc1918("172.31.255.255"))
        assertEquals(false, Ipv4.isRfc1918("172.32.0.1"))
        assertEquals(true, Ipv4.sameSubnet("10.0.0.1", "10.255.0.1", 8))
        assertEquals(false, Ipv4.sameSubnet("10.0.0.1", "10.255.0.1", 9))
        assertEquals(false, Ipv4.sameSubnet("10.0.0.1", "10.0.0.1", 0))
    }
}
