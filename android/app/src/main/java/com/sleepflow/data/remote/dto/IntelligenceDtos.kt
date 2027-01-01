package com.sleepflow.data.remote.dto

import com.sleepflow.core.dsa.BedtimeReasonResult
import com.sleepflow.core.dsa.FiredRule
import com.sleepflow.core.dsa.NightBlueprint
import com.sleepflow.core.dsa.ResolvedConflict
import com.sleepflow.domain.model.InterestProfileItem
import com.sleepflow.domain.model.UserInterestIntelligence
import com.sleepflow.features.constellation.ConstellationBridge
import com.sleepflow.features.constellation.ConstellationEdge
import com.sleepflow.features.constellation.ConstellationGraph
import com.sleepflow.features.constellation.ConstellationNode
import com.sleepflow.features.constellation.ConstellationTelemetry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class InterestProfileItemDto(
    val topic: String,
    val category: String? = null,
    val score: Float = 0.5f,
    val confidence: Float = 0.5f,
    val source: String = "onboarding",
    val horizon: String = "long_term",
    @SerialName("is_avoided") val isAvoided: Boolean = false,
    @SerialName("signal_count") val signalCount: Int = 0,
) {
    fun toDomain(): InterestProfileItem = InterestProfileItem(
        topic = topic,
        category = category,
        score = score,
        confidence = confidence,
        source = source,
        horizon = horizon,
        isAvoided = isAvoided,
        signalCount = signalCount,
    )
}

@Serializable
data class UserInterestProfileResponseDto(
    @SerialName("long_term") val longTerm: List<InterestProfileItemDto> = emptyList(),
    val emerging: List<InterestProfileItemDto> = emptyList(),
    val avoided: List<InterestProfileItemDto> = emptyList(),
    @SerialName("total_topics") val totalTopics: Int = 0,
) {
    fun toDomain(): UserInterestIntelligence = UserInterestIntelligence(
        longTerm = longTerm.map { it.toDomain() },
        emerging = emerging.map { it.toDomain() },
        avoided = avoided.map { it.toDomain() },
        totalTopics = totalTopics,
    )
}

@Serializable
data class InterestProfilePatchRequestDto(
    val score: Float? = null,
    @SerialName("is_avoided") val isAvoided: Boolean? = null,
    val horizon: String? = null,
)

@Serializable
data class InterestProfileResetResponseDto(
    val reset: Boolean = true,
    @SerialName("removed_profiles") val removedProfiles: Int = 0,
    @SerialName("removed_signals") val removedSignals: Int = 0,
)

@Serializable
data class ConstellationNodeDto(
    val topic: String,
    val label: String,
    val category: String = "general_knowledge",
    @SerialName("pagerank_score") val pagerankScore: Float = 0f,
    @SerialName("user_score") val userScore: Float = 0f,
    val horizon: String = "discovered",
    @SerialName("is_avoided") val isAvoided: Boolean = false,
    @SerialName("is_seed") val isSeed: Boolean = false,
    @SerialName("cluster_id") val clusterId: Int = 0,
    @SerialName("initial_x") val initialX: Float = 0.5f,
    @SerialName("initial_y") val initialY: Float = 0.5f,
) {
    fun toDomain(): ConstellationNode = ConstellationNode(
        topic = topic,
        label = label,
        category = category,
        pagerankScore = pagerankScore,
        userScore = userScore,
        horizon = horizon,
        isAvoided = isAvoided,
        isSeed = isSeed,
        clusterId = clusterId,
        x = initialX,
        y = initialY,
    )
}

@Serializable
data class ConstellationEdgeDto(
    val source: String,
    val target: String,
    val weight: Float = 0.5f,
    val relation: String = "related",
) {
    fun toDomain(): ConstellationEdge = ConstellationEdge(
        source = source,
        target = target,
        weight = weight,
        relation = relation,
    )
}

@Serializable
data class ConstellationBridgeDto(
    val source: String,
    val target: String,
    val path: List<String> = emptyList(),
    @SerialName("total_cost") val totalCost: Float = 0f,
    @SerialName("coherence_score") val coherenceScore: Float = 0f,
    @SerialName("suggested_prompt") val suggestedPrompt: String = "",
) {
    fun toDomain(): ConstellationBridge = ConstellationBridge(
        source = source,
        target = target,
        path = path,
        totalCost = totalCost,
        coherenceScore = coherenceScore,
        suggestedPrompt = suggestedPrompt,
    )
}

