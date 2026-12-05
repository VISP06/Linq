package com.vishruth.linq.platform.discovery

import com.vishruth.linq.net.discovery.MdnsContract
import java.net.InetAddress
import javax.jmdns.JmDNS
import javax.jmdns.ServiceInfo

/**
 * One JmDNS instance per address (binding to every interface at once is unreliable on Windows with several
 * adapters), with one `_linq._tcp` service on it.
 */
class JmdnsRegistrar : MdnsRegistrar {
    override fun register(address: String, instanceName: String, port: Int, txt: Map<String, String>): MdnsRegistration {
        val jmdns = JmDNS.create(InetAddress.getByName(address), HOST_PREFIX + address.replace('.', '-'))
        try {
            jmdns.registerService(ServiceInfo.create("${MdnsContract.SERVICE_TYPE}.local.", instanceName, port, 0, 0, txt))
        } catch (e: Exception) {
            runCatching { jmdns.close() }
            throw e
        }
        return MdnsRegistration {
            runCatching { jmdns.unregisterAllServices() }
            runCatching { jmdns.close() }
        }
    }

    private companion object {
        const val HOST_PREFIX = "linq-"
    }
}
