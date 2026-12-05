package com.vishruth.linq.platform.discovery

import com.vishruth.linq.net.discovery.MdnsContract
import com.vishruth.linq.net.discovery.ResolvedService
import com.vishruth.linq.net.server.LocalAddresses
import java.net.InetAddress
import javax.jmdns.JmDNS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Assume.assumeTrue

/**
 * Real multicast on this machine: a JmDNS advertiser and a JmDNS browser in one JVM. Opt-in, because CI machines
 * and some networks block multicast: run with `.\gradlew.bat :shared:jvmTest -Plinq.mdns.tests=true`.
 */
class JmdnsLoopbackTest {
    @Test
    fun anAnnouncedServerIsFoundAndParses() {
        assumeTrue("mDNS loopback test is opt-in (-Plinq.mdns.tests=true)", System.getProperty("linq.mdns.tests") == "true")
        val address = LocalAddresses.find().firstOrNull()
        assumeTrue("no private IPv4 address on this machine", address != null)
        val host = requireNotNull(address)
        val id = "6f1c2b9a-3d4e-4f5a-8b6c-7d8e9f0a1b2c"
        val registration = JmdnsRegistrar().register(host, "LoopbackTest", 48799, MdnsContract.txt(id, "LoopbackTest"))
        val browser = JmDNS.create(InetAddress.getByName(host), "linq-browser")
        try {
            val info = assertNotNull(
                browser.list("${MdnsContract.SERVICE_TYPE}.local.", BROWSE_TIMEOUT_MILLIS).firstOrNull { it.name == "LoopbackTest" },
                "nothing found: multicast may be blocked on this machine (firewall)",
            )
            val resolved = ResolvedService(
                instanceName = info.name,
                addresses = info.inet4Addresses.mapNotNull { it.hostAddress },
                port = info.port,
                txt = info.propertyNames.toList().associateWith { info.getPropertyString(it) },
            )
            val server = assertNotNull(MdnsContract.parse(resolved, emptyList()), "parsed from $resolved")
            assertEquals(id, server.serverId)
            assertEquals(48799, server.port)
            assertEquals("LoopbackTest", server.name)
            assertEquals(host, server.host)
        } finally {
            browser.close()
            registration.close()
        }
    }

    private companion object {
        const val BROWSE_TIMEOUT_MILLIS = 6_000L
    }
}
