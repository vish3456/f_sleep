package com.sleepflow.features.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowTopBar
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SurfaceRaised
import com.sleepflow.domain.model.EveningRhythmInsights
import com.sleepflow.domain.repository.SessionRepository
import java.util.Locale

@Composable
fun HistoryRoute(
    sessionRepository: SessionRepository,
    onBackClick: () -> Unit,
) {
    val viewModel: HistoryViewModel = viewModel(
        factory = HistoryViewModel.Factory(sessionRepository),
    )
    val uiState by viewModel.uiState.collectAsState()

    HistoryScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onRetryClick = viewModel::loadHistory,
    )
}

@Composable
fun HistoryScreen(
    uiState: HistoryUiState,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = "Evening rhythm & history",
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

                uiState.errorMessage != null -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        TextButton(onClick = onRetryClick) {
                            Text("Retry", color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm),
                    ) {
                        uiState.insights?.let { insights ->
                            item(key = "evening_insights") {
                                EveningRhythmInsightsCard(insights = insights)
                            }
                        }

                        if (uiState.sessions.isEmpty()) {
                            item(key = "empty_history") {
                                SleepFlowCard {
                                    Text(
                                        text = "No past evenings yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = SoftWhite,
                                    )
                                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                                    Text(
                                        text = "Your calm bedtime sessions will appear quietly here.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MutedText,
                                    )
                                }
                            }
                        } else {
                            item(key = "recent_label") {
                                Text(
                                    text = "Recent evenings",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Lavender,
                                    modifier = Modifier.padding(top = SleepFlowSpacing.xs),
                                )
                            }
                            items(uiState.sessions, key = { it.sessionId }) { session ->
                                val dateLabel = session.startedAt.take(10)
                                val statusLabel = session.status.replaceFirstChar {
                                    if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
                                }
                                val storyLabel = if (session.itemsPlayedCount == 1) "1 story" else "${session.itemsPlayedCount} stories"
                                SleepFlowCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SoftWhite,
                                        )
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Lavender,
                                        )
                                    }
                                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                                    Text(
                                        text = "${session.configuredDurationMinutes} min timer · $storyLabel",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MutedText,
                                    )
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

@Composable
private fun EveningRhythmInsightsCard(insights: EveningRhythmInsights) {
    SleepFlowCard {
        Text(
            text = "Evening Rhythm Insights",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = SoftWhite,
        )
        Spacer(Modifier.height(SleepFlowSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            InsightStat(value = "${insights.totalSessions}", label = "Evenings")
            InsightStat(value = "${insights.totalCalmMinutes}m", label = "Calm time")
            InsightStat(value = "${insights.averageDurationMinutes}m", label = "Avg timer")
        }

        if (insights.favoriteCategories.isNotEmpty()) {
            Spacer(Modifier.height(SleepFlowSpacing.md))
            Text(
                text = "Most enjoyed themes",
                style = MaterialTheme.typography.labelLarge,
                color = Lavender,
            )
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            insights.favoriteCategories.forEach { cat ->
                val displayName = cat.category.replace("_", " ").replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftWhite,
                        )
                        Text(
                            text = "${(cat.share * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedText,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(SurfaceRaised),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(cat.share.coerceIn(0.08f, 1f))
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(SleepPurple),
                        )
                    }
                }
            }
        }

        if (insights.calmTip.isNotBlank()) {
            Spacer(Modifier.height(SleepFlowSpacing.md))
            Text(
                text = insights.calmTip,
                style = MaterialTheme.typography.bodySmall,
                color = Lavender,
            )
        }
        Spacer(Modifier.height(SleepFlowSpacing.xs))
        Text(
            text = insights.disclaimer,
            style = MaterialTheme.typography.labelSmall,
            color = MutedText,
        )
    }
}

@Composable
private fun InsightStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Lavender,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MutedText,
        )
    }
}
