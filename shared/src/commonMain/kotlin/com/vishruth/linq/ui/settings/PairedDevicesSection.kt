package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.vishruth.linq.net.PairedDeviceInfo
import com.vishruth.linq.ui.format.formatRelativeTime
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassWell
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.mono
import com.vishruth.linq.ui.theme.Spacing

@Composable
fun PairedDevicesSection(
    devices: List<PairedDeviceInfo>,
    nowMillis: Long,
    onUnpair: (PairedDeviceInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(Strings.PAIRED_DEVICES, style = MaterialTheme.typography.titleMedium)
        if (devices.isEmpty()) {
            Text(
                text = Strings.NO_PAIRED_DEVICES,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        devices.forEach { device ->
            GlassWell(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(LinqIcons.Phone, contentDescription = null)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = device.deviceName,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (device.online) {
                                Strings.ONLINE
                            } else {
                                Strings.lastSeen(formatRelativeTime(device.lastSeenAt, nowMillis))
                            },
                            style = if (device.online) MaterialTheme.typography.bodyMedium else MaterialTheme.mono.meta,
                            fontWeight = if (device.online) FontWeight.SemiBold else null,
                            color = if (device.online) LocalLinqColors.current.success else LocalLinqColors.current.textSecondary,
                        )
                    }
                    TextButton(onClick = { onUnpair(device) }) { Text(Strings.UNPAIR, color = LocalLinqColors.current.error) }
                }
            }
        }
    }
}
