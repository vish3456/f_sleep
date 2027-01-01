package com.sleepflow.features.home

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowQuickTile
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTextField
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepFlowTheme
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SurfaceRaised
import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.repository.AutomationRepository
import com.sleepflow.domain.repository.ProfileRepository
import java.util.Locale

private val STORY_SPARKS = listOf(
    "Deep Space",
    "Rainy Mystery",
    "Ancient Myth",
    "Forest Walk",
)

private val QUICK_TIMERS = listOf(15, 30, 45, 60, 90)

@Composable
fun HomeRoute(
    profileRepository: ProfileRepository,
    automationRepository: AutomationRepository? = null,
    refreshKey: Int,
    onStartNightClick: () -> Unit,
    onStartCustomStory: (topic: String, styleKey: String?) -> Unit = { _, _ -> onStartNightClick() },
    onToggleExhaustedAutoRun: () -> Unit = {},
    onOpenExhaustedModeClick: () -> Unit = {},
    onBreathingClick: () -> Unit = {},
    onSoundscapesClick: () -> Unit = {},
    onConstellationClick: () -> Unit = {},
    onSleepArcClick: () -> Unit = {},
    onArchitectClick: () -> Unit = {},
    onEditInterestsClick: () -> Unit,
    onLibraryClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(profileRepository, automationRepository),
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(refreshKey) {
        if (refreshKey > 0) viewModel.refreshProfile()
    }

    HomeScreen(
        uiState = uiState,
        onStartNightClick = {
            val mood = uiState.selectedMood
            if (mood != null) {
                onStartCustomStory(mood.suggestedTopic, mood.suggestedStyle.key)
            } else {
                onStartNightClick()
            }
        },
        onStartCustomPrompt = { prompt ->
            val cleaned = prompt.trim()
            if (cleaned.isNotEmpty()) {
                viewModel.recordPromptUsed(cleaned)
                onStartCustomStory(cleaned, uiState.selectedMood?.suggestedStyle?.key)
            }
        },
        onSelectTimer = viewModel::selectQuickTimer,
        onSelectMood = viewModel::selectMood,
        onCustomPromptChange = viewModel::onCustomPromptChange,
        onToggleExhaustedMode = { enabled ->
            viewModel.setExhaustedMode(enabled, onEnabledLaunch = onToggleExhaustedAutoRun)
        },
        onOpenExhaustedModeClick = onOpenExhaustedModeClick,
        onBreathingClick = onBreathingClick,
        onSoundscapesClick = onSoundscapesClick,
        onConstellationClick = onConstellationClick,
        onSleepArcClick = onSleepArcClick,
        onArchitectClick = onArchitectClick,
        onRetryClick = viewModel::refreshProfile,
        onEditInterestsClick = onEditInterestsClick,
        onLibraryClick = onLibraryClick,
        onHistoryClick = onHistoryClick,
        onSettingsClick = onSettingsClick,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onStartNightClick: () -> Unit,
    onStartCustomPrompt: (String) -> Unit = {},
    onSelectTimer: (Int) -> Unit = {},
    onSelectMood: (EveningMood) -> Unit = {},
    onCustomPromptChange: (String) -> Unit = {},
    onToggleExhaustedMode: (Boolean) -> Unit = {},
    onOpenExhaustedModeClick: () -> Unit = {},
    onBreathingClick: () -> Unit = {},
    onSoundscapesClick: () -> Unit = {},
    onConstellationClick: () -> Unit = {},
    onSleepArcClick: () -> Unit = {},
    onArchitectClick: () -> Unit = {},
    onRetryClick: () -> Unit,
    onEditInterestsClick: () -> Unit,
    onLibraryClick: () -> Unit = {},
    onHistoryClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MidnightBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.md),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.greeting,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = SoftWhite,
                    )
                    Text(
                        text = "Zero scrolling. Just calm stories & soundscapes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedText,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = SleepPurple.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SleepPurple.copy(alpha = 0.35f)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = "SleepFlow",
                        tint = Lavender,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp),
                    )
                }
            }

            // Hero Tonight Card with Mood Check-in + Quick-dial Timer + Primary CTA
            SleepFlowCard {
                Text(
                    text = "How do you feel tonight?",
                    style = MaterialTheme.typography.titleSmall,
                    color = Lavender,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    EveningMood.entries.forEach { mood ->
                        SleepFlowSelectableChip(
                            label = mood.label,
                            selected = uiState.selectedMood == mood,
                            onClick = { onSelectMood(mood) },
                        )
                    }
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
                Text(
                    text = "Sleep timer",
                    style = MaterialTheme.typography.labelLarge,
                    color = MutedText,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    QUICK_TIMERS.forEach { mins ->
                        SleepFlowSelectableChip(
                            label = "${mins}m",
                            selected = uiState.defaultSessionMinutes == mins,
                            onClick = { onSelectTimer(mins) },
                        )
                    }
                }

                Spacer(Modifier.height(SleepFlowSpacing.md))
                SleepFlowPrimaryButton(
                    text = if (uiState.selectedMood != null) {
                        "Start my night · ${uiState.selectedMood.label}"
                    } else {
                        "Start my night"
                    },
                    onClick = onStartNightClick,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        color = Lavender,
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(SleepFlowSpacing.xs)
                            .size(20.dp),
                    )
                } else {
                    Text(
                        text = String.format(
                            Locale.US,
                            "%d min · %s · %s (%.2fx) · %d topics",
                            uiState.defaultSessionMinutes,
                            AppLanguage.fromCode(uiState.languageCode).nativeLabel,
                            uiState.narrationStyle.displayName,
                            uiState.narrationSpeed,
                            uiState.interestCount,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Custom AI Story Prompt
            SleepFlowCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Lavender,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Ask SleepFlow for any story",
                        style = MaterialTheme.typography.titleSmall,
                        color = SoftWhite,
                    )
                }
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                SleepFlowTextField(
                    value = uiState.customPrompt,
                    onValueChange = onCustomPromptChange,
                    label = "e.g., quiet lighthouse in Scotland...",
                )
                if (uiState.trieSuggestions.isNotEmpty()) {
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = "Instant Trie matches",
                        style = MaterialTheme.typography.labelSmall,
                        color = Lavender,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        uiState.trieSuggestions.forEach { sug ->
                            SleepFlowSelectableChip(
                                label = sug.text,
                                selected = false,
                                onClick = { onStartCustomPrompt(sug.text) },
                            )
                        }
                    }
                } else if (uiState.recentPrompts.isNotEmpty()) {
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = "Recent evenings (LRU)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedText,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        uiState.recentPrompts.forEach { recent ->
                            SleepFlowSelectableChip(
                                label = recent,
                                selected = false,
                                onClick = { onStartCustomPrompt(recent) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                ) {
                    STORY_SPARKS.forEach { spark ->
                        SleepFlowSelectableChip(
                            label = spark,
                            selected = false,
                            onClick = { onStartCustomPrompt(spark) },
                        )
                    }
                }
                if (uiState.customPrompt.isNotBlank()) {
                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    SleepFlowSecondaryButton(
                        text = "Create & play story",
                        onClick = { onStartCustomPrompt(uiState.customPrompt) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Exhausted Mode Quick Card
            SleepFlowCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Exhausted mode · Auto-pick YouTube",
                            style = MaterialTheme.typography.titleSmall,
                            color = SoftWhite,
                        )
                        Text(
                            text = "Toggle on to instantly search YouTube for your calm match.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText,
                        )
                    }
                    Switch(
                        checked = uiState.exhaustedModeEnabled,
                        onCheckedChange = onToggleExhaustedMode,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SoftWhite,
                            checkedTrackColor = SleepPurple,
                            uncheckedThumbColor = MutedText,
                            uncheckedTrackColor = SurfaceRaised,
                        ),
                    )
                }
            }

            // Studio & Sanctuary 2-Column Grid
            Text(
                text = "Sleep Studio",
                style = MaterialTheme.typography.titleSmall,
                color = Lavender,
            )
            SleepFlowQuickTile(
                icon = Icons.Rounded.Psychology,
                title = "Cognitive Architect",
                subtitle = "Bayesian bandit + logic rule-engine night planner",
                badge = "LOGIC",
                accentColor = Color(0xFF7EC8C1),
                onClick = onArchitectClick,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                SleepFlowQuickTile(
                    icon = Icons.Rounded.Hub,
                    title = "Mind Constellation",
                    subtitle = "PageRank & Dijkstra graph",
                    badge = "GRAPH",
                    accentColor = Color(0xFFF3D59B),
                    onClick = onConstellationClick,
                    modifier = Modifier.weight(1f),
                )
                SleepFlowQuickTile(
                    icon = Icons.Rounded.Timeline,
                    title = "Sleep-Arc DP",
                    subtitle = "Optimal timer story arc",
                    badge = "OPT",
                    accentColor = Color(0xFF9C8CFF),
                    onClick = onSleepArcClick,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                SleepFlowQuickTile(
                    icon = Icons.Rounded.SelfImprovement,
                    title = "Breathing Studio",
                    subtitle = "4-7-8 & box calm",
                    badge = "PRO",
                    accentColor = Color(0xFF7B9CFF),
                    onClick = onBreathingClick,
                    modifier = Modifier.weight(1f),
                )
                SleepFlowQuickTile(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Soundscapes",
                    subtitle = "Rain, brown & waves",
                    badge = "LIVE",
                    accentColor = Color(0xFF7EC8C1),
                    onClick = onSoundscapesClick,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                SleepFlowQuickTile(
                    icon = Icons.Rounded.PlayCircleOutline,
                    title = "YouTube Auto-Pick",
                    subtitle = "Hands-free calm match",
                    accentColor = Color(0xFF9C7CFF),
                    onClick = onOpenExhaustedModeClick,
                    modifier = Modifier.weight(1f),
                )
                SleepFlowQuickTile(
                    icon = Icons.Rounded.Bookmarks,
                    title = "Saved Library",
                    subtitle = "Stories & shared links",
                    accentColor = Color(0xFFB38BFF),
                    onClick = onLibraryClick,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
            ) {
                SleepFlowQuickTile(
                    icon = Icons.Rounded.Insights,
                    title = "Evening Rhythm",
                    subtitle = "Insights & history",
                    accentColor = Color(0xFF8AA8FF),
                    onClick = onHistoryClick,
                    modifier = Modifier.weight(1f),
                )
                SleepFlowQuickTile(
                    icon = Icons.Rounded.Tune,
                    title = "Settings",
                    subtitle = "Voice, privacy & apps",
                    accentColor = Color(0xFF9BA3C2),
                    onClick = onSettingsClick,
                    modifier = Modifier.weight(1f),
                )
            }

            TextButton(
                onClick = onEditInterestsClick,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("Edit topics & interests", color = Lavender)
            }

            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = onRetryClick,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Retry", color = Lavender)
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF080B18)
@Composable
private fun HomeScreenPreview() {
    SleepFlowTheme {
        HomeScreen(
            uiState = HomeUiState(
                displayName = "Aarav",
                defaultSessionMinutes = 45,
                interestCount = 4,
            ),
            onStartNightClick = {},
            onRetryClick = {},
            onEditInterestsClick = {},
            onSettingsClick = {},
        )
    }
}
