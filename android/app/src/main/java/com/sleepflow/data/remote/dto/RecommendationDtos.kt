package com.sleepflow.data.remote.dto

import com.sleepflow.core.dsa.BanditArm
import com.sleepflow.core.dsa.BanditPickResult
import com.sleepflow.domain.model.CalmSlopeOption
import com.sleepflow.domain.model.RecommendedStory
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.SleepArcPlan
import com.sleepflow.domain.model.SleepArcSlot
import com.sleepflow.domain.model.SleepArcTelemetry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RecommendationRequestDto(
    @SerialName("session_stage") val sessionStage: String = "beginning",
    @SerialName("content_mode") val contentMode: String? = null,
    val limit: Int = 5,
    @SerialName("exclude_content_ids") val excludeContentIds: List<String> = emptyList(),
    @SerialName("include_chunks") val includeChunks: Boolean = true,
)

@Serializable
data class RecommendedItemDto(
    val content: ContentItemDto,
    val chunks: List<ContentChunkDto> = emptyList(),
    val score: Float = 0f,
    val reason: String = "",
) {
    fun toDomain(): RecommendedStory = RecommendedStory(
        content = content.toDomain(),
        chunks = chunks.map { it.toDomain() },
        score = score,
        reason = reason,
    )
}

@Serializable
data class RecommendationQueueResponseDto(
    val items: List<RecommendedItemDto> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class SleepArcRequestDto(
    @SerialName("target_duration_minutes") val targetDurationMinutes: Int = 45,
    @SerialName("calmness_slope") val calmnessSlope: String = "balanced",
    @SerialName("content_mode") val contentMode: String? = null,
    @SerialName("seed_topic") val seedTopic: String? = null,
    @SerialName("include_chunks") val includeChunks: Boolean = true,
)

@Serializable
data class SleepArcSlotDto(
    val position: Int = 0,
    @SerialName("start_minute") val startMinute: Int = 0,
    @SerialName("end_minute") val endMinute: Int = 0,
    val stage: String = "beginning",
    @SerialName("target_energy") val targetEnergy: Float = 0.5f,
    @SerialName("item_energy") val itemEnergy: Float = 0.5f,
    val item: RecommendedItemDto,
) {
    fun toDomain(): SleepArcSlot = SleepArcSlot(
        position = position,
        startMinute = startMinute,
        endMinute = endMinute,
        stage = SessionStage.entries.firstOrNull { it.key.equals(stage, ignoreCase = true) }
            ?: SessionStage.BEGINNING,
        targetEnergy = targetEnergy,
        itemEnergy = itemEnergy,
        item = item.toDomain(),
    )
}

@Serializable
data class SleepArcTelemetryDto(
    val algorithm: String = "0/1 Knapsack DP + Monotonic Calm-Descent",
    val complexity: String = "O(N * W)",
    @SerialName("candidates_considered") val candidatesConsidered: Int = 0,
    @SerialName("dp_states_evaluated") val dpStatesEvaluated: Int = 0,
    @SerialName("target_duration_minutes") val targetDurationMinutes: Int = 45,
    @SerialName("planned_duration_minutes") val plannedDurationMinutes: Int = 0,
    @SerialName("utilization_ratio") val utilizationRatio: Float = 0f,
    @SerialName("arc_smoothness_score") val arcSmoothnessScore: Float = 0f,
    @SerialName("calmness_slope") val calmnessSlope: String = "balanced",
) {
    fun toDomain(): SleepArcTelemetry = SleepArcTelemetry(
        algorithm = algorithm,
        complexity = complexity,
        candidatesConsidered = candidatesConsidered,
        dpStatesEvaluated = dpStatesEvaluated,
        targetDurationMinutes = targetDurationMinutes,
        plannedDurationMinutes = plannedDurationMinutes,
        utilizationRatio = utilizationRatio,
        arcSmoothnessScore = arcSmoothnessScore,
        calmnessSlope = CalmSlopeOption.fromWire(calmnessSlope),
    )
}

@Serializable
data class SleepArcResponseDto(
    val slots: List<SleepArcSlotDto> = emptyList(),
    val telemetry: SleepArcTelemetryDto = SleepArcTelemetryDto(),
    val summary: String = "",
) {
    fun toDomain(): SleepArcPlan = SleepArcPlan(
        slots = slots.map { it.toDomain() },
        telemetry = telemetry.toDomain(),
        summary = summary,
    )
}

@Serializable
data class BanditPickRequestDto(
    val context: String = "late_night",
    @SerialName("exploration_temperature") val explorationTemperature: Float = 0.35f,
    @SerialName("include_chunks") val includeChunks: Boolean = false,
)

@Serializable
data class BanditArmDto(
    val category: String,
    val label: String,
    val alpha: Float = 1.2f,
    val beta: Float = 1.2f,
    @SerialName("posterior_mean") val posteriorMean: Float = 0.5f,
    val uncertainty: Float = 0.2f,
    @SerialName("ucb_score") val ucbScore: Float = 0.5f,
    @SerialName("thompson_sample") val thompsonSample: Float = 0.5f,
    @SerialName("decision_mode") val decisionMode: String = "exploit",
) {
    fun toDomain(): BanditArm = BanditArm(
        category = category,
        label = label,
        alpha = alpha,
        beta = beta,
        posteriorMean = posteriorMean,
        uncertainty = uncertainty,
        ucbScore = ucbScore,
        thompsonSample = thompsonSample,
        decisionMode = decisionMode,
    )
}

@Serializable
data class BanditPickResponseDto(
    val context: String = "late_night",
    @SerialName("exploration_temperature") val explorationTemperature: Float = 0.35f,
    @SerialName("selected_category") val selectedCategory: String = "nature_and_wildlife",
    @SerialName("decision_mode") val decisionMode: String = "exploit",
    val explanation: String = "",
    val arms: List<BanditArmDto> = emptyList(),
) {
    fun toDomain(): BanditPickResult = BanditPickResult(
        context = context,
        explorationTemperature = explorationTemperature,
        selectedCategory = selectedCategory,
        decisionMode = decisionMode,
        explanation = explanation,
        arms = arms.map { it.toDomain() },
    )
}
