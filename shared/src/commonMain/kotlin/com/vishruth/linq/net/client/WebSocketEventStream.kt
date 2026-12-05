package com.vishruth.linq.net.client

import com.vishruth.linq.net.ApiJson
import com.vishruth.linq.net.WsEvent
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.serialization.SerializationException

/** [EventStream] over a Ktor client WebSocket. Unknown or malformed messages are skipped. */
internal class WebSocketEventStream(private val session: DefaultClientWebSocketSession) : EventStream {
    override suspend fun receive(): WsEvent? {
        while (true) {
            val frame = session.incoming.receiveCatching().getOrNull() ?: return null
            if (frame !is Frame.Text) continue
            try {
                return ApiJson.json.decodeFromString(WsEvent.serializer(), frame.readText())
            } catch (_: SerializationException) {
                continue
            } catch (_: IllegalArgumentException) {
                continue
            }
        }
    }

    override suspend fun close() {
        session.close()
    }
}
