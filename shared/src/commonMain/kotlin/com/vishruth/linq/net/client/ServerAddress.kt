package com.vishruth.linq.net.client

import com.vishruth.linq.core.Constants

/** Where the laptop's server can be reached. [host] is an IPv4 literal or a host name. */
data class ServerAddress(val host: String, val port: Int) {
    val baseUrl: String get() = "http://$host:$port"

    override fun toString(): String = "$host:$port"
}

enum class AddressError { BLANK, INVALID_HOST, INVALID_PORT, UNSUPPORTED_SCHEME }

sealed interface AddressParseResult {
    data class Valid(val address: ServerAddress) : AddressParseResult

    data class Invalid(val reason: AddressError) : AddressParseResult
}

/** Parses what the user typed in the "laptop address" and "port" fields. Pure, no network. */
object ServerAddressParser {
    private const val MAX_PORT = 65_535
    private const val MAX_HOST_LENGTH = 253
    private const val MAX_LABEL_LENGTH = 63
    private val labelPattern = Regex("[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?")
    private val numericHost = Regex("[0-9.]+")

    /**
     * Accepts `192.168.1.5`, `192.168.1.5:48721`, `http://192.168.1.5:48721/` and host names.
     * A port inside [hostText] wins over [portText]; a blank [portText] means [Constants.DEFAULT_PORT].
     */
    fun parse(hostText: String, portText: String = ""): AddressParseResult {
        var text = hostText.trim()
        if (text.isEmpty()) return invalid(AddressError.BLANK)
        val scheme = text.substringBefore("://", missingDelimiterValue = "")
        if (text.contains("://")) {
            if (!scheme.equals("http", ignoreCase = true)) return invalid(AddressError.UNSUPPORTED_SCHEME)
            text = text.substringAfter("://")
        }
        text = text.removeSuffix("/")
        val colons = text.count { it == ':' }
        if (text.isEmpty() || text.contains('/') || text.contains('@') || colons > 1) return invalid(AddressError.INVALID_HOST)

        val host: String
        val port: Int
        if (text.contains(':')) {
            host = text.substringBefore(':')
            port = parsePort(text.substringAfter(':')) ?: return invalid(AddressError.INVALID_PORT)
        } else {
            host = text
            port = if (portText.isBlank()) Constants.DEFAULT_PORT else parsePort(portText) ?: return invalid(AddressError.INVALID_PORT)
        }
        if (!isValidHost(host)) return invalid(AddressError.INVALID_HOST)
        return AddressParseResult.Valid(ServerAddress(host.lowercase(), port))
    }

    /** A port number 1..65535, or null. */
    fun parsePort(text: String): Int? {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 5 || !trimmed.all { it in '0'..'9' }) return null
        return trimmed.toInt().takeIf { it in 1..MAX_PORT }
    }

    fun isValidHost(host: String): Boolean {
        if (host.isEmpty() || host.length > MAX_HOST_LENGTH) return false
        if (numericHost.matches(host)) return isValidIpv4(host)
        return host.split('.').all { it.length <= MAX_LABEL_LENGTH && labelPattern.matches(it) }
    }

    private fun isValidIpv4(host: String): Boolean {
        val parts = host.split('.')
        return parts.size == 4 && parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.toInt() <= 255 && (part == "0" || !part.startsWith('0'))
        }
    }

    private fun invalid(reason: AddressError) = AddressParseResult.Invalid(reason)
}
