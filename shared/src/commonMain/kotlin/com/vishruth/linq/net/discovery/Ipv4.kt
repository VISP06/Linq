package com.vishruth.linq.net.discovery

/** Small IPv4 helpers for discovery (literal addresses only, never DNS). */
object Ipv4 {
    private const val OCTETS = 4
    private const val MAX_OCTET = 255
    private const val BITS = 32

    /** The address as an unsigned 32-bit number, or null when [text] is not a dotted IPv4 literal. */
    fun parse(text: String): Long? {
        val parts = text.trim().split('.')
        if (parts.size != OCTETS) return null
        var value = 0L
        for (part in parts) {
            if (part.isEmpty() || part.length > 3 || !part.all { it in '0'..'9' }) return null
            val octet = part.toInt()
            if (octet > MAX_OCTET) return null
            value = (value shl 8) or octet.toLong()
        }
        return value
    }

    /** 10/8, 172.16/12 or 192.168/16. */
    fun isRfc1918(text: String): Boolean {
        val value = parse(text) ?: return false
        return inRange(value, "10.0.0.0", 8) || inRange(value, "172.16.0.0", 12) || inRange(value, "192.168.0.0", 16)
    }

    fun isLinkLocal(text: String): Boolean = parse(text)?.let { inRange(it, "169.254.0.0", 16) } ?: false

    fun isLoopback(text: String): Boolean = parse(text)?.let { inRange(it, "127.0.0.0", 8) } ?: false

    /** True when [a] and [b] share the first [prefixLength] bits. */
    fun sameSubnet(a: String, b: String, prefixLength: Int): Boolean {
        val x = parse(a) ?: return false
        val y = parse(b) ?: return false
        if (prefixLength !in 1..BITS) return false
        val mask = (0xFFFFFFFFL shl (BITS - prefixLength)) and 0xFFFFFFFFL
        return (x and mask) == (y and mask)
    }

    private fun inRange(value: Long, base: String, prefixLength: Int): Boolean =
        sameSubnet(format(value), base, prefixLength)

    private fun format(value: Long): String =
        (0 until OCTETS).joinToString(".") { ((value shr (8 * (OCTETS - 1 - it))) and 0xFF).toString() }
}
