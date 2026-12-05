package com.vishruth.linq.net.server

import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException

private const val IPV4_OCTETS = 4
private const val MAX_OCTET = 255

/**
 * True when [address] (a literal IP, never a host name) is loopback or on a private network:
 * 127/8, ::1, 10/8, 172.16/12, 192.168/16, 169.254/16, and the IPv6 equivalents fe80::/10 and fc00::/7.
 * Anything else, including text that is not an IP literal, is not private. No DNS lookup is ever made.
 */
fun isPrivateAddress(address: String): Boolean {
    val literal = address.trim().removePrefix("[").removeSuffix("]").substringBefore('%')
    return when {
        literal.contains(':') -> isPrivateIpv6(literal)
        else -> parseIpv4(literal)?.let(::isPrivateIpv4) ?: false
    }
}

private fun parseIpv4(text: String): IntArray? {
    val parts = text.split('.')
    if (parts.size != IPV4_OCTETS) return null
    val octets = parts.map { part ->
        if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return null
        part.toInt().takeIf { it <= MAX_OCTET } ?: return null
    }
    return octets.toIntArray()
}

private fun isPrivateIpv4(o: IntArray): Boolean = when {
    o[0] == 127 -> true
    o[0] == 10 -> true
    o[0] == 172 && o[1] in 16..31 -> true
    o[0] == 192 && o[1] == 168 -> true
    o[0] == 169 && o[1] == 254 -> true
    else -> false
}

private fun isPrivateIpv6(text: String): Boolean {
    val resolved = try {
        InetAddress.getByName(text)
    } catch (_: UnknownHostException) {
        return false
    }
    if (resolved is Inet4Address) return isPrivateIpv4(resolved.address.map { it.toInt() and 0xFF }.toIntArray())
    val b = resolved.address.map { it.toInt() and 0xFF }
    val isLoopback = b.take(15).all { it == 0 } && b[15] == 1
    val isLinkLocal = b[0] == 0xFE && (b[1] and 0xC0) == 0x80
    val isUniqueLocal = (b[0] and 0xFE) == 0xFC
    return isLoopback || isLinkLocal || isUniqueLocal
}
