package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse

/** The laptop's HTTP API as seen by the phone. Failures carry an [ApiError]. */
interface LinqApi {
    suspend fun health(): AppResult<HealthResponse>

    suspend fun pair(pin: String, deviceId: String, deviceName: String): AppResult<PairResponse>

    suspend fun me(): AppResult<MeResponse>

    /** Revokes this phone's token on the laptop. */
    suspend fun unpair(): AppResult<Unit>
}

/** Creates an API client for one laptop address, with an optional bearer token. */
fun interface LinqApiFactory {
    fun create(address: ServerAddress, token: String?): LinqApi
}
