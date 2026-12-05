package com.vishruth.linq.net.server

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

/** What [LocalAddresses] needs to know about a network interface. [addresses] are IPv4 literals. */
data class NetworkInterfaceInfo(
    val name: String,
    val displayName: String,
    val isUp: Boolean,
    val isLoopback: Boolean,
    val isVirtual: Boolean,
    val addresses: List<String>,
)

/** Finds the addresses a phone on the same Wi-Fi can use to reach this computer. */
object LocalAddresses {
    private val virtualAdapterHints = listOf(
        "vmware", "virtualbox", "vbox", "hyper-v", "vethernet", "docker", "wsl", "tailscale", "zerotier",
        "wireguard", "openvpn", "vpn", "tap-windows", "tap0", "tunnel", "pseudo", "bluetooth", "hamachi",
        "npcap", "loopback", "virbr", "veth",
    )

    /**
     * Keeps private IPv4 addresses of interfaces that are up, not loopback, not virtual and not obviously a
     * VPN or VM adapter. `192.168.*` comes first, then `10.*`, then `172.16/12`.
     */
    fun select(interfaces: List<NetworkInterfaceInfo>): List<String> =
        interfaces
            .filter { it.isUp && !it.isLoopback && !it.isVirtual && !it.looksVirtual() }
            .flatMap { it.addresses }
            .filter { isUsable(it) }
            .distinct()
            .sortedBy(::rank)

    /** Reads the real interfaces of this computer. */
    fun discover(): List<NetworkInterfaceInfo> {
        val interfaces = try {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        } catch (_: SocketException) {
            emptyList()
        }
        return interfaces.mapNotNull { nic ->
            try {
                NetworkInterfaceInfo(
                    name = nic.name,
                    displayName = nic.displayName.orEmpty(),
                    isUp = nic.isUp,
                    isLoopback = nic.isLoopback,
                    isVirtual = nic.isVirtual,
                    addresses = nic.inetAddresses.toList().filterIsInstance<Inet4Address>().mapNotNull { it.hostAddress },
                )
            } catch (_: SocketException) {
                null
            }
        }
    }

    fun find(): List<String> = select(discover())

    private fun NetworkInterfaceInfo.looksVirtual(): Boolean {
        val label = "$name $displayName".lowercase()
        return virtualAdapterHints.any { label.contains(it) }
    }

    private fun isUsable(address: String): Boolean =
        isPrivateAddress(address) && !address.startsWith("127.") && !address.startsWith("169.254.")

    private fun rank(address: String): Int = when {
        address.startsWith("192.168.") -> 0
        address.startsWith("10.") -> 1
        else -> 2
    }
}
