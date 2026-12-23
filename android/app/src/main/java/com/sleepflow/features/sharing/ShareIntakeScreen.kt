package com.sleepflow.features.sharing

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.model.ContentCategory
import com.sleepflow.domain.model.IncomingSharePayload
import com.sleepflow.domain.repository.SavedContentRepository
import java.util.Locale

@Composable
fun ShareIntakeRoute(
    savedContentRepository: SavedContentRepository,
    payload: IncomingSharePayload,
    onCancelClick: () -> Unit,
    onConfirmed: () -> Unit,
) {
    val viewModel: ShareIntakeViewModel = viewModel(
        key = payload.sharedText,
        factory = ShareIntakeViewModel.Factory(savedContentRepository, payload),
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.confirmed) {
        if (uiState.confirmed) onConfirmed()
    }

    ShareIntakeScreen(
        uiState = uiState,
        onCancelClick = onCancelClick,
        onSelectCategory = viewModel::selectCategory,
        onTopicsChanged = viewModel::onTopicsChanged,
        onToggleConsent = viewModel::toggleInfluenceRecommendations,
        onConfirmClick = viewModel::confirmAndSave,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareIntakeScreen(
    uiState: ShareIntakeUiState,
    onCancelClick: () -> Unit,
    onSelectCategory: (ContentCategory) -> Unit,
    onTopicsChanged: (String) -> Unit,
    onToggleConsent: (Boolean) -> Unit,
    onConfirmClick: () -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = "Save to SleepFlow",
                onBackClick = onCancelClick,
            )

            if (uiState.isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.height(SleepFlowSpacing.sm))
                    Text(
                        text = "Analyzing shared content...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                return@Column
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.md),
            ) {
                uiState.savedItem?.let { item ->
                    SleepFlowCard {
                        val providerLabel = item.provider.replaceFirstChar {
                            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
                        }
                        val capabilityLabel = when (item.playbackCapability) {
                            "native_audio" -> "Plays natively"
                            "read_aloud" -> "Read-aloud / saved"
                            else -> "Opens in $providerLabel"
                        }
                        Text(
                            text = "$providerLabel · $capabilityLabel" +
                                if (item.isDuplicate) " · Already saved" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        item.creator?.let { creator ->
                            Text(
                                text = creator,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = "Bedtime suitability: ${item.bedtimeSuitability.replaceFirstChar { it.uppercase() }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        item.suitabilityNote?.let { note ->
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!item.metadataAccessible) {
                            Spacer(Modifier.height(SleepFlowSpacing.xs))
                            Text(
                                text = "Preview metadata wasn't accessible for this link, so we saved the link and let you confirm the topic below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = "Confirm category",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        ContentCategory.entries.forEach { category ->
                            SleepFlowSelectableChip(
                                label = category.displayName,
                                selected = uiState.selectedCategory == category,
                                onClick = { onSelectCategory(category) },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = uiState.topicsInput,
                        onValueChange = onTopicsChanged,
                        label = { Text("Topics (comma separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SleepFlowCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Use for recommendations",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Sharing doesn't automatically mean you like it. Enable only if you want similar bedtime picks.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.influenceRecommendations,
                                onCheckedChange = onToggleConsent,
                            )
                        }
                    }
                }

                uiState.errorMessage?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Spacer(Modifier.height(SleepFlowSpacing.sm))
            SleepFlowPrimaryButton(
                text = "Confirm & Open Library",
                onClick = onConfirmClick,
                isLoading = uiState.isSaving,
                enabled = uiState.savedItem != null,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(SleepFlowSpacing.sm))
        }
    }
}
