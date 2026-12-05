package com.vishruth.linq.net.server

import kotlin.test.Test
import kotlin.test.assertEquals

class LocalAddressesTest {
    private fun nic(
        name: String,
        vararg addresses: String,
        display: String = name,
        up: Boolean = true,
        loopback: Boolean = false,
        virtual: Boolean = false,
    ) = NetworkInterfaceInfo(name, display, up, loopback, virtual, addresses.toList())

    @Test
    fun prefersWifiThenTenThenOtherPrivateRanges() {
        val result = LocalAddresses.select(
            listOf(
                nic("eth0", "172.20.0.5"),
                nic("eth1", "10.1.2.3"),
                nic("wlan0", "192.168.1.20"),
            ),
        )
        assertEquals(listOf("192.168.1.20", "10.1.2.3", "172.20.0.5"), result)
    }

    @Test
    fun skipsDownLoopbackVirtualAndPublicAddresses() {
        val result = LocalAddresses.select(
            listOf(
                nic("down", "192.168.9.9", up = false),
                nic("lo", "127.0.0.1", loopback = true),
                nic("sub", "192.168.7.7", virtual = true),
                nic("public", "8.8.4.4"),
                nic("linklocal", "169.254.3.3"),
                nic("good", "192.168.1.5"),
            ),
        )
        assertEquals(listOf("192.168.1.5"), result)
    }

    @Test
    fun skipsVpnDockerAndVmAdapters() {
        val result = LocalAddresses.select(
            listOf(
                nic("eth5", "172.28.208.1", display = "Hyper-V Virtual Ethernet Adapter"),
                nic("eth6", "172.17.0.1", display = "vEthernet (WSL)"),
                nic("eth7", "192.168.56.1", display = "VirtualBox Host-Only Ethernet Adapter"),
                nic("eth8", "192.168.150.1", display = "VMware Virtual Ethernet Adapter for VMnet1"),
                nic("eth9", "100.101.1.1", display = "Tailscale Tunnel"),
                nic("docker0", "172.17.0.2"),
                nic("tun0", "10.8.0.2", display = "OpenVPN TAP-Windows Adapter V9"),
                nic("wlan0", "192.168.0.14", display = "Intel(R) Wi-Fi 6 AX201"),
            ),
        )
        assertEquals(listOf("192.168.0.14"), result)
    }

    @Test
    fun removesDuplicatesAndKeepsInterfaceOrderWithinARange() {
        val result = LocalAddresses.select(
            listOf(nic("a", "192.168.1.2", "192.168.1.2"), nic("b", "192.168.1.3", "192.168.1.2")),
        )
        assertEquals(listOf("192.168.1.2", "192.168.1.3"), result)
    }

    @Test
    fun emptyInputGivesNoAddresses() {
        assertEquals(emptyList(), LocalAddresses.select(emptyList()))
    }
}
