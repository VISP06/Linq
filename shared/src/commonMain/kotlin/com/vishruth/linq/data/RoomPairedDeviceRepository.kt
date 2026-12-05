package com.vishruth.linq.data

import com.vishruth.linq.model.PairedDevice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomPairedDeviceRepository(private val dao: PairedDeviceDao) : PairedDeviceRepository {
    override suspend fun pair(deviceId: String, deviceName: String, tokenHash: String, nowMillis: Long) {
        dao.upsert(PairedDevice(deviceId, deviceName, tokenHash, pairedAt = nowMillis, lastSeenAt = nowMillis).toEntity())
    }

    override suspend fun getAll(): List<PairedDevice> = dao.getAll().map { it.toDomain() }

    override fun observeAll(): Flow<List<PairedDevice>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun remove(deviceId: String): Boolean = dao.delete(deviceId) > 0

    override suspend fun touch(deviceId: String, nowMillis: Long) {
        dao.updateLastSeen(deviceId, nowMillis)
    }

    override suspend fun rename(deviceId: String, deviceName: String): Boolean = dao.rename(deviceId, deviceName) > 0
}
