package com.vishruth.linq.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which download a release offers this device. */
enum class UpdatePlatform { ANDROID, WINDOWS, OTHER }

/** The fields Linq reads from GitHub's "latest release" answer; everything else is ignored. */
@Serializable
internal data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String,
    @SerialName("html_url") val htmlUrl: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
internal data class GitHubAssetDto(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String? = null,
)

/**
 * A release found by a check. [openUrl] is what "Get latest release" opens: this device's installer (APK or Windows
 * exe) when the release has one, else the release page. Both are https links on github.com.
 */
data class LatestRelease(
    val tag: String,
    val version: SemanticVersion?,
    val releaseUrl: String,
    val openUrl: String,
    val assetName: String?,
    val publishedAt: String?,
)

/** Why a check failed. Every one of them can be retried. */
enum class UpdateFailure {
    /** No connection, DNS failure or the 8 s timeout. */
    OFFLINE,

    /** GitHub's anonymous rate limit (HTTP 403 with no requests left, or 429). */
    RATE_LIMITED,

    /** The repository has no published release yet (HTTP 404). */
    NO_RELEASE,

    /** Another HTTP error from GitHub. */
    SERVER,

    /** The answer was not the JSON GitHub documents. */
    INVALID_RESPONSE,
}

sealed interface UpdateCheckResult {
    /** The installed version is the latest (or newer). */
    data class UpToDate(val latest: LatestRelease) : UpdateCheckResult

    data class Available(val latest: LatestRelease) : UpdateCheckResult

    /** A release exists, but its tag or the installed version is not `X.Y.Z`, so they cannot be compared. */
    data class CannotCompare(val latest: LatestRelease) : UpdateCheckResult

    data class Failed(val reason: UpdateFailure, val httpStatus: Int? = null) : UpdateCheckResult
}
