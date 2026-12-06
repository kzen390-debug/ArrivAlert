package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SavedDestinationEntity
import com.example.data.local.ScheduledTripEntity
import com.example.data.model.DestinationTarget
import com.example.data.model.formatRadius
import com.example.schedule.ScheduleCalculator
import com.example.schedule.ScheduleDays
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassStatusBadge
import kotlin.math.roundToInt

@Composable
fun SchedulesScreen(
    schedules: List<ScheduledTripEntity>,
    savedStops: List<SavedDestinationEntity>,
    selectedMapTarget: DestinationTarget?,
    defaultRadiusMeters: Int,
    canScheduleExactAlarms: Boolean,
    preselectedStopForNewSchedule: SavedDestinationEntity?,
    onClearPreselectedStop: () -> Unit,
    onSaveSchedule: (ScheduledTripEntity) -> Unit,
    onToggleSchedule: (Long, Boolean) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
    onArmNow: (ScheduledTripEntity) -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onNavigateToMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingSchedule by remember { mutableStateOf<ScheduledTripEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(preselectedStopForNewSchedule) {
        if (preselectedStopForNewSchedule != null) {
            editingSchedule = null
            showCreateDialog = true
        }
    }

    GlassBackdrop(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.schedules_title),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.schedules_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GlassStatusBadge(
                        text = "${schedules.count { it.isEnabled }} Active",
                        tint = MaterialTheme.colorScheme.secondary,
                        icon = Icons.Filled.Schedule
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (!canScheduleExactAlarms) {
                    GlassCard(
                        accentTint = MaterialTheme.colorScheme.primary,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Exact Alarm Access Recommended",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Allow exact alarms so scheduled trips arm on the exact minute.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(onClick = onOpenExactAlarmSettings) {
                                Text("Enable")
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (schedules.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(28.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = stringResource(R.string.schedule_empty_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.schedule_empty_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Button(
                                    onClick = {
                                        if (savedStops.isEmpty() && selectedMapTarget == null) {
                                            onNavigateToMap()
                                        } else {
                                            editingSchedule = null
                                            showCreateDialog = true
                                        }
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.testTag("empty_create_schedule_button")
                                ) {
                                    Icon(
                                        imageVector = if (savedStops.isEmpty() && selectedMapTarget == null) {
                                            Icons.Filled.LocationOn
                                        } else {
                                            Icons.Filled.Add
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (savedStops.isEmpty() && selectedMapTarget == null) {
                                            "Pick a Destination on Map"
                                        } else {
                                            stringResource(R.string.schedule_add)
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(schedules, key = { it.id }) { schedule ->
                            ScheduledTripCard(
                                schedule = schedule,
                                onToggle = { enabled -> onToggleSchedule(schedule.id, enabled) },
                                onEdit = {
                                    editingSchedule = schedule
                                    showCreateDialog = true
                                },
                                onArmNow = { onArmNow(schedule) },
                                onDelete = { onDeleteSchedule(schedule.id) }
                            )
                        }
                    }
                }
            }

            if (savedStops.isNotEmpty() || selectedMapTarget != null) {
                FloatingActionButton(
                    onClick = {
                        editingSchedule = null
                        showCreateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 20.dp)
                        .testTag("add_schedule_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.schedule_add)
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        ScheduleEditorDialog(
            existing = editingSchedule,
            preselectedStop = preselectedStopForNewSchedule,
            savedStops = savedStops,
            selectedMapTarget = selectedMapTarget,
            defaultRadiusMeters = defaultRadiusMeters,
            onDismiss = {
                showCreateDialog = false
                editingSchedule = null
                onClearPreselectedStop()
            },
            onSave = { entity ->
                onSaveSchedule(entity)
                showCreateDialog = false
                editingSchedule = null
                onClearPreselectedStop()
            }
        )
    }
}

@Composable
private fun ScheduledTripCard(
    schedule: ScheduledTripEntity,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onArmNow: () -> Unit,
    onDelete: () -> Unit
) {
    val nextTrigger = remember(schedule.hourOfDay, schedule.minute, schedule.daysOfWeekBitmask, schedule.isEnabled) {
        if (schedule.isEnabled) {
            ScheduleCalculator.computeNextTriggerMillis(
                hourOfDay = schedule.hourOfDay,
                minute = schedule.minute,
                daysOfWeekBitmask = schedule.daysOfWeekBitmask
            )
        } else {
            null
        }
    }

    GlassCard(
        accentTint = if (schedule.isEnabled) MaterialTheme.colorScheme.secondary else null,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("schedule_card_${schedule.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = ScheduleCalculator.formatTime24h(schedule.hourOfDay, schedule.minute),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (schedule.isEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (nextTrigger != null) {
                        GlassStatusBadge(
                            text = ScheduleCalculator.formatRelativeCountdown(nextTrigger),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        GlassStatusBadge(
                            text = "Paused",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = schedule.label.ifBlank { schedule.destinationName },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "${schedule.destinationName} • ${formatRadius(schedule.radiusMeters)} radius",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = schedule.isEnabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("schedule_switch_${schedule.id}")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Day-of-week pills + mode badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (schedule.daysOfWeekBitmask == ScheduleDays.ONE_TIME) {
                GlassStatusBadge(
                    text = "One-time trip",
                    tint = MaterialTheme.colorScheme.primary
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ScheduleDays.ORDERED_BITS.forEachIndexed { idx, bit ->
                        val active = (schedule.daysOfWeekBitmask and bit) != 0
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                    } else {
                                        Color.Transparent
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape
                                )
                        ) {
                            Text(
                                text = ScheduleDays.SHORT_LABELS[idx],
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            GlassStatusBadge(
                text = if (schedule.autoArmTracking) "Auto-Arm" else "Reminder",
                tint = if (schedule.autoArmTracking) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                icon = if (schedule.autoArmTracking) {
                    Icons.Filled.AutoAwesome
                } else {
                    Icons.Filled.NotificationsActive
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilledTonalButton(
                onClick = onArmNow,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Arm Now", maxLines = 1)
            }
            OutlinedButton(
                onClick = onEdit,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Edit schedule",
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete schedule",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private data class DestinationChoice(
    val id: Long?,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val defaultRadius: Int
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorDialog(
    existing: ScheduledTripEntity?,
    preselectedStop: SavedDestinationEntity?,
    savedStops: List<SavedDestinationEntity>,
    selectedMapTarget: DestinationTarget?,
    defaultRadiusMeters: Int,
    onDismiss: () -> Unit,
    onSave: (ScheduledTripEntity) -> Unit
) {
    val choices = remember(savedStops, selectedMapTarget, existing, preselectedStop) {
        buildList {
            if (existing != null) {
                add(
                    DestinationChoice(
                        id = existing.savedDestinationId,
                        name = existing.destinationName,
                        address = existing.address,
                        latitude = existing.latitude,
                        longitude = existing.longitude,
                        defaultRadius = existing.radiusMeters
                    )
                )
            }
            if (selectedMapTarget != null && none { it.name == selectedMapTarget.name && it.latitude == selectedMapTarget.latitude }) {
                add(
                    DestinationChoice(
                        id = selectedMapTarget.savedDestinationId,
                        name = selectedMapTarget.name,
                        address = selectedMapTarget.address,
                        latitude = selectedMapTarget.latitude,
                        longitude = selectedMapTarget.longitude,
                        defaultRadius = selectedMapTarget.radiusMeters
                    )
                )
            }
            savedStops.forEach { stop ->
                if (none { it.id == stop.id && stop.id > 0L }) {
                    add(
                        DestinationChoice(
                            id = stop.id,
                            name = stop.name,
                            address = stop.address,
                            latitude = stop.latitude,
                            longitude = stop.longitude,
                            defaultRadius = stop.defaultRadiusMeters
                        )
                    )
                }
            }
        }
    }

    val initialChoice = remember(choices, preselectedStop, existing) {
        when {
            existing != null -> choices.firstOrNull()
            preselectedStop != null -> choices.firstOrNull { it.id == preselectedStop.id } ?: choices.firstOrNull()
            else -> choices.firstOrNull()
        }
    }

    var selectedChoice by remember { mutableStateOf(initialChoice) }
    var label by remember {
        mutableStateOf(existing?.label ?: preselectedStop?.let { "Commute to ${it.name}" } ?: "")
    }
    var hour by remember { mutableIntStateOf(existing?.hourOfDay ?: 7) }
    var minute by remember { mutableIntStateOf(existing?.minute ?: 30) }
    var daysBitmask by remember { mutableIntStateOf(existing?.daysOfWeekBitmask ?: ScheduleDays.WEEKDAYS) }
    var radiusMeters by remember {
        mutableIntStateOf(existing?.radiusMeters ?: initialChoice?.defaultRadius ?: defaultRadiusMeters)
    }
    var autoArm by remember { mutableStateOf(existing?.autoArmTracking ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (existing == null) "Schedule Trip" else "Edit Schedule")
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Destination picker
                Text(
                    text = "Destination",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (choices.isEmpty()) {
                    Text(
                        text = "Save a stop or drop a pin on the Map first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        choices.forEach { choice ->
                            FilterChip(
                                selected = selectedChoice == choice,
                                onClick = {
                                    selectedChoice = choice
                                    radiusMeters = choice.defaultRadius
                                    if (label.isBlank()) {
                                        label = "Trip to ${choice.name}"
                                    }
                                },
                                label = {
                                    Text(
                                        text = choice.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Trip label (e.g. Morning Commute)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Departure Time Picker
                Text(
                    text = "Departure / Auto-Arm Time",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TimeUnitStepper(
                        value = hour,
                        onIncrement = { hour = (hour + 1) % 24 },
                        onDecrement = { hour = (hour + 23) % 24 }
                    )
                    Text(
                        text = ":",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    TimeUnitStepper(
                        value = minute,
                        onIncrement = { minute = (minute + 5) % 60 },
                        onDecrement = { minute = (minute + 55) % 60 }
                    )
                }

                // Quick time presets
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    listOf(7 to 0, 8 to 0, 12 to 30, 17 to 30).forEach { (h, m) ->
                        FilterChip(
                            selected = hour == h && minute == m,
                            onClick = {
                                hour = h
                                minute = m
                            },
                            label = { Text(ScheduleCalculator.formatTime24h(h, m)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Repeat Days
                Text(
                    text = "Repeat (${ScheduleDays.formatDaysSummary(daysBitmask)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = daysBitmask == ScheduleDays.WEEKDAYS,
                        onClick = { daysBitmask = ScheduleDays.WEEKDAYS },
                        label = { Text("Weekdays") }
                    )
                    FilterChip(
                        selected = daysBitmask == ScheduleDays.EVERY_DAY,
                        onClick = { daysBitmask = ScheduleDays.EVERY_DAY },
                        label = { Text("Daily") }
                    )
                    FilterChip(
                        selected = daysBitmask == ScheduleDays.ONE_TIME,
                        onClick = { daysBitmask = ScheduleDays.ONE_TIME },
                        label = { Text("One-time") }
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ScheduleDays.ORDERED_BITS.forEachIndexed { idx, bit ->
                        val active = (daysBitmask and bit) != 0
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    daysBitmask = if (active) {
                                        daysBitmask and bit.inv()
                                    } else {
                                        daysBitmask or bit
                                    }
                                }
                        ) {
                            Text(
                                text = ScheduleDays.SHORT_LABELS[idx],
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Radius
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Wake-up Radius", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = formatRadius(radiusMeters),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = radiusMeters.toFloat(),
                    onValueChange = { raw ->
                        radiusMeters = ((raw / 50f).roundToInt() * 50).coerceIn(200, 5000)
                    },
                    valueRange = 200f..5000f
                )

                // Auto-arm toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { autoArm = !autoArm }
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-Arm GPS Tracking",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Start arrival alarm automatically at departure time (falls back to tap-to-arm notification if restricted).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(checked = autoArm, onCheckedChange = { autoArm = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedChoice != null,
                onClick = {
                    val dest = selectedChoice ?: return@Button
                    val entity = ScheduledTripEntity(
                        id = existing?.id ?: 0L,
                        label = label.trim().ifBlank { dest.name },
                        destinationName = dest.name,
                        address = dest.address,
                        latitude = dest.latitude,
                        longitude = dest.longitude,
                        radiusMeters = radiusMeters,
                        hourOfDay = hour,
                        minute = minute,
                        daysOfWeekBitmask = daysBitmask,
                        autoArmTracking = autoArm,
                        isEnabled = existing?.isEnabled ?: true,
                        savedDestinationId = dest.id,
                        createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis()
                    )
                    onSave(entity)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun TimeUnitStepper(
    value: Int,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            IconButton(onClick = onIncrement, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Increase")
            }
            Text(
                text = "%02d".format(value),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDecrement, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Decrease")
            }
        }
    }
}