@Serializable
data class GraphTelemetryDto(
    val algorithm: String = "Personalized PageRank + DSU + Dijkstra",
    @SerialName("damping_factor") val dampingFactor: Float = 0.85f,
    @SerialName("ppr_iterations") val pprIterations: Int = 0,
    @SerialName("convergence_delta") val convergenceDelta: Float = 0f,
    @SerialName("node_count") val nodeCount: Int = 0,
    @SerialName("edge_count") val edgeCount: Int = 0,
    @SerialName("cluster_count") val clusterCount: Int = 0,
) {
    fun toDomain(): ConstellationTelemetry = ConstellationTelemetry(
        algorithm = algorithm,
        dampingFactor = dampingFactor,
        pprIterations = pprIterations,
        convergenceDelta = convergenceDelta,
        nodeCount = nodeCount,
        edgeCount = edgeCount,
        clusterCount = clusterCount,
    )
}

@Serializable
data class ConstellationResponseDto(
    val nodes: List<ConstellationNodeDto> = emptyList(),
    val edges: List<ConstellationEdgeDto> = emptyList(),
    val bridges: List<ConstellationBridgeDto> = emptyList(),
    @SerialName("highlighted_path") val highlightedPath: List<String> = emptyList(),
    val telemetry: GraphTelemetryDto = GraphTelemetryDto(),
) {
    fun toDomain(): ConstellationGraph = ConstellationGraph(
        nodes = nodes.map { it.toDomain() },
        edges = edges.map { it.toDomain() },
        bridges = bridges.map { it.toDomain() },
        highlightedPath = highlightedPath,
        telemetry = telemetry.toDomain(),
    )
}

@Serializable
data class BedtimeReasonRequestDto(
    val mood: String = "overthinking",
    @SerialName("energy_level") val energyLevel: Int = 2,
    @SerialName("available_minutes") val availableMinutes: Int = 45,
    @SerialName("hour_of_day") val hourOfDay: Int = 23,
    @SerialName("requested_topic") val requestedTopic: String? = null,
    @SerialName("exploration_temperature") val explorationTemperature: Float = 0.35f,
)

@Serializable
data class FiredRuleDto(
    @SerialName("rule_id") val ruleId: String,
    val title: String,
    val premise: String,
    val conclusion: String,
) {
    fun toDomain(): FiredRule = FiredRule(ruleId, title, premise, conclusion)
}

@Serializable
data class ResolvedConflictDto(
    @SerialName("conflict_type") val conflictType: String,
    val description: String,
    val resolution: String,
) {
    fun toDomain(): ResolvedConflict = ResolvedConflict(conflictType, description, resolution)
}

@Serializable
data class NightBlueprintDto(
    @SerialName("narration_style") val narrationStyle: String = "calm",
    @SerialName("narration_speed") val narrationSpeed: Float = 0.9f,
    @SerialName("timer_minutes") val timerMinutes: Int = 45,
    @SerialName("max_intensity") val maxIntensity: String = "low",
    @SerialName("soundscape_preset") val soundscapePreset: String = "RAINY_CABIN",
    @SerialName("breathing_pattern") val breathingPattern: String = "4-7-8 Deep Rest",
    @SerialName("breathing_minutes") val breathingMinutes: Int = 0,
    @SerialName("enable_night_dim") val enableNightDim: Boolean = false,
    @SerialName("exploration_temperature") val explorationTemperature: Float = 0.35f,
    @SerialName("story_prompt") val storyPrompt: String = "",
    @SerialName("selected_category") val selectedCategory: String = "nature_and_wildlife",
) {
    fun toDomain(): NightBlueprint = NightBlueprint(
        narrationStyle = narrationStyle,
        narrationSpeed = narrationSpeed,
        timerMinutes = timerMinutes,
        maxIntensity = maxIntensity,
        soundscapePreset = soundscapePreset,
        breathingPattern = breathingPattern,
        breathingMinutes = breathingMinutes,
        enableNightDim = enableNightDim,
        explorationTemperature = explorationTemperature,
        storyPrompt = storyPrompt,
        selectedCategory = selectedCategory,
    )
}

@Serializable
data class BedtimeReasonResponseDto(
    val blueprint: NightBlueprintDto,
    @SerialName("fired_rules") val firedRules: List<FiredRuleDto> = emptyList(),
    @SerialName("resolved_conflicts") val resolvedConflicts: List<ResolvedConflictDto> = emptyList(),
    val summary: String = "",
    val disclaimer: String = "",
) {
    fun toDomain(): BedtimeReasonResult = BedtimeReasonResult(
        blueprint = blueprint.toDomain(),
        firedRules = firedRules.map { it.toDomain() },
        resolvedConflicts = resolvedConflicts.map { it.toDomain() },
        summary = summary,
        disclaimer = disclaimer.ifBlank {
            "Logical bedtime plans reflect user preferences and rule constraints only, not medical or clinical sleep advice."
        },
    )
}
