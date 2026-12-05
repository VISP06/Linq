package com.vishruth.linq.net.discovery

/** One IPv4 network the phone is on: its own address and the prefix length (for example 192.168.1.23/24). */
data class LocalNetwork(val address: String, val prefixLength: Int)

/**
 * Picks the address of a laptop to connect to: an IPv4 address on the same subnet as one of [phoneNetworks]
 * first (so a VPN or Docker address of the laptop loses against its Wi-Fi address), then any other RFC 1918
 * address, else null. IPv6, link-local, loopback and public addresses are never chosen. Among equals, the order
 * of [candidates] is kept.
 */
fun chooseHost(candidates: List<String>, phoneNetworks: List<LocalNetwork>): String? {
    val usable = candidates.map { it.trim() }.filter { Ipv4.isRfc1918(it) }.distinct()
    val sameSubnet = usable.firstOrNull { candidate ->
        phoneNetworks.any { network -> Ipv4.parse(network.address) != null && Ipv4.sameSubnet(candidate, network.address, network.prefixLength) }
    }
    return sameSubnet ?: usable.firstOrNull()
}
