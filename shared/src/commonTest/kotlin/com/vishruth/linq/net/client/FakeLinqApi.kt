package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse

/** Scriptable [LinqApi]. Each call returns the matching `next...` value and is recorded. */
class FakeLinqApi : LinqApi {
    var nextHealth: AppResult<HealthResponse> = AppResult.Success(HealthResponse(version = "0.1.0", deviceName = "LAPTOP"))
    var nextPair: AppResult<PairResponse> = AppResult.Success(PairResponse("token-1", "LAPTOP"))
    var nextMe: AppResult<MeResponse> = AppResult.Success(MeResponse("LAPTOP", "phone"))
    var nextUnpair: AppResult<Unit> = AppResult.Success(Unit)

    val calls = mutableListOf<String>()
    var lastPair: Triple<String, String, String>? = null

    override suspend fun health(): AppResult<HealthResponse> = nextHealth.also { calls += "health" }

    override suspend fun pair(pin: String, deviceId: String, deviceName: String): AppResult<PairResponse> {
        calls += "pair"
        lastPair = Triple(pin, deviceId, deviceName)
        return nextPair
    }

    override suspend fun me(): AppResult<MeResponse> = nextMe.also { calls += "me" }

    override suspend fun unpair(): AppResult<Unit> = nextUnpair.also { calls += "unpair" }
}

/** A [LinqApiFactory] that always returns [api] and records the addresses and tokens it was asked for. */
class FakeLinqApiFactory(val api: FakeLinqApi = FakeLinqApi()) : LinqApiFactory {
    val created = mutableListOf<Pair<ServerAddress, String?>>()

    override fun create(address: ServerAddress, token: String?): LinqApi {
        created += address to token
        return api
    }
}
