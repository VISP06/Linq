package com.vishruth.linq.update

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.Clock
import com.vishruth.linq.platform.UriOpener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The persisted update preferences (implemented by the settings store; faked in tests). */
interface UpdateSettings {
    /** "Check for updates automatically", off by default. */
    val autoCheckUpdates: Flow<Boolean>

    /** When the last check started (epoch millis), or null if never. */
    val lastUpdateCheckMillis: Flow<Long?>

    /** The release tag whose "Update" pill the user dismissed, or null. */
    val dismissedUpdateTag: Flow<String?>

    suspend fun setAutoCheckUpdates(enabled: Boolean)

    suspend fun setLastUpdateCheckMillis(millis: Long)

    suspend fun setDismissedUpdateTag(tag: String)
}

/** What the update check is doing, for Settings and the top bar. */
sealed interface UpdateStatus {
    /** No check has run in this session. */
    data object Idle : UpdateStatus

    data object Checking : UpdateStatus

    data class Done(val result: UpdateCheckResult) : UpdateStatus
}

/**
 * Runs the optional update check, shared by Settings and the Today top bar. The network is used ONLY when [check]
 * is called (the user tapped "Check for updates") or, if the user turned "Check automatically" on, at most once per
 * [autoCheckIntervalMillis] when the app starts. "Get latest release" opens the link with [uriOpener] (browser or
 * system); the app never downloads or installs anything itself.
 */
class UpdateController(
    private val checker: UpdateChecker,
    private val settings: UpdateSettings,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val uriOpener: UriOpener,
    val platform: UpdatePlatform,
    val currentVersion: String,
    private val autoCheckIntervalMillis: Long = AUTO_CHECK_INTERVAL_MILLIS,
) : AppService {
    private val mutableStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = mutableStatus.asStateFlow()

    val autoCheck: StateFlow<Boolean> = settings.autoCheckUpdates.stateIn(scope, SharingStarted.Eagerly, false)
    val dismissedTag: StateFlow<String?> = settings.dismissedUpdateTag.stateIn(scope, SharingStarted.Eagerly, null)

    private var job: Job? = null

    /** App start: checks only if the user enabled automatic checks and the last check is old enough. */
    override suspend fun start() {
        if (!settings.autoCheckUpdates.first()) return
        val last = settings.lastUpdateCheckMillis.first()
        if (last != null && clock.nowMillis() - last < autoCheckIntervalMillis) return
        check()
    }

    override fun stop() {
        job?.cancel()
    }

    /** Starts a check unless one is running. Results land in [status]. */
    fun check() {
        if (job?.isActive == true) return
        mutableStatus.value = UpdateStatus.Checking
        job = scope.launch {
            settings.setLastUpdateCheckMillis(clock.nowMillis())
            mutableStatus.value = UpdateStatus.Done(checker.check())
        }
    }

    /** Opens the newest release's installer or page. Returns false when there is nothing to open or it failed. */
    fun openLatestRelease(): Boolean {
        val latest = latestOf(mutableStatus.value) ?: return uriOpener.open(GitHubReleaseUpdateChecker.RELEASES_PAGE)
        return uriOpener.open(latest.openUrl)
    }

    /** Hides the top bar's "Update" pill for this release tag (remembered across restarts). */
    fun dismiss(tag: String) {
        scope.launch { settings.setDismissedUpdateTag(tag) }
    }

    fun setAutoCheck(enabled: Boolean) {
        scope.launch { settings.setAutoCheckUpdates(enabled) }
    }

    companion object {
        const val AUTO_CHECK_INTERVAL_MILLIS = 24L * 60 * 60 * 1000

        /** The release a status knows about, or null (idle, checking, failed). */
        fun latestOf(status: UpdateStatus): LatestRelease? = when (val result = (status as? UpdateStatus.Done)?.result) {
            is UpdateCheckResult.Available -> result.latest
            is UpdateCheckResult.UpToDate -> result.latest
            is UpdateCheckResult.CannotCompare -> result.latest
            is UpdateCheckResult.Failed, null -> null
        }

        /** The release to advertise in the top bar: a newer one that the user has not dismissed. */
        fun pillRelease(status: UpdateStatus, dismissedTag: String?): LatestRelease? {
            val available = ((status as? UpdateStatus.Done)?.result as? UpdateCheckResult.Available)?.latest ?: return null
            return available.takeIf { it.tag != dismissedTag }
        }
    }
}
