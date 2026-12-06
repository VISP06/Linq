package com.vishruth.linq.update

import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.client.LinqApiClient
import com.vishruth.linq.net.client.ServerAddress
import com.vishruth.linq.net.client.linqHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

class GitHubReleaseUpdateCheckerTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun releaseJson(tag: String = "v1.2.0", htmlUrl: String = "https://github.com/VISP06/Linq/releases/tag/v1.2.0", assets: String = defaultAssets()) = """
        {
          "url": "https://api.github.com/repos/VISP06/Linq/releases/1",
          "id": 1, "draft": false, "prerelease": false, "body": "notes", "author": {"login": "VISP06"},
          "tag_name": "$tag",
          "html_url": "$htmlUrl",
          "published_at": "2026-12-20T10:00:00Z",
          "assets": [$assets]
        }
    """.trimIndent()

    private fun defaultAssets(version: String = "1.2.0") = listOf(
        "Linq-$version-android.apk", "Linq-$version-windows.exe", "Linq-$version-windows.msi", "SHA256SUMS.txt",
    ).joinToString(",") { """{"id": 9, "name": "$it", "size": 10, "browser_download_url": "https://github.com/VISP06/Linq/releases/download/v$version/$it"}""" }

    private fun engine(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) = MockEngine { request ->
        requests += request
        handler(request)
    }

    private fun json(body: String, status: HttpStatusCode = HttpStatusCode.OK, vararg extra: Pair<String, String>) =
        engine { respond(body, status, headersOf(*(listOf(HttpHeaders.ContentType to listOf("application/json")) + extra.map { it.first to listOf(it.second) }).toTypedArray())) }

    private fun checker(engine: MockEngine, current: String = "1.0.1", platform: UpdatePlatform = UpdatePlatform.ANDROID) =
        GitHubReleaseUpdateChecker(updateHttpClient(engine), current, platform, ConsoleLogger)

    @Test
    fun aNewerReleaseIsAvailableWithTheAndroidApk() = runTest {
        val result = checker(json(releaseJson())).check()
        val latest = assertIs<UpdateCheckResult.Available>(result).latest
        assertEquals("v1.2.0", latest.tag)
        assertEquals(SemanticVersion(1, 2, 0), latest.version)
        assertEquals("https://github.com/VISP06/Linq/releases/download/v1.2.0/Linq-1.2.0-android.apk", latest.openUrl)
        assertEquals("Linq-1.2.0-android.apk", latest.assetName)
        assertEquals("https://github.com/VISP06/Linq/releases/tag/v1.2.0", latest.releaseUrl)
        assertEquals("2026-12-20T10:00:00Z", latest.publishedAt)
    }

    @Test
    fun theSameOrAnOlderReleaseIsUpToDate() = runTest {
        assertIs<UpdateCheckResult.UpToDate>(checker(json(releaseJson(tag = "v1.0.1")), current = "1.0.1").check())
        assertIs<UpdateCheckResult.UpToDate>(checker(json(releaseJson(tag = "v1.0.0")), current = "1.0.1").check())
        assertIs<UpdateCheckResult.Available>(checker(json(releaseJson(tag = "v1.0.1")), current = "1.0.1-dev").check())
    }

    @Test
    fun windowsGetsTheExeAndOtherSystemsTheReleasePage() = runTest {
        val windows = assertIs<UpdateCheckResult.Available>(checker(json(releaseJson()), platform = UpdatePlatform.WINDOWS).check()).latest
        assertEquals("https://github.com/VISP06/Linq/releases/download/v1.2.0/Linq-1.2.0-windows.exe", windows.openUrl)
        val other = assertIs<UpdateCheckResult.Available>(checker(json(releaseJson()), platform = UpdatePlatform.OTHER).check()).latest
        assertEquals("https://github.com/VISP06/Linq/releases/tag/v1.2.0", other.openUrl)
        assertNull(other.assetName)
    }

    @Test
    fun aReleaseWithoutThisPlatformsAssetOpensTheReleasePage() = runTest {
        val onlyMsi = """{"name": "Linq-1.2.0-windows.msi", "browser_download_url": "https://github.com/VISP06/Linq/releases/download/v1.2.0/Linq-1.2.0-windows.msi"}"""
        val latest = assertIs<UpdateCheckResult.Available>(checker(json(releaseJson(assets = onlyMsi)), platform = UpdatePlatform.WINDOWS).check()).latest
        assertEquals("https://github.com/VISP06/Linq/releases/tag/v1.2.0", latest.openUrl)
    }

    @Test
    fun linksOutsideGitHubAreNeverOffered() = runTest {
        val evil = """{"name": "Linq-1.2.0-android.apk", "browser_download_url": "http://evil.example/Linq-1.2.0-android.apk"}"""
        val latest = assertIs<UpdateCheckResult.Available>(
            checker(json(releaseJson(htmlUrl = "https://evil.example/release", assets = evil))).check(),
        ).latest
        assertEquals(GitHubReleaseUpdateChecker.RELEASES_PAGE, latest.openUrl)
        assertEquals(GitHubReleaseUpdateChecker.RELEASES_PAGE, latest.releaseUrl)
    }

    @Test
    fun unknownTagFormatsCannotBeCompared() = runTest {
        assertIs<UpdateCheckResult.CannotCompare>(checker(json(releaseJson(tag = "nightly-2026-12-20"))).check())
        assertIs<UpdateCheckResult.CannotCompare>(checker(json(releaseJson()), current = "dev-build").check())
    }

    @Test
    fun httpErrorsAndRateLimitsAreReported() = runTest {
        assertEquals(UpdateFailure.RATE_LIMITED, failed(json("""{"message":"API rate limit exceeded"}""", HttpStatusCode.Forbidden, "X-RateLimit-Remaining" to "0")).reason)
        assertEquals(UpdateFailure.RATE_LIMITED, failed(json("{}", HttpStatusCode.TooManyRequests)).reason)
        val forbidden = failed(json("{}", HttpStatusCode.Forbidden, "X-RateLimit-Remaining" to "42"))
        assertEquals(UpdateFailure.SERVER, forbidden.reason)
        assertEquals(403, forbidden.httpStatus)
        assertEquals(UpdateFailure.NO_RELEASE, failed(json("""{"message":"Not Found"}""", HttpStatusCode.NotFound)).reason)
        assertEquals(UpdateFailure.SERVER, failed(json("oops", HttpStatusCode.InternalServerError)).reason)
    }

    @Test
    fun brokenAnswersAreInvalidNotCrashes() = runTest {
        assertEquals(UpdateFailure.INVALID_RESPONSE, failed(json("<html>not json</html>")).reason)
        assertEquals(UpdateFailure.INVALID_RESPONSE, failed(json("""{"html_url": "https://github.com/x"}""")).reason)
        assertEquals(UpdateFailure.INVALID_RESPONSE, failed(json("""{"tag_name": ""}""")).reason)
        assertEquals(UpdateFailure.INVALID_RESPONSE, failed(json("[]")).reason)
    }

    @Test
    fun noConnectionIsOffline() = runTest {
        assertEquals(UpdateFailure.OFFLINE, failed(engine { throw IOException("network is unreachable") }).reason)
    }

    @Test
    fun theRequestIsOneAnonymousGetWithOnlyAcceptAndUserAgent() = runTest {
        checker(json(releaseJson()), current = "1.0.1").check()
        val request = requests.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals(GitHubReleaseUpdateChecker.LATEST_RELEASE_API, request.url.toString())
        assertEquals("application/vnd.github+json", request.headers[HttpHeaders.Accept])
        assertEquals("Linq-App/1.0.1", request.headers[HttpHeaders.UserAgent])
        assertNull(request.headers[HttpHeaders.Authorization], "never an Authorization header")
        assertNull(request.headers[HttpHeaders.Cookie])
        assertTrue(request.url.parameters.isEmpty(), "no query parameters, so nothing about the device is sent")
        val names = request.headers.names().map { it.lowercase() }.toSet()
        assertTrue(names - setOf("accept", "user-agent", "accept-charset") == emptySet<String>(), "unexpected headers: $names")
    }

    /** The paired laptop's token lives in the Linq API client; it must never show up in the update request. */
    @Test
    fun thePairingTokenNeverReachesTheUpdateClient() = runTest {
        val token = "secret-pairing-token-1234567890"
        val laptopRequests = mutableListOf<HttpRequestData>()
        val laptopEngine = MockEngine { request ->
            laptopRequests += request
            respond("""{"id":"x","syncSeq":1}""", HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val linqApi = LinqApiClient(ServerAddress("192.168.1.5", 48721), linqHttpClient(laptopEngine)) { token }
        linqApi.postItem(PostItemRequest("x", 1, "TEXT", text = "hello"))
        assertEquals("Bearer $token", laptopRequests.single().headers[HttpHeaders.Authorization], "control: the Linq client does send it")

        checker(json(releaseJson())).check()
        val update = requests.single()
        assertNull(update.headers[HttpHeaders.Authorization])
        update.headers.entries().forEach { (name, values) -> values.forEach { assertFalse(token in it, "token in header $name") } }
        assertFalse(token in update.url.toString())
    }

    private suspend fun failed(engine: MockEngine): UpdateCheckResult.Failed = assertIs(checker(engine).check())
}
