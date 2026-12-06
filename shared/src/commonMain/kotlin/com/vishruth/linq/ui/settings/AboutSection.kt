package com.vishruth.linq.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassButton
import com.vishruth.linq.ui.theme.GlassButtonStyle
import com.vishruth.linq.ui.theme.GlassDivider
import com.vishruth.linq.ui.theme.glassEnter
import com.vishruth.linq.ui.theme.glassExit
import com.vishruth.linq.ui.theme.LinqColors
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.LocalReduceMotion
import com.vishruth.linq.ui.theme.rememberSpinAngle
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.theme.TabularNumbers
import com.vishruth.linq.update.LatestRelease
import com.vishruth.linq.update.SemanticVersion
import com.vishruth.linq.update.UpdateCheckResult
import com.vishruth.linq.update.UpdateFailure
import com.vishruth.linq.update.UpdateStatus

/**
 * Both platforms: the app name and version, "Check for updates" (the refresh icon turns while checking), the result,
 * and "Get latest release" when there is something newer. Nothing is checked until the user taps the button, unless
 * they turned automatic checks on.
 */
@Composable
fun AboutSection(state: AboutSettingsState, onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    val reduceMotion = LocalReduceMotion.current
    val checking = state.status == UpdateStatus.Checking
    val result = (state.status as? UpdateStatus.Done)?.result
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(Strings.ABOUT_AND_UPDATES, style = MaterialTheme.typography.titleMedium)
        Text(
            text = "${Strings.APP_NAME} \u00B7 ${Strings.appVersion(state.version)}",
            style = MaterialTheme.typography.bodyLarge.merge(TabularNumbers),
        )
        AnimatedContent(
            targetState = statusLine(state),
            transitionSpec = { if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None else fadeIn() togetherWith fadeOut() },
            label = "updateStatus",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) { line ->
            if (line != null) {
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (line.tone == StatusLine.Tone.NEUTRAL) null else FontWeight.SemiBold,
                    color = line.color(colors),
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            GlassButton(
                text = if (result is UpdateCheckResult.Failed) Strings.TRY_AGAIN else Strings.CHECK_FOR_UPDATES,
                onClick = { onEvent(SettingsEvent.CheckForUpdates) },
                icon = LinqIcons.Refresh,
                enabled = !checking,
                iconRotation = rememberSpinAngle(checking),
            )
            AnimatedVisibility(visible = result is UpdateCheckResult.Available || result is UpdateCheckResult.CannotCompare, enter = glassEnter(fadeIn()), exit = glassExit(fadeOut())) {
                GlassButton(
                    text = Strings.GET_LATEST_RELEASE,
                    onClick = { onEvent(SettingsEvent.OpenLatestRelease) },
                    icon = LinqIcons.OpenInNew,
                    style = GlassButtonStyle.PROMINENT,
                )
            }
        }
        GlassDivider()
        SwitchRow(Strings.AUTO_CHECK_UPDATES, Strings.AUTO_CHECK_UPDATES_HELP, state.autoCheck, { onEvent(SettingsEvent.AutoCheckUpdatesChanged(it)) })
        Text(Strings.UPDATE_PRIVACY, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        if (state.showDebugApkNote) {
            Text(Strings.DEBUG_APK_NOTE, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
    }
}

/** What the status line says, and in which ink. */
private data class StatusLine(val text: String, val tone: Tone) {
    enum class Tone { NEUTRAL, GOOD, PROBLEM }

    fun color(colors: LinqColors): Color = when (tone) {
        Tone.NEUTRAL -> colors.textSecondary
        Tone.GOOD -> colors.success
        Tone.PROBLEM -> colors.error
    }
}

private fun statusLine(state: AboutSettingsState): StatusLine? = when (val status = state.status) {
    UpdateStatus.Idle -> null
    UpdateStatus.Checking -> StatusLine(Strings.CHECKING_FOR_UPDATES, StatusLine.Tone.NEUTRAL)
    is UpdateStatus.Done -> when (val result = status.result) {
        is UpdateCheckResult.UpToDate -> StatusLine(Strings.upToDate(state.version), StatusLine.Tone.NEUTRAL)
        is UpdateCheckResult.Available ->
            StatusLine(Strings.updateAvailable(result.latest.version?.toString() ?: result.latest.tag), StatusLine.Tone.GOOD)
        is UpdateCheckResult.CannotCompare -> StatusLine(Strings.cannotCompareUpdate(result.latest.tag), StatusLine.Tone.NEUTRAL)
        is UpdateCheckResult.Failed -> StatusLine(result.text(), StatusLine.Tone.PROBLEM)
    }
}

private fun UpdateCheckResult.Failed.text(): String = when (reason) {
    UpdateFailure.OFFLINE -> Strings.UPDATE_OFFLINE
    UpdateFailure.RATE_LIMITED -> Strings.UPDATE_RATE_LIMITED
    UpdateFailure.NO_RELEASE -> Strings.UPDATE_NO_RELEASE
    UpdateFailure.SERVER -> Strings.updateServerError(httpStatus)
    UpdateFailure.INVALID_RESPONSE -> Strings.UPDATE_INVALID
}

@Preview
@Composable
private fun AboutSectionPreview() {
    LinqTheme {
        AboutSection(
            AboutSettingsState(version = "1.0.1", status = UpdateStatus.Done(UpdateCheckResult.Available(previewRelease)), showDebugApkNote = true),
            onEvent = {},
        )
    }
}

private val previewRelease = LatestRelease(
    tag = "v1.2.0",
    version = SemanticVersion(1, 2, 0),
    releaseUrl = "https://github.com/VISP06/Linq/releases/tag/v1.2.0",
    openUrl = "https://github.com/VISP06/Linq/releases/tag/v1.2.0",
    assetName = null,
    publishedAt = null,
)
