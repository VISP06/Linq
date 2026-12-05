package com.vishruth.linq.platform.discovery

/** One announced service on one local address. [close] unregisters it; it may block, so call it off the UI thread. */
fun interface MdnsRegistration {
    fun close()
}

/** Announces services on the network. The real one uses JmDNS; tests use a fake. Calls block. */
fun interface MdnsRegistrar {
    /** Announces [instanceName] on [address] (an IPv4 literal) at [port] with [txt]. Throws on failure. */
    fun register(address: String, instanceName: String, port: Int, txt: Map<String, String>): MdnsRegistration
}
