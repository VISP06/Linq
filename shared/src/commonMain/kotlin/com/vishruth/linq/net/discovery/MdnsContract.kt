package com.vishruth.linq.net.discovery

import kotlin.uuid.Uuid

/** A resolved mDNS service before validation: what NsdManager or JmDNS reports. */
data class ResolvedService(
    val instanceName: String,
    val addresses: List<String>,
    val port: Int,
    val txt: Map<String, String>,
)

/**
 * The `_linq._tcp` record (see docs/PROTOCOL.md): instance name = the laptop name (sanitized, at most 40
 * characters), port = the server port, TXT `v=1`, `id=<serverId>`, `name=<laptop name>`. Nothing secret is ever
 * advertised.
 */
object MdnsContract {
    const val SERVICE_TYPE = "_linq._tcp"
    const val VERSION = "1"
    const val KEY_VERSION = "v"
    const val KEY_ID = "id"
    const val KEY_NAME = "name"
    const val MAX_NAME_LENGTH = 40
    private const val FALLBACK_NAME = "Linq"

    /** The laptop name as instance name: control characters and dots removed, trimmed, at most 40 characters. */
    fun instanceName(laptopName: String): String =
        laptopName.filterNot { it.isISOControl() || it == '.' }.trim().take(MAX_NAME_LENGTH).trim().ifEmpty { FALLBACK_NAME }

    fun txt(serverId: String, laptopName: String): Map<String, String> =
        mapOf(KEY_VERSION to VERSION, KEY_ID to serverId, KEY_NAME to instanceName(laptopName))

    /**
     * Validates a resolved record: the version must be 1, the id a UUID, and at least one address a private
     * (RFC 1918) IPv4 address; IPv6 and link-local addresses are ignored. The host is picked with [chooseHost].
     * Returns null for anything else.
     */
    fun parse(service: ResolvedService, phoneNetworks: List<LocalNetwork>): DiscoveredServer? {
        if (service.txt[KEY_VERSION] != VERSION) return null
        val id = service.txt[KEY_ID]?.trim()?.lowercase() ?: return null
        if (Uuid.parseOrNull(id) == null) return null
        if (service.port !in 1..MAX_PORT) return null
        val ipv4 = service.addresses.map { it.trim() }.filter { Ipv4.parse(it) != null && !Ipv4.isLinkLocal(it) }
        val host = chooseHost(ipv4, phoneNetworks) ?: return null
        val name = instanceName(service.txt[KEY_NAME] ?: service.instanceName)
        return DiscoveredServer(serverId = id, name = name, host = host, port = service.port, version = VERSION)
    }

    private const val MAX_PORT = 65_535
}
