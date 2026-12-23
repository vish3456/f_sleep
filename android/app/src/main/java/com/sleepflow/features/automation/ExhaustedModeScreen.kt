package com.sleepflow.features.automation

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.model.AutomationCandidate
import com.sleepflow.domain.model.AutomationMode
import com.sleepflow.domain.repository.AutomationRepository
import kotlin.math.roundToInt

@Composable
fun ExhaustedModeRoute(
    automationRepository: AutomationRepository,
    autoRunOnStart: Boolean = false,
    onBackClick: () -> Unit,
    onPlayNativeFallback: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: ExhaustedModeViewModel = viewModel(
        factory = ExhaustedModeViewModel.Factory(automationRepository, autoRunOnStart),
    )
    val uiState by viewModel.uiState.collectAsState()

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    LaunchedEffect(uiState.pendingHandoffUrl) {
        val url = uiState.pendingHandoffUrl
        if (!url.isNullOrBlank()) {
            openUrl(url)
            viewModel.consumePendingHandoffUrl()
        }
    }

    ExhaustedModeScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onToggleExhaustedMode = viewModel::toggleExhaustedMode,
        onSelectMode = viewModel::selectMode,
        onFindBestPickClick = { viewModel.executeAutoPick() },
        onConfirmOpenClick = viewModel::confirmSelectedHandoff,
        onPickAnotherClick = viewModel::pickAnother,
        onOpenUrl = openUrl,
        onPlayNativeFallback = onPlayNativeFallback,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExhaustedModeScreen(
    uiState: ExhaustedModeUiState,
    onBackClick: () -> Unit,
    onToggleExhaustedMode: (Boolean) -> Unit,
    onSelectMode: (AutomationMode) -> Unit,
    onFindBestPickClick: () -> Unit,
    onConfirmOpenClick: () -> Unit,
    onPickAnotherClick: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onPlayNativeFallback: () -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = "Exhausted mode",
                onBackClick = onBackClick,
            )

            if (uiState.isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                }
                return@Column
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                item {
                    SleepFlowCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.exhaustedModeEnabled) {
                                        "Exhausted Mode is ON"
                                    } else {
                                        "Exhausted Mode is OFF"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Automatically searches YouTube from your favorite topics and picks the calmest best match.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.exhaustedModeEnabled,
                                onCheckedChange = onToggleExhaustedMode,
                            )
                        }
                        if (uiState.topTopics.isNotEmpty()) {
                            Spacer(Modifier.height(SleepFlowSpacing.xs))
                            Text(
                                text = "Using: ${uiState.topTopics.take(3).joinToString(", ") { it.replace("_", " ") }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "Automation style",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        AutomationMode.entries.forEach { mode ->
                            SleepFlowSelectableChip(
                                label = mode.displayName,
                                selected = uiState.automationMode == mode,
                                onClick = { onSelectMode(mode) },
                            )
                        }
                    }
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = uiState.automationMode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (uiState.isSearching) {
                    item {
                        SleepFlowCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                                Text(
                                    text = "Searching YouTube for your calmest match...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                uiState.statusMessage?.let { msg ->
                    item {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }

                uiState.errorMessage?.let { err ->
                    item {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                uiState.selectedPick?.let { pick ->
                    item {
                        SelectedPickCard(
                            pick = pick,
                            searchQuery = uiState.searchQuery,
                            requiresConfirmation = uiState.requiresConfirmation,
                            isSearching = uiState.isSearching,
                            disclosure = uiState.disclosure,
                            onOpenClick = {
                                if (uiState.requiresConfirmation) {
                                    onConfirmOpenClick()
                                } else {
                                    pick.externalUrl?.let(onOpenUrl)
                                }
                            },
                            onPickAnotherClick = onPickAnotherClick,
                            onPlayNativeFallback = onPlayNativeFallback,
                        )
                    }
                } ?: item {
                    SleepFlowPrimaryButton(
                        text = "Auto-pick on YouTube",
                        onClick = onFindBestPickClick,
                        enabled = !uiState.isSearching,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    SleepFlowSecondaryButton(
                        text = "Use SleepFlow audio instead",
                        onClick = onPlayNativeFallback,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (!uiState.youtubeLiveSearchAvailable && !uiState.setupHint.isNullOrBlank()) {
                    item {
                        SleepFlowCard {
                            Text(
                                text = "Live YouTube search note",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                            Spacer(Modifier.height(SleepFlowSpacing.xs))
                            Text(
                                text = uiState.setupHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (uiState.alternatives.isNotEmpty()) {
                    item {
                        Text(
                            text = "Runner-up matches",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    items(uiState.alternatives, key = { it.contentId }) { alt ->
                        SleepFlowCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = alt.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${alt.matchPercent}% match · ${alt.creator ?: "YouTube"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                alt.externalUrl?.let { url ->
                                    TextButton(onClick = { onOpenUrl(url) }) {
                                        Text("Open")
                                    }
                                }
                            }
                        }
                    }
                }

                if (uiState.recentEvents.isNotEmpty()) {
                    item {
                        Text(
                            text = "Recent auto-picks",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    items(uiState.recentEvents.take(5), key = { it.eventId }) { evt ->
                        SleepFlowCard {
                            Text(
                                text = evt.selectedTitle ?: evt.trigger.replace("_", " "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            evt.reason?.let { r ->
                                Text(
                                    text = r,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(SleepFlowSpacing.lg)) }
            }
        }
    }
}

@Composable
private fun SelectedPickCard(
    pick: AutomationCandidate,
    searchQuery: String?,
    requiresConfirmation: Boolean,
    isSearching: Boolean,
    disclosure: String,
    onOpenClick: () -> Unit,
    onPickAnotherClick: () -> Unit,
    onPlayNativeFallback: () -> Unit,
) {
    val sourceLabel = when (pick.sourceOrigin) {
        "youtube_live_api" -> "Live YouTube API"
        "saved_youtube_library" -> "Saved YouTube"
        "youtube_smart_search" -> "Smart Search"
        else -> "SleepFlow Native"
    }
    val durationLabel = pick.durationSeconds?.let { "${(it / 60f).roundToInt().coerceAtLeast(1)} min" }

    SleepFlowCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "#1 Pick · ${pick.matchPercent}% match",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(
                text = sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(SleepFlowSpacing.xs))
        Text(
            text = pick.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val meta = listOfNotNull(pick.creator, durationLabel).joinToString(" · ")
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(SleepFlowSpacing.xs))
        Text(
            text = "Why SleepFlow picked this: ${pick.reason}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!searchQuery.isNullOrBlank()) {
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = "Query: \"$searchQuery\"",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }

        Spacer(Modifier.height(SleepFlowSpacing.sm))
        SleepFlowPrimaryButton(
            text = if (requiresConfirmation) "Confirm & open on YouTube" else "Open on YouTube",
            onClick = onOpenClick,
            enabled = !isSearching && !pick.externalUrl.isNullOrBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(SleepFlowSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
        ) {
            SleepFlowSecondaryButton(
                text = "Pick another",
                onClick = onPickAnotherClick,
                enabled = !isSearching,
                modifier = Modifier.weight(1f),
            )
            SleepFlowSecondaryButton(
                text = "SleepFlow audio",
                onClick = onPlayNativeFallback,
                modifier = Modifier.weight(1f),
            )
        }

        if (disclosure.isNotBlank()) {
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = disclosure,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
