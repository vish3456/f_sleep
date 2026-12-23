package com.sleepflow.features.integrations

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.domain.model.ProviderDiscoveredItem
import com.sleepflow.domain.model.ProviderIntegration
import com.sleepflow.domain.repository.IntegrationRepository

@Composable
fun ConnectedAppsRoute(
    integrationRepository: IntegrationRepository,
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: ConnectedAppsViewModel = viewModel(
        factory = ConnectedAppsViewModel.Factory(integrationRepository),
    )
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(uiState.pendingOAuthUrl) {
        val url = uiState.pendingOAuthUrl
        if (url != null) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
            viewModel.consumePendingOAuthUrl()
        }
    }

    ConnectedAppsScreen(
        uiState = uiState,
        onBackClick = onBackClick,
        onConnectRssFeed = viewModel::connectRssFeed,
        onConnectOAuth = viewModel::connectOAuthProvider,
        onDiscoverEpisodes = viewModel::discoverEpisodes,
        onDisconnect = viewModel::disconnect,
        onOpenExternalUrl = { url ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        },
        onRefreshClick = viewModel::loadProviders,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectedAppsScreen(
    uiState: ConnectedAppsUiState,
    onBackClick: () -> Unit,
    onConnectRssFeed: (feedUrl: String, displayLabel: String?) -> Unit,
    onConnectOAuth: (String) -> Unit,
    onDiscoverEpisodes: (String) -> Unit,
    onDisconnect: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onRefreshClick: () -> Unit,
) {
    var showRssDialog by remember { mutableStateOf(false) }

    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.sm),
        ) {
            SleepFlowTopBar(
                title = "Connected apps",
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
                        text = "Connect supported content sources with explicit consent. OAuth tokens are encrypted on the backend and never stored on your phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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

                items(uiState.providers, key = { it.provider }) { provider ->
                    ProviderIntegrationCard(
                        provider = provider,
                        episodes = uiState.discoveredEpisodes[provider.provider].orEmpty(),
                        isBusy = uiState.isBusy,
                        onConnectRssClick = { showRssDialog = true },
                        onConnectOAuthClick = { onConnectOAuth(provider.provider) },
                        onDiscoverClick = { onDiscoverEpisodes(provider.provider) },
                        onDisconnectClick = { onDisconnect(provider.provider) },
                        onOpenExternalUrl = onOpenExternalUrl,
                    )
                }

                item {
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    SleepFlowSecondaryButton(
                        text = "Refresh status",
                        onClick = onRefreshClick,
                        enabled = !uiState.isBusy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.lg))
                }
            }
        }
    }

    if (showRssDialog) {
        ConnectRssFeedDialog(
            onDismiss = { showRssDialog = false },
            onConfirm = { url, label ->
                showRssDialog = false
                onConnectRssFeed(url, label)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderIntegrationCard(
    provider: ProviderIntegration,
    episodes: List<ProviderDiscoveredItem>,
    isBusy: Boolean,
    onConnectRssClick: () -> Unit,
    onConnectOAuthClick: () -> Unit,
    onDiscoverClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
) {
    val statusBadge = when {
        !provider.supportsConnect -> "Built-in"
        provider.isConnected -> "Connected"
        provider.authType == "oauth2" && !provider.isConfigured -> "Server setup needed"
        else -> "Not connected"
    }

    SleepFlowCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = provider.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = statusBadge,
                style = MaterialTheme.typography.labelMedium,
                color = if (provider.isConnected) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        Spacer(Modifier.height(SleepFlowSpacing.xs))
        Text(
            text = provider.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!provider.displayLabel.isNullOrBlank() && provider.supportsConnect) {
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = "Linked: ${provider.displayLabel}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }

        if (provider.capabilities.isNotEmpty()) {
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
            ) {
                provider.capabilities.take(5).forEach { cap ->
                    SleepFlowSelectableChip(
                        label = cap.replace("_", " "),
                        selected = false,
                        onClick = {},
                    )
                }
            }
        }

        if (provider.limitations.isNotEmpty()) {
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            provider.limitations.forEach { limit ->
                Text(
                    text = "• $limit",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (provider.supportsConnect && provider.authType == "oauth2" && !provider.isConfigured && !provider.setupHint.isNullOrBlank()) {
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = provider.setupHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }

        if (provider.supportsConnect) {
            Spacer(Modifier.height(SleepFlowSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
            ) {
                if (provider.authType == "rss_url") {
                    SleepFlowPrimaryButton(
                        text = if (provider.isConnected) "Change feed" else "Connect RSS feed",
                        onClick = onConnectRssClick,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                    )
                    if (provider.isConnected) {
                        SleepFlowSecondaryButton(
                            text = "Load episodes",
                            onClick = onDiscoverClick,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else if (!provider.isConnected && provider.isConfigured) {
                    SleepFlowPrimaryButton(
                        text = "Connect",
                        onClick = onConnectOAuthClick,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (provider.isConnected) {
                    TextButton(
                        onClick = onDisconnectClick,
                        enabled = !isBusy,
                    ) {
                        Text("Disconnect", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (episodes.isNotEmpty()) {
            Spacer(Modifier.height(SleepFlowSpacing.sm))
            Text(
                text = "Recent episodes",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            episodes.forEach { ep ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = SleepFlowSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ep.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        ep.creator?.let { creator ->
                            Text(
                                text = creator,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    val openUrl = ep.audioUrl ?: ep.externalUrl
                    if (!openUrl.isNullOrBlank()) {
                        TextButton(onClick = { onOpenExternalUrl(openUrl) }) {
                            Text("Open")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectRssFeedDialog(
    onDismiss: () -> Unit,
    onConfirm: (url: String, label: String?) -> Unit,
) {
    var feedUrl by remember { mutableStateOf("") }
    var feedLabel by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceNavy,
        title = { Text("Connect RSS / Podcast feed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.sm)) {
                Text(
                    text = "Paste a public https:// RSS 2.0 or Atom feed URL. No password or OAuth required.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = feedUrl,
                    onValueChange = { feedUrl = it },
                    label = { Text("Feed URL") },
                    placeholder = { Text("https://example.com/podcast.xml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = feedLabel,
                    onValueChange = { feedLabel = it },
                    label = { Text("Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(feedUrl, feedLabel.takeIf { it.isNotBlank() }) }) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
