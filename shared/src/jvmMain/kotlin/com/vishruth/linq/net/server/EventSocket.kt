package com.vishruth.linq.net.server

import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.info
import com.vishruth.linq.model.Item
import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.WsClientMessage
import com.vishruth.linq.net.WsEvent
import com.vishruth.linq.net.toDto
import io.ktor.server.auth.principal
import io.ktor.server.routing.Route
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerializationException

private const val EVENT_PAGE_SIZE = 200
private const val SEND_TIMEOUT_MILLIS = 10_000L
private const val TAG = "Events"

/**
 * `WS /ws`: pushes every change with a sequence above the session's cursor to the phone, in sequence order.
 * The cursor starts at the latest sequence when the socket opens; the phone pulls older changes over HTTP.
 * Must be inside an authenticated route, so a bad token is refused with 401 before the upgrade.
 */
fun Route.eventSocket(deps: ServerDependencies) {
    webSocket(ApiPaths.WS) {
        val principal = call.principal<DevicePrincipal>()
            ?: return@webSocket close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, ErrorCodes.UNAUTHORIZED))
        validDeviceName(call.request.headers[ApiPaths.HEADER_DEVICE_NAME])
            ?.takeIf { it != principal.deviceName }
            ?.let { deps.devices.rename(principal.deviceId, it) }

        deps.connectedPhones.opened(principal.deviceId)
        deps.logger.info(TAG, "Phone connected id=${principal.deviceId}")
        try {
            val sender = launch { sendChanges(deps, startSeq = deps.items.latestSeq()) }
            val revocation = launch {
                deps.connectedPhones.revoked.first { it == principal.deviceId }
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, ErrorCodes.UNAUTHORIZED))
            }
            receiveMessages()
            sender.cancel()
            revocation.cancel()
        } finally {
            deps.connectedPhones.closed(principal.deviceId)
            deps.logger.info(TAG, "Phone disconnected id=${principal.deviceId}")
        }
    }
}

private suspend fun DefaultWebSocketServerSession.sendChanges(deps: ServerDependencies, startSeq: Long) {
    var cursor = startSeq
    deps.items.observeLatestSeq().conflate().collect { latest ->
        while (cursor < latest) {
            val page = deps.items.itemsAfterSeq(cursor, EVENT_PAGE_SIZE)
            if (page.isEmpty()) break
            for (item in page) {
                val seq = item.syncSeq ?: continue
                if (!sendWithin(item.toEvent())) return@collect
                cursor = seq
            }
        }
    }
}

/** Sends one event, or closes the session when the phone does not take it in time (a stuck or slow client). */
private suspend fun DefaultWebSocketServerSession.sendWithin(event: WsEvent): Boolean = try {
    withTimeout(SEND_TIMEOUT_MILLIS) { send(Frame.Text(ApiJson.json.encodeToString(WsEvent.serializer(), event))) }
    true
} catch (_: TimeoutCancellationException) {
    close(CloseReason(CloseReason.Codes.TRY_AGAIN_LATER, "too slow"))
    false
}

private suspend fun DefaultWebSocketServerSession.receiveMessages() {
    for (frame in incoming) {
        if (frame !is Frame.Text) continue
        val message = try {
            ApiJson.json.decodeFromString(WsClientMessage.serializer(), frame.readText())
        } catch (_: SerializationException) {
            continue
        }
        when (message) {
            WsClientMessage.Ping -> sendWithin(WsEvent.Pong)
        }
    }
}

/** The trimmed name if it is usable (non-blank, at most 40 characters, no control characters), else null. */
private fun validDeviceName(raw: String?): String? = raw?.trim()
    ?.takeIf { it.isNotEmpty() && it.length <= Constants.MAX_DEVICE_NAME_LENGTH && it.none(Char::isISOControl) }

private fun Item.toEvent(): WsEvent {
    val deleted = deletedAt
    val seq = syncSeq
    return if (deleted != null && seq != null) WsEvent.ItemDeleted(id, seq, deleted) else WsEvent.ItemCreated(toDto())
}
