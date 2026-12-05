package com.vishruth.linq.net.server

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Constants
import com.vishruth.linq.data.FileTooLargeException
import com.vishruth.linq.data.FileWriter
import com.vishruth.linq.data.ImageHeader
import com.vishruth.linq.data.MimeTypes
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.net.ApiPaths
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.PostItemResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.server.request.contentLength
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.discard
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.Source

private const val CHUNK_BYTES = 64 * 1024
private const val ID_PARAM = "id"

/**
 * `PUT /items/{id}/file` and `GET /items/{id}/file`. Must be inside an authenticated route.
 * Bodies are streamed in chunks; nothing is held in memory. These routes have their own 25 MB limit and are not
 * subject to the JSON body limit.
 */
fun Route.fileRoutes(deps: ServerDependencies) {
    put("${ApiPaths.ITEMS}/{$ID_PARAM}/file") { receiveFile(deps) }
    get("${ApiPaths.ITEMS}/{$ID_PARAM}/file") { sendFile(deps) }
}

private suspend fun RoutingContext.receiveFile(deps: ServerDependencies) {
    val item = fileItem(deps)
    if (item.fileStatus == FileStatus.READY) {
        call.receiveChannel().discard(Constants.MAX_FILE_BYTES + 1)
        call.respond(PostItemResponse(item.id, item.syncSeq))
        return
    }
    val declared = item.sizeBytes ?: throw badRequest()
    val contentLength = call.request.contentLength()
    if (contentLength != null && (contentLength > Constants.MAX_FILE_BYTES || contentLength > declared)) throw fileTooLarge()
    if (!deps.files.hasSpaceFor(declared)) throw ApiException(HttpStatusCode.InsufficientStorage, ErrorCodes.INSUFFICIENT_STORAGE)

    val writer = when (val opened = deps.files.openWriter(item.id, item.fileName ?: "file", item.mimeType, declared)) {
        is AppResult.Success -> opened.value
        is AppResult.Failure -> throw ApiException(HttpStatusCode.InternalServerError, ErrorCodes.INTERNAL_ERROR)
    }
    copyBody(writer)
    if (writer.bytesWritten != declared) {
        writer.abort()
        throw ApiException(HttpStatusCode.BadRequest, ErrorCodes.INCOMPLETE_UPLOAD)
    }
    val stored = when (val committed = writer.commit()) {
        is AppResult.Success -> committed.value
        is AppResult.Failure -> throw ApiException(HttpStatusCode.InternalServerError, ErrorCodes.INTERNAL_ERROR)
    }
    val mimeType = if (item.type == ItemType.IMAGE) {
        val info = deps.files.imageInfo(stored.relativePath)
        if (info == null || info.pixels > ImageHeader.MAX_PIXELS) {
            deps.files.delete(stored.relativePath)
            throw ApiException(HttpStatusCode.UnsupportedMediaType, ErrorCodes.UNSUPPORTED_MEDIA_TYPE)
        }
        info.format.mimeType
    } else {
        item.mimeType
    }

    if (item.type == ItemType.IMAGE) deps.files.thumbnailFor(stored.relativePath)
    val seq = deps.items.markFileReady(item.id, stored.relativePath, stored.sizeBytes, mimeType)
    if (seq == null) {
        val current = deps.items.get(item.id)
        if (current == null || current.isDeleted) {
            deps.files.delete(stored.relativePath)
            throw ApiException(HttpStatusCode.Gone, ErrorCodes.GONE)
        }
        call.respond(PostItemResponse(current.id, current.syncSeq))
        return
    }
    deps.items.get(item.id)?.let { deps.phoneItems.emit(listOf(it)) }
    call.respond(PostItemResponse(item.id, seq))
}

/** Streams the request body into [writer]; aborts it (deleting the partial file) on any failure. */
private suspend fun RoutingContext.copyBody(writer: FileWriter) {
    val channel = call.receiveChannel()
    val buffer = ByteArray(CHUNK_BYTES)
    try {
        while (true) {
            val read = channel.readAvailable(buffer, 0, buffer.size)
            if (read == -1) break
            if (read > 0) writer.write(buffer, 0, read)
        }
    } catch (_: FileTooLargeException) {
        throw fileTooLarge()
    } catch (e: CancellationException) {
        withContext(NonCancellable) { writer.abort() }
        throw e
    } catch (e: Exception) {
        writer.abort()
        throw e
    }
}

private suspend fun RoutingContext.sendFile(deps: ServerDependencies) {
    val item = fileItem(deps)
    val path = item.localPath?.takeIf { item.fileStatus == FileStatus.READY } ?: throw notFound()
    val size = deps.files.sizeOf(path) ?: throw notFound()
    val source = when (val opened = deps.files.open(path)) {
        is AppResult.Success -> opened.value
        is AppResult.Failure -> throw notFound()
    }
    call.response.header(HttpHeaders.ContentDisposition, attachmentHeader(item.fileName ?: "file"))
    call.response.header("X-Content-Type-Options", "nosniff")
    call.respond(SourceContent(source, responseContentType(item), size))
}

/**
 * IMAGE: the sniffed image type. FILE: always octet-stream (a browser or client must not render it), except PDF,
 * which keeps its type. The real type of a FILE travels in the item's metadata.
 */
private fun responseContentType(item: Item): ContentType {
    val stored = item.mimeType?.let { runCatching { ContentType.parse(it) }.getOrNull() }
    return when {
        item.type == ItemType.IMAGE -> stored ?: ContentType.Application.OctetStream
        item.mimeType == MimeTypes.PDF -> ContentType.Application.Pdf
        else -> ContentType.Application.OctetStream
    }
}

/** The live, non-local IMAGE/FILE item named by the `{id}` path parameter. 404 if unknown, 410 if deleted. */
private suspend fun RoutingContext.fileItem(deps: ServerDependencies): Item {
    val id = call.parameters[ID_PARAM]?.takeIf { uuidPattern.matches(it) }?.lowercase() ?: throw badRequest()
    val item = deps.items.get(id)?.takeIf { !it.localOnly } ?: throw notFound()
    if (item.isDeleted) throw ApiException(HttpStatusCode.Gone, ErrorCodes.GONE)
    if (!item.isFile) throw badRequest()
    return item
}

/** Streams a stored file to the client in chunks and closes it afterwards. */
private class SourceContent(
    private val source: Source,
    override val contentType: ContentType,
    override val contentLength: Long,
) : OutgoingContent.WriteChannelContent() {
    override suspend fun writeTo(channel: ByteWriteChannel) {
        val buffer = ByteArray(CHUNK_BYTES)
        try {
            while (true) {
                val read = withContext(Dispatchers.IO) { source.readAtMostTo(buffer, 0, buffer.size) }
                if (read == -1) break
                channel.writeFully(buffer, 0, read)
            }
        } finally {
            source.close()
        }
    }
}


private fun notFound() = ApiException(HttpStatusCode.NotFound, ErrorCodes.NOT_FOUND)

private fun fileTooLarge() = ApiException(HttpStatusCode.PayloadTooLarge, ErrorCodes.FILE_TOO_LARGE)
