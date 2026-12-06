package com.vishruth.linq.update

import com.vishruth.linq.core.Clock
import com.vishruth.linq.platform.UriOpener
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** In-memory [UpdateSettings] for tests. */
class FakeUpdateSettings(autoCheck: Boolean = false, lastCheck: Long? = null, dismissed: String? = null) : UpdateSettings {
    override val autoCheckUpdates = MutableStateFlow(autoCheck)
    override val lastUpdateCheckMillis = MutableStateFlow(lastCheck)
    override val dismissedUpdateTag = MutableStateFlow(dismissed)

    override suspend fun setAutoCheckUpdates(enabled: Boolean) {
        autoCheckUpdates.value = enabled
    }

    override suspend fun setLastUpdateCheckMillis(millis: Long) {
        lastUpdateCheckMillis.value = millis
    }

    override suspend fun setDismissedUpdateTag(tag: String) {
        dismissedUpdateTag.value = tag
    }
}

/** Records opened links. */
class RecordingUriOpener(var succeeds: Boolean = true) : UriOpener {
    val opened = mutableListOf<String>()

    override fun open(uri: String): Boolean {
        opened += uri
        return succeeds
    }
}

fun release(tag: String = "v1.2.0", openUrl: String = "https://github.com/VISP06/Linq/releases/download/$tag/Linq-android.apk") =
    LatestRelease(tag, SemanticVersion.parse(tag), "https://github.com/VISP06/Linq/releases/tag/$tag", openUrl, "Linq-android.apk", null)

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateControllerTest {
    private var now = 10L * 24 * 60 * 60 * 1000
    private var checks = 0
    private var nextResult: UpdateCheckResult = UpdateCheckResult.Available(release())
    private val opener = RecordingUriOpener()

    private fun TestScope.controller(settings: UpdateSettings = FakeUpdateSettings(), checker: UpdateChecker? = null) = UpdateController(
        checker = checker ?: UpdateChecker { checks++; nextResult },
        settings = settings,
        clock = Clock { now },
        scope = backgroundScope,
        uriOpener = opener,
        platform = UpdatePlatform.ANDROID,
        currentVersion = "1.0.1",
    )

    @Test
    fun nothingIsCheckedAtStartUnlessTheUserTurnedItOn() = runTest {
        controller().start()
        runCurrent()
        assertEquals(0, checks, "no network call by default")
    }

    @Test
    fun autoCheckRunsAtMostOncePerDay() = runTest {
        val settings = FakeUpdateSettings(autoCheck = true, lastCheck = now - 60 * 60 * 1000)
        controller(settings).start()
        runCurrent()
        assertEquals(0, checks, "the last check was an hour ago")

        settings.lastUpdateCheckMillis.value = now - UpdateController.AUTO_CHECK_INTERVAL_MILLIS
        controller(settings).start()
        runCurrent()
        assertEquals(1, checks)
        assertEquals(now, settings.lastUpdateCheckMillis.value)

        controller(FakeUpdateSettings(autoCheck = true, lastCheck = null)).start()
        runCurrent()
        assertEquals(2, checks, "never checked before")
    }

    @Test
    fun aManualCheckGoesFromCheckingToItsResult() = runTest {
        val gate = CompletableDeferred<Unit>()
        val updates = controller(checker = UpdateChecker { gate.await(); checks++; nextResult })
        assertEquals(UpdateStatus.Idle, updates.status.value)
        updates.check()
        runCurrent()
        assertEquals(UpdateStatus.Checking, updates.status.value)
        updates.check()
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, checks, "a second tap while checking does not start another request")
        assertIs<UpdateCheckResult.Available>(assertIs<UpdateStatus.Done>(updates.status.value).result)
    }

    @Test
    fun theUpdatePillHidesForTheDismissedTagOnly() = runTest {
        val settings = FakeUpdateSettings()
        val updates = controller(settings)
        updates.check()
        runCurrent()
        assertEquals("v1.2.0", UpdateController.pillRelease(updates.status.value, updates.dismissedTag.value)?.tag)
        updates.dismiss("v1.2.0")
        runCurrent()
        assertEquals("v1.2.0", settings.dismissedUpdateTag.value, "remembered across restarts")
        assertNull(UpdateController.pillRelease(updates.status.value, updates.dismissedTag.value))

        nextResult = UpdateCheckResult.Available(release("v1.3.0"))
        updates.check()
        runCurrent()
        assertEquals("v1.3.0", UpdateController.pillRelease(updates.status.value, updates.dismissedTag.value)?.tag, "a newer release shows again")
    }

    @Test
    fun noPillWhenUpToDateOrFailed() = runTest {
        assertNull(UpdateController.pillRelease(UpdateStatus.Done(UpdateCheckResult.UpToDate(release("v1.0.1"))), null))
        assertNull(UpdateController.pillRelease(UpdateStatus.Done(UpdateCheckResult.Failed(UpdateFailure.OFFLINE)), null))
        assertNull(UpdateController.pillRelease(UpdateStatus.Checking, null))
    }

    @Test
    fun getLatestReleaseOpensTheInstallerOrTheReleasesPage() = runTest {
        val updates = controller()
        assertTrue(updates.openLatestRelease(), "before a check it opens the releases page")
        assertEquals(GitHubReleaseUpdateChecker.RELEASES_PAGE, opener.opened.last())
        updates.check()
        runCurrent()
        assertTrue(updates.openLatestRelease())
        assertEquals("https://github.com/VISP06/Linq/releases/download/v1.2.0/Linq-android.apk", opener.opened.last())
        opener.succeeds = false
        assertFalse(updates.openLatestRelease())
    }

    @Test
    fun theAutoCheckSwitchIsPersisted() = runTest {
        val settings = FakeUpdateSettings()
        val updates = controller(settings)
        runCurrent()
        assertFalse(updates.autoCheck.value)
        updates.setAutoCheck(true)
        runCurrent()
        assertTrue(settings.autoCheckUpdates.value)
        assertTrue(updates.autoCheck.value)
    }
}
