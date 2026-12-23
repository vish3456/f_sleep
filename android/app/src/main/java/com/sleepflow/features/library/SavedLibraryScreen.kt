package com.sleepflow.features.library

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.model.ContentCategory
import com.sleepflow.domain.model.SavedContentItem
import com.sleepflow.domain.repository.SavedContentRepository
import java.util.Locale

@Composable
fun SavedLibraryRoute(
    savedContentRepository: SavedContentRepository,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: SavedLibraryViewModel = viewModel(
        factory = SavedLibraryViewModel.Factory(savedContentRepository),
    )
    val uiState by viewModel.uiState.collectAsState()

    SavedLibraryScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onRetryClick = viewModel::loadLibrary,
        onToggleConsent = viewModel::toggleConsent,
        onRemoveClick = viewModel::removeItem,
        onOpenExternalClick = { url ->
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
            }
        },
    )
}

@Composable
fun SavedLibraryScreen(
    uiState: SavedLibraryUiState,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
    onToggleConsent: (SavedContentItem, Boolean) -> Unit,
    onRemoveClick: (String) -> Unit,
    onOpenExternalClick: (String) -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = "Saved library",
                onBackClick = onBackClick,
            )

            when {
                uiState.isLoading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
                    }
                }

                uiState.items.isEmpty() && uiState.errorMessage == null -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "Your library is empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(SleepFlowSpacing.xs))
                        Text(
                            text = "Share links from YouTube, Spotify, Reddit, or your browser to SleepFlow — or tap Save during a story.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    uiState.errorMessage?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = onRetryClick) {
                            Text("Retry", color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
                    ) {
                        items(uiState.items, key = { it.savedId }) { item ->
                            val providerLabel = item.provider.replaceFirstChar {
                                if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
                            }
                            val categoryLabel = ContentCategory.fromKey(item.category)?.displayName
                                ?: item.category
                            SleepFlowCard {
                                Text(
                                    text = "$providerLabel · $categoryLabel · ${item.bedtimeSuitability.replaceFirstChar { it.uppercase() }} fit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                Spacer(Modifier.height(SleepFlowSpacing.xs))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (item.topics.isNotEmpty()) {
                                    Text(
                                        text = item.topics.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(SleepFlowSpacing.xs))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Use for recommendations",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Switch(
                                        checked = item.influenceRecommendations,
                                        onCheckedChange = { enabled -> onToggleConsent(item, enabled) },
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    item.externalUrl?.let { url ->
                                        TextButton(onClick = { onOpenExternalClick(url) }) {
                                            Text("Open externally", color = MaterialTheme.colorScheme.secondary)
                                        }
                                    }
                                    TextButton(onClick = { onRemoveClick(item.savedId) }) {
                                        Text("Remove", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(SleepFlowSpacing.lg)) }
                    }
                }
            }
        }
    }
}
