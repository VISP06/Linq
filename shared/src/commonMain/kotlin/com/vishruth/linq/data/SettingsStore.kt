package com.vishruth.linq.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vishruth.linq.update.UpdateSettings
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart

/**
 * Persistent app settings. Reads are Flows, writes are suspend functions. [systemReduceMotion] is the default of
 * [reduceMotion] until the user chooses (the phone passes "Android animations are off").
 */
class SettingsStore(
    private val dataStore: DataStore<Preferences>,
    private val defaultDeviceName: String,
    private val systemReduceMotion: () -> Boolean = { false },
    private val newId: () -> String = { Uuid.random().toString() },
) : SyncSettings, UpdateSettings {
    /** Stable id of this device. Generated on first use and never changes afterwards. */
    val deviceId: Flow<String> = dataStore.data
        .onStart { ensureDeviceId() }
        .mapNotNull { it[DEVICE_ID] }
        .distinctUntilChanged()

    val deviceName: Flow<String> = dataStore.data
        .map { it[DEVICE_NAME] ?: defaultDeviceName }
        .distinctUntilChanged()

    /** Null when this device is not paired. */
    val pairing: Flow<PairingInfo?> = dataStore.data
        .map { it.toPairingInfo() }
        .distinctUntilChanged()

    /** Desktop only: the stable id of this laptop's server, generated on first use and never changed. */
    val serverId: Flow<String> = dataStore.data
        .onStart { ensureServerId() }
        .mapNotNull { it[SERVER_ID] }
        .distinctUntilChanged()

    /** Desktop only: advertise this laptop on the local network (mDNS) so phones can find it. */
    val discoverable: Flow<Boolean> = dataStore.data
        .map { it[DISCOVERABLE] ?: DEFAULT_DISCOVERABLE }
        .distinctUntilChanged()

    /** The port the desktop server last bound to, or null if it never started. */
    val serverPort: Flow<Int?> = dataStore.data.map { it[SERVER_PORT] }.distinctUntilChanged()

    /** The laptop address and port last typed on the pairing screen (never the PIN), or null. */
    val lastServerInput: Flow<Pair<String, String>?> = dataStore.data
        .map { prefs -> prefs[LAST_HOST_INPUT]?.let { it to (prefs[LAST_PORT_INPUT] ?: "") } }
        .distinctUntilChanged()

    /** Highest server `syncSeq` this device has received. */
    val lastSyncCursor: Flow<Long> = dataStore.data.map { it[LAST_SYNC_CURSOR] ?: 0L }.distinctUntilChanged()

    val autoCopyIncoming: Flow<Boolean> = dataStore.data
        .map { it[AUTO_COPY_INCOMING] ?: DEFAULT_AUTO_COPY_INCOMING }
        .distinctUntilChanged()

    val captureClipboard: Flow<Boolean> = dataStore.data
        .map { it[CAPTURE_CLIPBOARD] ?: DEFAULT_CAPTURE_CLIPBOARD }
        .distinctUntilChanged()

    val startWithWindows: Flow<Boolean> = dataStore.data
        .map { it[START_WITH_WINDOWS] ?: DEFAULT_START_WITH_WINDOWS }
        .distinctUntilChanged()

    /** Phone only: start the sync service after the phone boots. */
    val startOnBoot: Flow<Boolean> = dataStore.data
        .map { it[START_ON_BOOT] ?: DEFAULT_START_ON_BOOT }
        .distinctUntilChanged()

    /** Phone only: the notification permission prompt was already shown (or declined), so do not ask again. */
    val notificationPromptDone: Flow<Boolean> = dataStore.data
        .map { it[NOTIFICATION_PROMPT_DONE] ?: false }
        .distinctUntilChanged()

    /** Appearance: draw every glass surface as the solid panel, without blur. Off by default. */
    val reduceTransparency: Flow<Boolean> = dataStore.data
        .map { it[REDUCE_TRANSPARENCY] ?: DEFAULT_REDUCE_TRANSPARENCY }
        .distinctUntilChanged()

    /** Appearance: no scale, hover, spring or crossfade animations. Until the user chooses it follows the system. */
    val reduceMotion: Flow<Boolean> = dataStore.data
        .map { it[REDUCE_MOTION] ?: systemReduceMotion() }
        .distinctUntilChanged()

    override val autoCheckUpdates: Flow<Boolean> = dataStore.data
        .map { it[AUTO_CHECK_UPDATES] ?: DEFAULT_AUTO_CHECK_UPDATES }
        .distinctUntilChanged()

    override val lastUpdateCheckMillis: Flow<Long?> = dataStore.data.map { it[LAST_UPDATE_CHECK] }.distinctUntilChanged()

    override val dismissedUpdateTag: Flow<String?> = dataStore.data.map { it[DISMISSED_UPDATE_TAG] }.distinctUntilChanged()

    /** Returns the device id, creating and saving it atomically if it does not exist yet. */
    suspend fun ensureDeviceId(): String {
        var id = ""
        dataStore.edit { prefs ->
            id = prefs[DEVICE_ID] ?: newId().also { prefs[DEVICE_ID] = it }
        }
        return id
    }

    /** Returns the server id, creating and saving it atomically if it does not exist yet. */
    suspend fun ensureServerId(): String {
        var id = ""
        dataStore.edit { prefs ->
            id = prefs[SERVER_ID] ?: newId().also { prefs[SERVER_ID] = it }
        }
        return id
    }

    suspend fun setDiscoverable(enabled: Boolean) {
        dataStore.edit { it[DISCOVERABLE] = enabled }
    }

    suspend fun setDeviceName(name: String) {
        dataStore.edit { it[DEVICE_NAME] = name }
    }

    suspend fun setPairing(info: PairingInfo) {
        dataStore.edit {
            it[PAIRING_HOST] = info.host
            it[PAIRING_PORT] = info.port
            it[PAIRING_TOKEN] = info.token
            it[PAIRING_PEER_NAME] = info.peerName
            val serverId = info.serverId
            if (serverId == null) it.remove(PAIRING_SERVER_ID) else it[PAIRING_SERVER_ID] = serverId
        }
    }

    suspend fun clearPairing() {
        dataStore.edit {
            it.remove(PAIRING_HOST)
            it.remove(PAIRING_PORT)
            it.remove(PAIRING_TOKEN)
            it.remove(PAIRING_PEER_NAME)
            it.remove(PAIRING_SERVER_ID)
        }
    }

    suspend fun setLastServerInput(host: String, port: String) {
        dataStore.edit {
            it[LAST_HOST_INPUT] = host
            it[LAST_PORT_INPUT] = port
        }
    }

    suspend fun setServerPort(port: Int) {
        dataStore.edit { it[SERVER_PORT] = port }
    }

    override suspend fun loadSyncCursor(): Long = lastSyncCursor.first()

    override suspend fun loadDeviceName(): String = deviceName.first()

    override suspend fun loadDeviceId(): String = ensureDeviceId()

    override suspend fun setLastSyncCursor(cursor: Long) {
        dataStore.edit { it[LAST_SYNC_CURSOR] = cursor }
    }

    suspend fun setAutoCopyIncoming(enabled: Boolean) {
        dataStore.edit { it[AUTO_COPY_INCOMING] = enabled }
    }

    suspend fun setCaptureClipboard(enabled: Boolean) {
        dataStore.edit { it[CAPTURE_CLIPBOARD] = enabled }
    }

    suspend fun setStartOnBoot(enabled: Boolean) {
        dataStore.edit { it[START_ON_BOOT] = enabled }
    }

    suspend fun setNotificationPromptDone() {
        dataStore.edit { it[NOTIFICATION_PROMPT_DONE] = true }
    }

    override suspend fun setAutoCheckUpdates(enabled: Boolean) {
        dataStore.edit { it[AUTO_CHECK_UPDATES] = enabled }
    }

    override suspend fun setLastUpdateCheckMillis(millis: Long) {
        dataStore.edit { it[LAST_UPDATE_CHECK] = millis }
    }

    override suspend fun setDismissedUpdateTag(tag: String) {
        dataStore.edit { it[DISMISSED_UPDATE_TAG] = tag }
    }
    suspend fun setReduceTransparency(enabled: Boolean) {
        dataStore.edit { it[REDUCE_TRANSPARENCY] = enabled }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        dataStore.edit { it[REDUCE_MOTION] = enabled }
    }

    suspend fun setStartWithWindows(enabled: Boolean) {
        dataStore.edit { it[START_WITH_WINDOWS] = enabled }
    }

    private fun Preferences.toPairingInfo(): PairingInfo? {
        val host = this[PAIRING_HOST] ?: return null
        val port = this[PAIRING_PORT] ?: return null
        val token = this[PAIRING_TOKEN] ?: return null
        val peerName = this[PAIRING_PEER_NAME] ?: return null
        return PairingInfo(host, port, token, peerName, this[PAIRING_SERVER_ID])
    }

    private companion object {
        const val DEFAULT_AUTO_COPY_INCOMING = true
        const val DEFAULT_CAPTURE_CLIPBOARD = true
        const val DEFAULT_START_WITH_WINDOWS = false
        const val DEFAULT_START_ON_BOOT = true
        const val DEFAULT_DISCOVERABLE = true
        const val DEFAULT_REDUCE_TRANSPARENCY = false

        /** The update check never runs on its own unless the user turns it on. */
        const val DEFAULT_AUTO_CHECK_UPDATES = false

        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val PAIRING_HOST = stringPreferencesKey("pairing_host")
        val PAIRING_PORT = intPreferencesKey("pairing_port")
        val PAIRING_TOKEN = stringPreferencesKey("pairing_token")
        val PAIRING_PEER_NAME = stringPreferencesKey("pairing_peer_name")
        val PAIRING_SERVER_ID = stringPreferencesKey("pairing_server_id")
        val SERVER_ID = stringPreferencesKey("server_id")
        val DISCOVERABLE = booleanPreferencesKey("discoverable")
        val SERVER_PORT = intPreferencesKey("server_port")
        val LAST_HOST_INPUT = stringPreferencesKey("last_host_input")
        val LAST_PORT_INPUT = stringPreferencesKey("last_port_input")
        val LAST_SYNC_CURSOR = longPreferencesKey("last_sync_cursor")
        val AUTO_COPY_INCOMING = booleanPreferencesKey("auto_copy_incoming")
        val CAPTURE_CLIPBOARD = booleanPreferencesKey("capture_clipboard")
        val START_WITH_WINDOWS = booleanPreferencesKey("start_with_windows")
        val START_ON_BOOT = booleanPreferencesKey("start_on_boot")
        val NOTIFICATION_PROMPT_DONE = booleanPreferencesKey("notification_prompt_done")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
        val DISMISSED_UPDATE_TAG = stringPreferencesKey("dismissed_update_tag")
    }
}
