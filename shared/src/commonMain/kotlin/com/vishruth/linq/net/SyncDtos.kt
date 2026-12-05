package com.vishruth.linq.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An item on the wire. [source] and [type] are the enum names (`PHONE`, `TEXT`, ...). A tombstone has [deletedAt]
 * set and no [text]. File fields are added in M8/M9.
 */
@Serializable
data class ItemDto(
    val id: String,
    val createdAt: Long,
    val source: String,
    val type: String,
    val text: String? = null,
    val deletedAt: Long? = null,
    val syncSeq: Long? = null,
) {
    override fun toString(): String = "ItemDto(id=$id, type=$type, syncSeq=$syncSeq, deleted=${deletedAt != null})"
}

/** Body of `POST /items`. The server re-detects links and sets the source to PHONE. */
@Serializable
data class PostItemRequest(val id: String, val createdAt: Long, val type: String, val text: String) {
    override fun toString(): String = "PostItemRequest(id=$id, type=$type, length=${text.length})"
}

/** Answer of `POST /items` and `DELETE /items/{id}`: the sequence number of the stored change. */
@Serializable
data class PostItemResponse(val id: String, val syncSeq: Long)

/** Answer of `GET /items`. [hasMore] is true when items with a higher sequence than the last one exist. */
@Serializable
data class ItemsPage(val items: List<ItemDto>, val latestSeq: Long, val hasMore: Boolean)

/** Server -> phone messages on the WebSocket, tagged by `"type"`. */
@Serializable
sealed interface WsEvent {
    @Serializable
    @SerialName("item_created")
    data class ItemCreated(val item: ItemDto) : WsEvent

    @Serializable
    @SerialName("item_deleted")
    data class ItemDeleted(val id: String, val syncSeq: Long, val deletedAt: Long) : WsEvent

    @Serializable
    @SerialName("pong")
    data object Pong : WsEvent
}

/** Phone -> server messages on the WebSocket, tagged by `"type"`. */
@Serializable
sealed interface WsClientMessage {
    @Serializable
    @SerialName("ping")
    data object Ping : WsClientMessage
}
