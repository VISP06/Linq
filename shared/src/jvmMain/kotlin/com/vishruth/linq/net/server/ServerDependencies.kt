package com.vishruth.linq.net.server

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.Logger
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.data.PairedDeviceRepository

/**
 * Everything the server routes need. [isAddressAllowed] decides from the source IP whether a request is served;
 * tests replace it to simulate other networks.
 */
class ServerDependencies(
    val deviceName: suspend () -> String,
    val pairing: PairingManager,
    val devices: PairedDeviceRepository,
    val items: ItemRepository,
    val files: FileStore,
    val connectedPhones: ConnectedPhones,
    val phoneItems: PhoneItemEvents = PhoneItemEvents(),
    val clock: Clock,
    val logger: Logger = ConsoleLogger,
    val isAddressAllowed: (String) -> Boolean = ::isPrivateAddress,
    val pairRateLimiter: RateLimiter = RateLimiter(clock, PAIR_MAX_REQUESTS_PER_MINUTE, PAIR_RATE_WINDOW_MILLIS),
) {
    companion object {
        const val PAIR_MAX_REQUESTS_PER_MINUTE = 20
        const val PAIR_RATE_WINDOW_MILLIS = 60_000L
    }
}
