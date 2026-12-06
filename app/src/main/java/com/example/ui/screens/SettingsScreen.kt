package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AlarmPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.MapProvider
import com.example.data.model.OsmMapStyle
import com.example.data.model.VibrationPattern
import com.example.data.model.formatRadius
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.GlassStatusBadge
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AlarmPreferences,
    isPreviewPlaying: Boolean,
    hasLocationPermission: Boolean,
    hasBackgroundLocationPermission: Boolean,
    hasNotificationPermission: Boolean,
    canUseFullScreenIntent: Boolean,
    canScheduleExactAlarms: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    onDefaultRadiusChange: (Int) -> Unit,
    onPickSystemRingtone: () -> Unit,
    onPickCustomAudioFile: () -> Unit,
    onResetDefaultRingtone: () -> Unit,
    onVibrationPatternChange: (VibrationPattern) -> Unit,
    onToggleAlarmPreview: () -> Unit,
    onStopAlarmPreview: () -> Unit,
    onVolumeRampChange: (Boolean) -> Unit,
    onHeadphoneAwareChange: (Boolean) -> Unit,
    onAccuracyBufferChange: (Boolean) -> Unit,
    onBatteryEfficientModeChange: (Boolean) -> Unit,
    onSnoozeMinutesChange: (Int) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onMapProviderChange: (MapProvider) -> Unit,
    onOsmMapStyleChange: (OsmMapStyle) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestBackgroundLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snoozeOptions = listOf(1, 2, 5, 10)
    val radiusPresets = listOf(300, 500, 1000, 2000)

    DisposableEffect(Unit) {
        onDispose { onStopAlarmPreview() }
    }

    val checks = buildList {
        add(hasLocationPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(hasBackgroundLocationPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(hasNotificationPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) add(canUseFullScreenIntent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(canScheduleExactAlarms)
        add(isIgnoringBatteryOptimizations)
    }
    val passedChecks = checks.count { it }
    val totalChecks = checks.size
    val allReady = passedChecks == totalChecks

    GlassBackdrop(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    GlassStatusBadge(
                        text = if (allReady) "All Ready" else "$passedChecks/$totalChecks Ready",
                        tint = if (allReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        icon = if (allReady) Icons.Filled.CheckCircle else Icons.Filled.Shield
                    )
                }

                // 1. System Reliability & Permissions Health Dashboard
                GlassCard(
                    accentTint = if (allReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    GlassSectionHeader(
                        title = stringResource(R.string.settings_permissions_header),
                        subtitle = if (allReady) {
                            "Your device is configured for reliable background GPS & lock-screen alarms."
                        } else {
                            "Enable remaining permissions so Android does not pause alarms or schedules."
                        },
                        icon = Icons.Filled.Shield
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { if (totalChecks > 0) passedChecks.toFloat() / totalChecks else 1f },
                        color = if (allReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    PermissionStatusRow(
                        label = "Precise GPS Location",
                        explanation = "Measures live distance to your destination.",
                        granted = hasLocationPermission,
                        actionLabel = stringResource(R.string.grant_permission),
                        onAction = onRequestLocationPermission
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        PermissionStatusRow(
                            label = "Background Location (All the time)",
                            explanation = "Lets scheduled trips auto-arm GPS tracking while the app is closed.",
                            granted = hasBackgroundLocationPermission,
                            actionLabel = if (hasLocationPermission) "Allow" else "GPS First",
                            onAction = {
                                if (hasLocationPermission) {
                                    onRequestBackgroundLocationPermission()
                                } else {
                                    onRequestLocationPermission()
                                }
                            }
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        PermissionStatusRow(
                            label = "Alarm Notifications",
                            explanation = "Shows live distance progress and arrival alerts.",
                            granted = hasNotificationPermission,
                            actionLabel = stringResource(R.string.grant_permission),
                            onAction = onRequestNotificationPermission
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        PermissionStatusRow(
                            label = "Full-Screen Lock-Screen Alarm",
                            explanation = "Wakes your screen over the lock screen upon arrival.",
                            granted = canUseFullScreenIntent,
                            actionLabel = stringResource(R.string.open_settings),
                            onAction = { openFullScreenIntentSettings(context) }
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        PermissionStatusRow(
                            label = "Exact Schedule Alarms",
                            explanation = "Starts scheduled commutes on the exact minute.",
                            granted = canScheduleExactAlarms,
                            actionLabel = stringResource(R.string.open_settings),
                            onAction = onOpenExactAlarmSettings
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    PermissionStatusRow(
                        label = "Unrestricted Battery (Doze Exemption)",
                        explanation = "Prevents Android battery saver from delaying GPS updates mid-trip.",
                        granted = isIgnoringBatteryOptimizations,
                        actionLabel = "Unrestrict",
                        onAction = onOpenBatteryOptimizationSettings
                    )
                }

                // 2. Wake-Up Alert, Radius & Audio Card
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    GlassSectionHeader(
                        title = "Wake-Up Alert & Audio",
                        subtitle = "Customize radius, ringtone, vibration, and preview",
                        icon = Icons.Filled.NotificationsActive
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.settings_default_radius),
                            style = MaterialTheme.typography.titleMedium
                        )
                        GlassStatusBadge(
                            text = formatRadius(preferences.defaultRadiusMeters),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = preferences.defaultRadiusMeters.toFloat(),
                        onValueChange = { raw ->
                            val stepped = ((raw / 50f).roundToInt() * 50).coerceIn(200, 5000)
                            onDefaultRadiusChange(stepped)
                        },
                        valueRange = 200f..5000f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_default_radius_slider")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        radiusPresets.forEach { preset ->
                            FilterChip(
                                selected = preferences.defaultRadiusMeters == preset,
                                onClick = { onDefaultRadiusChange(preset) },
                                label = { Text(formatRadius(preset)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_ringtone),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = preferences.ringtoneTitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (preferences.ringtoneUri != null) {
                            IconButton(
                                onClick = onResetDefaultRingtone,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("reset_ringtone_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.settings_reset_default),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onPickSystemRingtone,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_ringtone_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_system_tones),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onPickCustomAudioFile,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_audio_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AudioFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.settings_audio_file),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        modifier = Modifier.padding(vertical = 12.dp)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Vibration,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.settings_vibration_pattern),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        VibrationPattern.entries.forEach { pattern ->
                            FilterChip(
                                selected = preferences.vibrationPattern == pattern,
                                onClick = { onVibrationPatternChange(pattern) },
                                label = { Text(pattern.displayName) },
                                modifier = Modifier.testTag("vibration_chip_${pattern.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = onToggleAlarmPreview,
                        colors = if (isPreviewPlaying) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        } else {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("test_alarm_preview_button")
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isPreviewPlaying) {
                                    R.string.settings_stop_preview
                                } else {
                                    R.string.settings_test_preview
                                }
                            )
                        )
                    }
                }

                // 3. Smart GPS & Audio Behavior Card
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    GlassSectionHeader(
                        title = "Tracking & Smart Behavior",
                        subtitle = "Optimize battery life, GPS precision, and audio safety",
                        icon = Icons.Filled.Tune
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_battery_efficient),
                        description = stringResource(R.string.settings_battery_efficient_desc),
                        checked = preferences.batteryEfficientMode,
                        onCheckedChange = onBatteryEfficientModeChange,
                        testTag = "switch_battery_efficient",
                        leadingIcon = Icons.Filled.BatterySaver
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_volume_ramp),
                        description = stringResource(R.string.settings_volume_ramp_desc),
                        checked = preferences.gradualVolumeRamp,
                        onCheckedChange = onVolumeRampChange,
                        testTag = "switch_volume_ramp"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_headphone_aware),
                        description = stringResource(R.string.settings_headphone_aware_desc),
                        checked = preferences.headphoneAware,
                        onCheckedChange = onHeadphoneAwareChange,
                        testTag = "switch_headphone_aware"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_accuracy_buffer),
                        description = stringResource(R.string.settings_accuracy_buffer_desc),
                        checked = preferences.accuracyBufferEnabled,
                        onCheckedChange = onAccuracyBufferChange,
                        testTag = "switch_accuracy_buffer"
                    )
                }

                // 4. Snooze, Appearance & Map Engine Card
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    GlassSectionHeader(
                        title = "Appearance & Map Engine",
                        subtitle = "Snooze timer, Glassmorphism theme, and map provider",
                        icon = Icons.Filled.Map
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = stringResource(R.string.settings_snooze_duration),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        snoozeOptions.forEach { mins ->
                            FilterChip(
                                selected = preferences.snoozeMinutes == mins,
                                onClick = { onSnoozeMinutesChange(mins) },
                                label = { Text("$mins min") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = {
                                    Text(
                                        text = mode.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.settings_map_provider),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_map_provider_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MapProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = preferences.mapProvider == provider,
                                onClick = { onMapProviderChange(provider) },
                                label = {
                                    Text(
                                        text = provider.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("map_provider_chip_${provider.name.lowercase()}")
                            )
                        }
                    }

                    if (preferences.mapProvider == MapProvider.OPEN_STREET_MAP) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Map Style",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "True daylight and dark basemaps with zero inverted colors",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OsmMapStyle.entries.forEach { style ->
                                FilterChip(
                                    selected = preferences.osmMapStyle == style,
                                    onClick = { onOsmMapStyleChange(style) },
                                    label = { Text(style.displayName) },
                                    modifier = Modifier.testTag("osm_style_chip_${style.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // 5. About ArrivAlarm Card
                GlassCard(
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_logo_art),
                                contentDescription = "ArrivAlarm Logo",
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "ArrivAlarm v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Destination-proximity wake-up alarm & commute scheduler",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = { openAppDetailsSettings(context) }) {
                            Text("App Info")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    leadingIcon: ImageVector? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    explanation: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(end = 10.dp)
                .size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (granted) {
            GlassStatusBadge(
                text = stringResource(R.string.perm_status_granted),
                tint = MaterialTheme.colorScheme.secondary
            )
        } else {
            TextButton(onClick = onAction) {
                Text(text = actionLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openAppDetailsSettings(context) }
    } else {
        openAppDetailsSettings(context)
    }
}

fun openBatteryOptimizationSettings(context: Context) {
    val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(directIntent) }
        .onFailure {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
                .onFailure { openAppDetailsSettings(context) }
        }
}

fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
