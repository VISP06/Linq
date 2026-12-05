package com.vishruth.linq.net.discovery

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A [DiscoveryService] whose results the test sets in [visible]; they show while [running]. */
class FakeDiscoveryService(initial: List<DiscoveredServer> = emptyList()) : DiscoveryService {
    val visible = MutableStateFlow(initial)
    private val shown = MutableStateFlow<List<DiscoveredServer>>(emptyList())
    override val servers: StateFlow<List<DiscoveredServer>> = shown.asStateFlow()
    var running = false
        private set
    var starts = 0
        private set

    override fun start() {
        running = true
        starts++
        shown.value = visible.value
    }

    override fun stop() {
        running = false
        shown.value = emptyList()
    }

    /** Pushes a new result list while running. */
    fun update(servers: List<DiscoveredServer>) {
        visible.value = servers
        if (running) shown.value = servers
    }
}
