package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.text
import com.vishruth.linq.ui.theme.GlassButton
import com.vishruth.linq.ui.theme.GlassDivider
import com.vishruth.linq.ui.theme.GlassWell
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.mono
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.today.ConnectionChip

/** The phone's Settings: the paired laptop with an Unpair button, and this phone's name. */
@Composable
fun PhoneSection(state: PhoneSettingsState, onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(Strings.PAIRED_LAPTOP, style = MaterialTheme.typography.titleMedium)
            GlassWell(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(Spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(LinqIcons.Laptop, contentDescription = null)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.laptopName.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = Strings.SAVED_ADDRESS + ": " + state.laptopAddress.orEmpty(),
                            style = MaterialTheme.mono.meta,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ConnectionChip(state.connection, AppRole.PHONE)
                }
            }
            state.lastError?.takeIf { state.connection != ConnectionState.CONNECTED }?.let { error ->
                Text(
                    text = Strings.LAST_ERROR + ": " + error.text(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                GlassButton(text = Strings.FIND_LAPTOP_AGAIN, onClick = { onEvent(SettingsEvent.FindLaptopAgain) }, icon = LinqIcons.Refresh)
                GlassButton(text = Strings.UNPAIR_THIS_PHONE, onClick = { onEvent(SettingsEvent.RequestUnpairPhone) })
            }
        }

        if (!state.notificationsEnabled) {
            SettingRow(
                title = Strings.NOTIFICATIONS_OFF,
                help = Strings.NOTIFICATIONS_OFF_HELP,
                isWarning = true,
            ) {
                TextButton(onClick = { onEvent(SettingsEvent.OpenNotificationSettings) }) { Text(Strings.TURN_ON) }
            }
        }

        GlassDivider()
        SwitchRow(Strings.START_ON_BOOT, Strings.START_ON_BOOT_HELP, state.startOnBoot, { onEvent(SettingsEvent.StartOnBootChanged(it)) })


        GlassDivider()
        SettingRow(title = Strings.BATTERY_OPTIMIZATION, help = Strings.BATTERY_OPTIMIZATION_HELP) {
            TextButton(onClick = { onEvent(SettingsEvent.OpenBatterySettings) }) { Text(Strings.OPEN_SETTINGS) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(Strings.DEVICE_NAME, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = state.deviceName,
                    onValueChange = { onEvent(SettingsEvent.DeviceNameChanged(it)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    isError = state.deviceNameError != null,
                    supportingText = { Text(state.deviceNameError?.text() ?: Strings.DEVICE_NAME_HELP) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onEvent(SettingsEvent.SaveDeviceName) }),
                )
                TextButton(
                    onClick = { onEvent(SettingsEvent.SaveDeviceName) },
                    enabled = state.canSaveName,
                    modifier = Modifier.padding(top = Spacing.sm),
                ) { Text(Strings.SAVE_NAME) }
            }
        }
    }
}

/** A titled row with one line of help text and a trailing control. */
@Composable
private fun SettingRow(
    title: String,
    help: String,
    isWarning: Boolean = false,
    control: @Composable () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        control()
    }
}

private fun DeviceNameError.text(): String = when (this) {
    DeviceNameError.BLANK -> Strings.DEVICE_NAME_BLANK
    DeviceNameError.TOO_LONG -> Strings.deviceNameTooLong(SettingsViewModel.MAX_DEVICE_NAME_LENGTH)
}

@Preview
@Composable
private fun PhoneSectionPreview() {
    LinqTheme {
        PhoneSection(
            state = PhoneSettingsState(
                laptopName = "LAPTOP-0K77NHP5",
                laptopAddress = "10.0.2.2:48721",
                connection = ConnectionState.CONNECTED,
                deviceName = "Pixel 8",
                savedDeviceName = "Pixel 8",
            ),
            onEvent = {},
        )
    }
}
