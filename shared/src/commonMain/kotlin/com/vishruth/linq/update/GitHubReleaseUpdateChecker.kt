package com.vishruth.linq.update

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.appResultOf
import com.vishruth.linq.core.info
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Looks up the latest published release. */
fun interface UpdateChecker {
    suspend fun check(): UpdateCheckResult
}

/**
 * Asks the public GitHub API for the repository's latest release with one anonymous GET: no token, no device id,
 * no data about the user, only `Accept` and a `User-Agent` naming the app version (GitHub requires a User-Agent).
 * Compares the tag with [currentVersion] and picks this [platform]'s installer from the assets.
 * Only https links on github.com are ever returned to be opened; anything else falls back to the releases page.
 */
class GitHubReleaseUpdateChecker(
    private val client: HttpClient,
    private val currentVersion: String,
    private val platform: UpdatePlatform,
    private val logger: Logger,
    private val apiUrl: String = LATEST_RELEASE_API,
) : UpdateChecker {
    override suspend fun check(): UpdateCheckResult {
        val response = appResultOf {
            client.get(apiUrl) {
                header(HttpHeaders.Accept, GITHUB_JSON)
                header(HttpHeaders.UserAgent, "$USER_AGENT_PRODUCT/$currentVersion")
            }
        }
        val answer = when (response) {
            is AppResult.Success -> response.value
            is AppResult.Failure -> {
                logger.info(TAG, "Update check could not reach GitHub (${response.error.cause?.let { it::class.simpleName }})")
                return UpdateCheckResult.Failed(UpdateFailure.OFFLINE)
            }
        }
        if (!answer.status.isSuccess()) return failureFor(answer).also { logger.info(TAG, "Update check answered HTTP ${answer.status.value}") }
        val release = parse(answer) ?: return UpdateCheckResult.Failed(UpdateFailure.INVALID_RESPONSE)
        val latest = release.toLatest()
        val installed = SemanticVersion.parse(currentVersion)
        val result = when {
            latest.version == null || installed == null -> UpdateCheckResult.CannotCompare(latest)
            latest.version > installed -> UpdateCheckResult.Available(latest)
            else -> UpdateCheckResult.UpToDate(latest)
        }
        logger.info(TAG, "Update check: latest ${latest.tag}, result ${result::class.simpleName}")
        return result
    }

    private suspend fun parse(answer: HttpResponse): GitHubReleaseDto? {
        val text = appResultOf { answer.bodyAsText() }
        val body = (text as? AppResult.Success)?.value?.takeIf { it.length <= MAX_BODY_CHARS } ?: return null
        return try {
            json.decodeFromString(GitHubReleaseDto.serializer(), body).takeIf { it.tagName.isNotBlank() }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun failureFor(answer: HttpResponse): UpdateCheckResult.Failed {
        val status = answer.status
        val noneLeft = answer.headers[RATE_LIMIT_REMAINING] == "0"
        val reason = when {
            status == HttpStatusCode.TooManyRequests -> UpdateFailure.RATE_LIMITED
            status == HttpStatusCode.Forbidden && noneLeft -> UpdateFailure.RATE_LIMITED
            status == HttpStatusCode.NotFound -> UpdateFailure.NO_RELEASE
            else -> UpdateFailure.SERVER
        }
        return UpdateCheckResult.Failed(reason, status.value)
    }

    private fun GitHubReleaseDto.toLatest(): LatestRelease {
        val releasePage = htmlUrl?.takeIf(::isGitHubLink) ?: RELEASES_PAGE
        val suffix = when (platform) {
            UpdatePlatform.ANDROID -> ANDROID_SUFFIX
            UpdatePlatform.WINDOWS -> WINDOWS_SUFFIX
            UpdatePlatform.OTHER -> null
        }
        val asset = suffix?.let { wanted ->
            assets.firstOrNull { it.name.endsWith(wanted, ignoreCase = true) && it.browserDownloadUrl?.let(::isGitHubLink) == true }
        }
        return LatestRelease(
            tag = tagName.trim(),
            version = SemanticVersion.parse(tagName),
            releaseUrl = releasePage,
            openUrl = asset?.browserDownloadUrl ?: releasePage,
            assetName = asset?.name,
            publishedAt = publishedAt,
        )
    }

    companion object {
        const val LATEST_RELEASE_API = "https://api.github.com/repos/VISP06/Linq/releases/latest"
        const val RELEASES_PAGE = "https://github.com/VISP06/Linq/releases/latest"
        const val USER_AGENT_PRODUCT = "Linq-App"
        const val GITHUB_JSON = "application/vnd.github+json"
        const val ANDROID_SUFFIX = "-android.apk"
        const val WINDOWS_SUFFIX = "-windows.exe"
        private const val RATE_LIMIT_REMAINING = "X-RateLimit-Remaining"
        private const val MAX_BODY_CHARS = 1_000_000
        private const val TAG = "Update"
        private val json = Json { ignoreUnknownKeys = true }

        /** Only https links on github.com are opened, never a link from anywhere else. */
        internal fun isGitHubLink(url: String): Boolean = url.startsWith("https://github.com/")
    }
}
