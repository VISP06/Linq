package com.vishruth.linq.data

import com.vishruth.linq.model.PairedDevice
import kotlinx.coroutines.flow.Flow

/** Phones that paired with this desktop. Only the hash of a token is ever stored. */
interface PairedDeviceRepository {
    /** Saves the device. Pairing the same [deviceId] again replaces its name and token hash. */
    suspend fun pair(deviceId: String, deviceName: String, tokenHash: String, nowMillis: Long)

    suspend fun getAll(): List<PairedDevice>

    fun observeAll(): Flow<List<PairedDevice>>

    /** Removes the device, which revokes its token. Returns false if it was not paired. */
    suspend fun remove(deviceId: String): Boolean

    suspend fun touch(deviceId: String, nowMillis: Long)

    /** Updates the name shown for a paired device. Returns false if it is not paired. */
    suspend fun rename(deviceId: String, deviceName: String): Boolean
}
