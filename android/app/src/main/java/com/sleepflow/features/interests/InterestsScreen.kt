package com.sleepflow.features.interests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSelectableChip
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.model.ContentCategory
import com.sleepflow.domain.repository.ProfileRepository

@Composable
fun InterestsRoute(
    profileRepository: ProfileRepository,
    isEditMode: Boolean,
    onBackClick: (() -> Unit)?,
    onSaved: () -> Unit,
) {
    val viewModel: InterestsViewModel = viewModel(
        factory = InterestsViewModel.Factory(profileRepository),
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.saveCompleted) {
        if (uiState.saveCompleted) onSaved()
    }

    InterestsScreen(
        uiState = uiState,
        isEditMode = isEditMode,
        onBackClick = onBackClick,
        onToggleInterest = viewModel::toggleInterest,
        onSaveClick = viewModel::saveInterests,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InterestsScreen(
    uiState: InterestsUiState,
    isEditMode: Boolean,
    onBackClick: (() -> Unit)?,
    onToggleInterest: (String) -> Unit,
    onSaveClick: () -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = if (isEditMode) "Edit interests" else "Step 1 of 3",
                onBackClick = onBackClick,
            )
            Spacer(Modifier.height(SleepFlowSpacing.md))
            Text(
                text = "What helps you unwind?",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = "Choose topics you enjoy. You can change these anytime.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(SleepFlowSpacing.lg))

            if (uiState.isLoading) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                    ) {
                        ContentCategory.entries.forEach { category ->
                            SleepFlowSelectableChip(
                                label = category.displayName,
                                selected = category.key in uiState.selectedKeys,
                                onClick = { onToggleInterest(category.key) },
                            )
                        }
                    }
                }
            }

            uiState.errorMessage?.let { error ->
                Spacer(Modifier.height(SleepFlowSpacing.xs))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(SleepFlowSpacing.md))
            SleepFlowPrimaryButton(
                text = if (isEditMode) "Save interests" else "Continue",
                onClick = onSaveClick,
                isLoading = uiState.isSaving,
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(SleepFlowSpacing.md))
        }
    }
}
