package com.sleepflow.features.constellation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.repository.IntelligenceRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConstellationUiState(
    val isLoading: Boolean = true,
    val nodes: List<ConstellationNode> = emptyList(),
    val edges: List<ConstellationEdge> = emptyList(),
    val bridges: List<ConstellationBridge> = emptyList(),
    val telemetry: ConstellationTelemetry? = null,
    val selectedTopic: String? = null,
    val isBridgeMode: Boolean = false,
    val bridgeSourceTopic: String? = null,
    val bridgeTargetTopic: String? = null,
    val activeBridgePath: List<String> = emptyList(),
    val activeBridgeCoherence: Float = 0f,
    val activeBridgePrompt: String? = null,
    val showTelemetry: Boolean = false,
    val statusMessage: String? = null,
) {
    val selectedNode: ConstellationNode?
        get() = nodes.firstOrNull { it.topic == selectedTopic }
}

class ConstellationViewModel(
    private val intelligenceRepository: IntelligenceRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConstellationUiState())
    val uiState: StateFlow<ConstellationUiState> = _uiState.asStateFlow()

    private var physicsJob: Job? = null
    private var pinnedTopic: String? = null

    init {
        loadConstellation()
    }

    fun loadConstellation() {
        _uiState.update { it.copy(isLoading = true, statusMessage = null) }
        viewModelScope.launch {
            val result = intelligenceRepository.getConstellation()
            val graph = when (result) {
                is AppResult.Success -> result.data
                is AppResult.Error -> ConstellationGraphEngine.buildFallbackConstellation()
            }
            val settled = ConstellationGraphEngine.stepForceLayout(
                nodes = graph.nodes,
                edges = graph.edges,
                temperature = 0.045f,
                iterations = 18,
            )
            val firstBridge = graph.bridges.firstOrNull()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    nodes = settled,
                    edges = graph.edges,
                    bridges = graph.bridges,
                    telemetry = graph.telemetry,
                    selectedTopic = settled.firstOrNull { n -> n.isSeed }?.topic ?: settled.firstOrNull()?.topic,
                    activeBridgePath = firstBridge?.path.orEmpty(),
                    activeBridgeCoherence = firstBridge?.coherenceScore ?: 0f,
                    activeBridgePrompt = firstBridge?.suggestedPrompt,
                    statusMessage = if (result is AppResult.Error) "Showing offline constellation." else null,
                )
            }
        }
    }

    fun toggleBridgeMode() {
        _uiState.update { current ->
            val entering = !current.isBridgeMode
            current.copy(
                isBridgeMode = entering,
                bridgeSourceTopic = if (entering) current.selectedTopic else null,
                bridgeTargetTopic = null,
                statusMessage = if (entering) {
                    "Tap two stars to compute their shortest Dijkstra bridge."
                } else null,
            )
        }
    }

    fun toggleTelemetry() {
        _uiState.update { it.copy(showTelemetry = !it.showTelemetry) }
    }

    fun onTapNode(topic: String) {
        val current = _uiState.value
        if (!current.isBridgeMode) {
            _uiState.update { it.copy(selectedTopic = topic, statusMessage = null) }
            return
        }

        val src = current.bridgeSourceTopic
        val dst = current.bridgeTargetTopic
        if (src == null || dst != null) {
            _uiState.update {
                it.copy(
                    bridgeSourceTopic = topic,
                    bridgeTargetTopic = null,
                    activeBridgePath = emptyList(),
                    activeBridgeCoherence = 0f,
                    activeBridgePrompt = null,
                    selectedTopic = topic,
                    statusMessage = "Origin set. Now tap a destination star.",
                )
            }
            return
        }

        if (src == topic) {
            _uiState.update { it.copy(statusMessage = "Pick a second different star to bridge.") }
            return
        }

        val pathResult = ConstellationGraphEngine.findShortestBridgePath(
            nodes = current.nodes,
            edges = current.edges,
            sourceTopic = src,
            targetTopic = topic,
        )
        val nodeLabels = current.nodes.associate { it.topic to it.label }
        val prompt = if (pathResult.path.size >= 2) {
            "A calm bedtime story weaving " + pathResult.path.joinToString(" to ") { nodeLabels[it] ?: it }
        } else {
            null
        }
        _uiState.update {
            it.copy(
                bridgeTargetTopic = topic,
                selectedTopic = topic,
                activeBridgePath = pathResult.path,
                activeBridgeCoherence = pathResult.coherenceScore,
                activeBridgePrompt = prompt,
                statusMessage = if (pathResult.path.isEmpty()) {
                    "No non-avoided bridge exists between those stars."
                } else {
                    "Shortest path found (${pathResult.path.size - 1} hops)."
                },
            )
        }
    }

    fun onDragStart(topic: String) {
        pinnedTopic = topic
    }

    fun onDragNode(topic: String, normX: Float, normY: Float) {
        pinnedTopic = topic
        _uiState.update { current ->
            val updated = current.nodes.map { node ->
                if (node.topic == topic) {
                    node.copy(
                        x = normX.coerceIn(0.08f, 0.92f),
                        y = normY.coerceIn(0.08f, 0.92f),
                    )
                } else {
                    node
                }
            }
            current.copy(nodes = updated)
        }
    }

    fun onDragEnd() {
        pinnedTopic = null
        relaxLayoutBurst()
    }

    private fun relaxLayoutBurst() {
        physicsJob?.cancel()
        physicsJob = viewModelScope.launch {
            repeat(10) {
                delay(24L)
                _uiState.update { current ->
                    current.copy(
                        nodes = ConstellationGraphEngine.stepForceLayout(
                            nodes = current.nodes,
                            edges = current.edges,
                            pinnedNodeId = pinnedTopic,
                            temperature = 0.022f,
                            iterations = 1,
                        ),
                    )
                }
            }
        }
    }

    fun boostTopic(topic: String) {
        viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    nodes = current.nodes.map { node ->
                        if (node.topic == topic) {
                            node.copy(
                                userScore = (node.userScore + 0.15f).coerceAtMost(1f),
                                isSeed = true,
                                isAvoided = false,
                                pagerankScore = (node.pagerankScore * 1.2f).coerceAtMost(0.45f),
                            )
                        } else node
                    },
                    statusMessage = "Boosted star — PageRank weights refreshed.",
                )
            }
            intelligenceRepository.updateTopic(topic = topic, score = 0.95f, isAvoided = false)
            refreshRemoteQuietly()
        }
    }

    fun toggleAvoidTopic(topic: String) {
        val node = _uiState.value.nodes.firstOrNull { it.topic == topic } ?: return
        val nextAvoid = !node.isAvoided
        viewModelScope.launch {
            _uiState.update { current ->
                val updatedNodes = current.nodes.map {
                    if (it.topic == topic) {
                        it.copy(
                            isAvoided = nextAvoid,
                            pagerankScore = if (nextAvoid) 0f else it.pagerankScore.coerceAtLeast(0.05f),
                        )
                    } else it
                }
                current.copy(
                    nodes = updatedNodes,
                    statusMessage = if (nextAvoid) "Quieted — Dijkstra now routes around this star." else "Star restored.",
                )
            }
            intelligenceRepository.updateTopic(topic = topic, isAvoided = nextAvoid)
            refreshRemoteQuietly()
        }
    }

    fun selectBridgePreset(bridge: ConstellationBridge) {
        _uiState.update {
            it.copy(
                isBridgeMode = true,
                bridgeSourceTopic = bridge.source,
                bridgeTargetTopic = bridge.target,
                activeBridgePath = bridge.path,
                activeBridgeCoherence = bridge.coherenceScore,
                activeBridgePrompt = bridge.suggestedPrompt,
                statusMessage = "Loaded suggested Dijkstra bridge.",
            )
        }
    }

    private suspend fun refreshRemoteQuietly() {
        val res = intelligenceRepository.getConstellation(
            sourceTopic = _uiState.value.bridgeSourceTopic,
            targetTopic = _uiState.value.bridgeTargetTopic,
        )
        if (res is AppResult.Success) {
            val settled = ConstellationGraphEngine.stepForceLayout(
                nodes = res.data.nodes,
                edges = res.data.edges,
                temperature = 0.03f,
                iterations = 10,
            )
            _uiState.update {
                it.copy(
                    nodes = settled,
                    edges = res.data.edges,
                    bridges = res.data.bridges,
                    telemetry = res.data.telemetry,
                )
            }
        }
    }

    override fun onCleared() {
        physicsJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val intelligenceRepository: IntelligenceRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            ConstellationViewModel(intelligenceRepository) as T
    }
}
