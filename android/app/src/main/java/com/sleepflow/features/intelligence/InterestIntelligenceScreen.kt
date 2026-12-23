package com.sleepflow.features.intelligence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.domain.model.InterestProfileItem
import com.sleepflow.domain.repository.IntelligenceRepository
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun InterestIntelligenceRoute(
    intelligenceRepository: IntelligenceRepository,
    onBackClick: () -> Unit,
) {
    val viewModel: InterestIntelligenceViewModel = viewModel(
        factory = InterestIntelligenceViewModel.Factory(intelligenceRepository),
    )
    val uiState by viewModel.uiState.collectAsState()

    InterestIntelligenceScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onToggleAvoid = viewModel::toggleAvoid,
        onConfirmReset = viewModel::resetProfile,
    )
}

@Composable
fun InterestIntelligenceScreen(
    uiState: InterestIntelligenceUiState,
    onBackClick: () -> Unit,
    onToggleAvoid: (InterestProfileItem) -> Unit,
    onConfirmReset: () -> Unit,
) {
    var showResetDialog by remember { mutableStateOf(false) }

    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = "AI interest profile",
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
                    Text(
                        text = "Inspect how SleepFlow understands your bedtime interests, avoid topics you don't want at night, or reset anytime.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                uiState.statusMessage?.let { msg ->
                    item {
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                uiState.errorMessage?.let { err ->
                    item {
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }

                if (uiState.profile.longTerm.isNotEmpty()) {
                    item {
                        Text("Long-term", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    }
                    items(uiState.profile.longTerm, key = { "lt_${it.topic}" }) { topic ->
                        InterestTopicCard(item = topic, onToggleAvoid = { onToggleAvoid(topic) })
                    }
                }
                if (uiState.profile.emerging.isNotEmpty()) {
                    item {
                        Text("Emerging", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    }
                    items(uiState.profile.emerging, key = { "em_${it.topic}" }) { topic ->
                        InterestTopicCard(item = topic, onToggleAvoid = { onToggleAvoid(topic) })
                    }
                }
                if (uiState.profile.avoided.isNotEmpty()) {
                    item {
                        Text("Avoided at bedtime", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    }
                    items(uiState.profile.avoided, key = { "av_${it.topic}" }) { topic ->
                        InterestTopicCard(item = topic, onToggleAvoid = { onToggleAvoid(topic) })
                    }
                }
                item { Spacer(Modifier.height(SleepFlowSpacing.sm)) }
            }

            SleepFlowSecondaryButton(
                text = "Reset inferred profile",
                onClick = { showResetDialog = true },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(SleepFlowSpacing.sm))
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = SurfaceNavy,
            title = { Text("Reset inferred interests?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    "This clears learned topic weights and signal history. Your onboarding selections remain untouched.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onConfirmReset()
                    },
                ) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.secondary)
                }
            },
        )
    }
}

@Composable
private fun InterestTopicCard(
    item: InterestProfileItem,
    onToggleAvoid: () -> Unit,
) {
    val label = item.topic.replace("_", " ").replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
    }
    val sourceLabel = item.source.replace("_", " ").replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
    }
    SleepFlowCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "Score ${(item.score * 100).roundToInt()}% · Confidence ${(item.confidence * 100).roundToInt()}% · $sourceLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onToggleAvoid) {
                Text(
                    text = if (item.isAvoided) "Allow" else "Avoid",
                    color = if (item.isAvoided) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
