package com.sleepflow.features.soundscape

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SubtleBorder
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.core.design.theme.SurfaceRaised
import kotlin.math.roundToInt

private fun channelIcon(channel: SoundscapeChannel): ImageVector = when (channel) {
    SoundscapeChannel.NIGHT_RAIN -> Icons.Rounded.WaterDrop
    SoundscapeChannel.BROWN_NOISE -> Icons.Rounded.GraphicEq
    SoundscapeChannel.OCEAN_WAVES -> Icons.Rounded.Waves
    SoundscapeChannel.MIDNIGHT_WIND -> Icons.Rounded.Air
    SoundscapeChannel.THETA_DRONE -> Icons.Rounded.Spa
    SoundscapeChannel.FIREPLACE -> Icons.Rounded.LocalFireDepartment
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundscapeMixerSheet(
    engine: SoundscapeEngine,
    onDismiss: () -> Unit,
) {
    val mixState by engine.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceNavy,
        contentColor = SoftWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SleepFlowSpacing.lg)
                .padding(bottom = SleepFlowSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Ambient Soundscape",
                        style = MaterialTheme.typography.titleLarge,
                        color = SoftWhite,
                    )
                    Text(
                        text = "Generated live on-device beneath narration",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
                Switch(
                    checked = mixState.isEnabled,
                    onCheckedChange = { engine.setEnabled(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SoftWhite,
                        checkedTrackColor = SleepPurple,
                        uncheckedThumbColor = MutedText,
                        uncheckedTrackColor = SurfaceRaised,
                    ),
                )
            }

            SoundscapeMixerContent(
                state = mixState,
                onPresetClick = engine::applyPreset,
                onMasterVolumeChange = engine::setMasterVolume,
                onChannelVolumeChange = engine::setChannelVolume,
                onSilenceClick = engine::silenceAll,
            )
        }
    }
}

@Composable
fun SoundscapeStudioRoute(
    engine: SoundscapeEngine,
    onBackClick: () -> Unit,
) {
    val mixState by engine.state.collectAsState()
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SleepFlowSpacing.lg)
                .padding(top = SleepFlowSpacing.md, bottom = SleepFlowSpacing.xl),
        ) {
            SleepFlowTopBar(
                title = "Soundscape Studio",
                onBackClick = onBackClick,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.md),
            ) {
                SleepFlowCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (mixState.isEnabled) "Layering live ambiance" else "Ready to blend",
                                style = MaterialTheme.typography.titleMedium,
                                color = SoftWhite,
                            )
                            Text(
                                text = "Blend rain, ocean waves, brown noise, and warm tones. Runs 100% offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText,
                            )
                        }
                        Switch(
                            checked = mixState.isEnabled,
                            onCheckedChange = { engine.setEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = SoftWhite,
                                checkedTrackColor = SleepPurple,
                                uncheckedThumbColor = MutedText,
                                uncheckedTrackColor = SurfaceRaised,
                            ),
                        )
                    }
                }

                SoundscapeMixerContent(
                    state = mixState,
                    onPresetClick = engine::applyPreset,
                    onMasterVolumeChange = engine::setMasterVolume,
                    onChannelVolumeChange = engine::setChannelVolume,
                    onSilenceClick = engine::silenceAll,
                )

                Spacer(modifier = Modifier.height(SleepFlowSpacing.xs))
                SleepFlowSecondaryButton(
                    text = "Done",
                    onClick = onBackClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundscapeMixerContent(
    state: SoundscapeMixState,
    onPresetClick: (SoundscapePreset) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onChannelVolumeChange: (SoundscapeChannel, Float) -> Unit,
    onSilenceClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Atmosphere Presets",
                    style = MaterialTheme.typography.titleSmall,
                    color = Lavender,
                )
                if (state.hasActiveChannels()) {
                    TextButton(onClick = onSilenceClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = "Silence all",
                            tint = MutedText,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Silence all",
                            color = MutedText,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
            ) {
                SoundscapePreset.entries.forEach { preset ->
                    SleepFlowSelectableChip(
                        label = preset.title,
                        selected = state.activePreset == preset,
                        onClick = { onPresetClick(preset) },
                    )
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = SurfaceRaised.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, SubtleBorder),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SleepFlowSpacing.md),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Master level",
                            tint = Lavender,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Master Blend Level",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = SoftWhite,
                        )
                    }
                    Text(
                        text = "${(state.masterVolume * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = Lavender,
                    )
                }
                Slider(
                    value = state.masterVolume,
                    onValueChange = onMasterVolumeChange,
                    colors = SliderDefaults.colors(
                        thumbColor = Lavender,
                        activeTrackColor = SleepPurple,
                        inactiveTrackColor = SubtleBorder,
                    ),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm)) {
            SoundscapeChannel.entries.forEach { channel ->
                val value = state.volumeOf(channel)
                val active = value > 0.01f
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (active) SleepPurple.copy(alpha = 0.14f) else SurfaceRaised.copy(alpha = 0.35f),
                    border = BorderStroke(
                        1.dp,
                        if (active) SleepPurple.copy(alpha = 0.45f) else SubtleBorder.copy(alpha = 0.6f),
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SleepFlowSpacing.md, vertical = SleepFlowSpacing.sm),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) SleepPurple.copy(alpha = 0.28f) else SurfaceNavy,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = channelIcon(channel),
                                        contentDescription = channel.title,
                                        tint = if (active) Lavender else MutedText,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = channel.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (active) SoftWhite else MutedText,
                                    )
                                    Text(
                                        text = channel.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedText,
                                    )
                                }
                            }
                            Text(
                                text = "${(value * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) Lavender else MutedText,
                            )
                        }
                        Slider(
                            value = value,
                            onValueChange = { onChannelVolumeChange(channel, it) },
                            colors = SliderDefaults.colors(
                                thumbColor = if (active) Lavender else MutedText,
                                activeTrackColor = SleepPurple,
                                inactiveTrackColor = SubtleBorder,
                            ),
                        )
                    }
                }
            }
        }
    }
}
