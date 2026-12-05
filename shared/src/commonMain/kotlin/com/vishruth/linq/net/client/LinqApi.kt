package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.net.WsEvent

/** The laptop's HTTP API as seen by the phone. Failures carry an [ApiError]. */
interface LinqApi {
    suspend fun health(): AppResult<HealthResponse>

    suspend fun pair(pin: String, deviceId: String, deviceName: String): AppResult<PairResponse>

    suspend fun me(): AppResult<MeResponse>

    /** Revokes this phone's token on the laptop. */
    suspend fun unpair(): AppResult<Unit>

    /** Items and tombstones with `syncSeq > afterSeq`, in sequence order. */
    suspend fun items(afterSeq: Long, limit: Int): AppResult<ItemsPage>

    suspend fun postItem(request: PostItemRequest): AppResult<PostItemResponse>

    /** Tombstones the item on the laptop. An unknown id fails with `ApiError.Server("not_found")`. */
    suspend fun deleteItem(id: String): AppResult<PostItemResponse>

    /** Opens the event WebSocket, sending [deviceName] so the laptop shows the current name. */
    suspend fun openEvents(deviceName: String?): AppResult<EventStream>
}

/** An open event WebSocket. */
interface EventStream {
    /** The next event, or null once the connection has closed (including a missed ping timeout). */
    suspend fun receive(): WsEvent?

    suspend fun close()
}

/** Creates an API client for one laptop address, with an optional bearer token. */
fun interface LinqApiFactory {
    fun create(address: ServerAddress, token: String?): LinqApi
}
