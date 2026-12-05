package com.vishruth.linq.net.server

import com.vishruth.linq.core.Constants
import com.vishruth.linq.data.ApplyResult
import com.vishruth.linq.data.FileNameSanitizer
import com.vishruth.linq.data.MimeTypes
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.LinkDetector
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.net.SyncedTypes
import com.vishruth.linq.net.toDto
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post

private const val DEFAULT_PAGE_SIZE = 200
private const val MAX_PAGE_SIZE = 500
private const val MAX_FUTURE_MILLIS = 24L * 60 * 60 * 1000
internal val uuidPattern = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

/** `POST /items`, `GET /items` and `DELETE /items/{id}`. Must be inside an authenticated route. */
fun Route.itemRoutes(deps: ServerDependencies) {
    post(ApiPaths.ITEMS) {
        val request = call.receiveLimitedJson(PostItemRequest.serializer(), Constants.MAX_ITEM_JSON_BYTES)
        val item = request.validated(deps.clock.nowMillis())
        deps.items.get(item.id)?.let { existing ->
            if (existing.localOnly) throw ApiException(HttpStatusCode.Conflict, ErrorCodes.BAD_REQUEST)
            call.respond(HttpStatusCode.OK, PostItemResponse(existing.id, existing.syncSeq))
            return@post
        }
        if (item.isFile) {
            deps.items.insert(item)
            call.respond(HttpStatusCode.Created, PostItemResponse(item.id, syncSeq = null))
            return@post
        }
        val inserted = deps.items.applyRemote(item) == ApplyResult.INSERTED
        val stored = deps.items.get(item.id) ?: throw ApiException(HttpStatusCode.InternalServerError, ErrorCodes.INTERNAL_ERROR)
        if (inserted) deps.phoneItems.emit(listOf(stored))
        call.respond(HttpStatusCode.Created, PostItemResponse(stored.id, stored.syncSeq))
    }

    get(ApiPaths.ITEMS) {
        val params = call.request.queryParameters
        val afterSeq = params[ApiPaths.PARAM_AFTER_SEQ]?.let { it.toLongOrNull() ?: throw badRequest() } ?: 0L
        val limit = params[ApiPaths.PARAM_LIMIT]?.let { it.toIntOrNull() ?: throw badRequest() } ?: DEFAULT_PAGE_SIZE
        if (afterSeq < 0) throw badRequest()
        val latest = deps.items.latestSeq()
        val items = deps.items.itemsAfterSeq(afterSeq, limit.coerceIn(1, MAX_PAGE_SIZE))
        val lastSeq = items.lastOrNull()?.syncSeq ?: afterSeq
        call.respond(ItemsPage(items.map { it.toDto() }, latestSeq = latest, hasMore = lastSeq < latest))
    }

    delete("${ApiPaths.ITEMS}/{id}") {
        val id = call.parameters["id"]?.takeIf { uuidPattern.matches(it) } ?: throw badRequest()
        val existing = deps.items.get(id)?.takeIf { !it.localOnly }
            ?: throw ApiException(HttpStatusCode.NotFound, ErrorCodes.NOT_FOUND)
        if (!existing.isDeleted) deps.items.delete(id)
        val stored = deps.items.get(id) ?: throw ApiException(HttpStatusCode.NotFound, ErrorCodes.NOT_FOUND)
        val seq = stored.syncSeq ?: throw ApiException(HttpStatusCode.Conflict, ErrorCodes.BAD_REQUEST)
        call.respond(HttpStatusCode.OK, PostItemResponse(id, seq))
    }
}

/** Checks the request and builds the item to store. Throws [ApiException] for invalid input. */
private fun PostItemRequest.validated(nowMillis: Long): Item {
    val itemType = ItemType.entries.firstOrNull { it.name == type }
    if (itemType == null || itemType !in SyncedTypes.ALL) throw ApiException(HttpStatusCode.BadRequest, ErrorCodes.UNSUPPORTED_TYPE)
    if (!uuidPattern.matches(id) || createdAt < 0) throw badRequest()
    val base = Item(
        id = id.lowercase(),
        createdAt = if (createdAt > nowMillis + MAX_FUTURE_MILLIS) nowMillis else createdAt,
        source = DeviceSource.PHONE,
        type = itemType,
        syncStatus = SyncStatus.SYNCED,
    )
    return if (itemType in SyncedTypes.FILE_TYPES) base.withFileMetadata(this) else base.withText(text)
}

private fun Item.withText(text: String?): Item {
    if (text == null || text.isBlank()) throw badRequest()
    if (text.encodeToByteArray().size > Constants.MAX_TEXT_BYTES) {
        throw ApiException(HttpStatusCode.PayloadTooLarge, ErrorCodes.PAYLOAD_TOO_LARGE)
    }
    return copy(type = LinkDetector.typeOf(text), text = text)
}

/**
 * IMAGE and FILE metadata. The name is always required and sanitized. IMAGE needs an `image/` type (the bytes are
 * sniffed on upload); a FILE type is taken as sent but normalized, blank or invalid becoming octet-stream.
 */
private fun Item.withFileMetadata(request: PostItemRequest): Item {
    val name = request.fileName?.takeIf { it.isNotBlank() } ?: throw badRequest()
    val mime = if (type == ItemType.IMAGE) {
        val sent = request.mimeType?.lowercase()?.takeIf { it.isNotBlank() } ?: throw badRequest()
        if (!sent.startsWith("image/")) throw ApiException(HttpStatusCode.UnsupportedMediaType, ErrorCodes.UNSUPPORTED_MEDIA_TYPE)
        sent
    } else {
        MimeTypes.normalize(request.mimeType)
    }
    val size = request.sizeBytes ?: throw badRequest()
    if (size == 0L) throw ApiException(HttpStatusCode.BadRequest, ErrorCodes.EMPTY_FILE)
    if (size < 0) throw badRequest()
    if (size > Constants.MAX_FILE_BYTES) throw ApiException(HttpStatusCode.PayloadTooLarge, ErrorCodes.FILE_TOO_LARGE)
    if (request.text != null) throw badRequest()
    return copy(
        fileName = FileNameSanitizer.sanitize(name, mime),
        mimeType = mime,
        sizeBytes = size,
        fileStatus = FileStatus.MISSING,
    )
}

internal fun badRequest() = ApiException(HttpStatusCode.BadRequest, ErrorCodes.BAD_REQUEST)
