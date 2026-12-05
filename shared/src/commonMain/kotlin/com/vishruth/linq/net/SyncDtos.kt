package com.vishruth.linq.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An item on the wire. [source] and [type] are the enum names (`PHONE`, `TEXT`, ...). A tombstone has [deletedAt]
 * set and no content. IMAGE/FILE items carry [fileName], [mimeType] and [sizeBytes]; their bytes are transferred
 * separately with `PUT`/`GET /items/{id}/file`.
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
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
) {
    override fun toString(): String = "ItemDto(id=$id, type=$type, syncSeq=$syncSeq, deleted=${deletedAt != null})"
}

/**
 * Body of `POST /items`. TEXT/LINK items carry [text] (the server re-detects links). IMAGE items carry
 * [fileName], [mimeType] and [sizeBytes]; their bytes follow with `PUT /items/{id}/file`. The source is PHONE.
 */
@Serializable
data class PostItemRequest(
    val id: String,
    val createdAt: Long,
    val type: String,
    val text: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
) {
    override fun toString(): String = "PostItemRequest(id=$id, type=$type, length=${text?.length}, size=$sizeBytes)"
}

/**
 * Answer of `POST /items`, `PUT /items/{id}/file` and `DELETE /items/{id}`: the sequence number of the stored
 * change. Null after posting an image whose bytes have not been uploaded yet.
 */
@Serializable
data class PostItemResponse(val id: String, val syncSeq: Long? = null)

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
