package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.dsa.BedtimeLogicEngine
import com.sleepflow.core.dsa.BedtimeReasonResult
import com.sleepflow.domain.model.InterestProfileItem
import com.sleepflow.domain.model.UserInterestIntelligence
import com.sleepflow.features.constellation.ConstellationGraph
import com.sleepflow.features.constellation.ConstellationGraphEngine

interface IntelligenceRepository {
    suspend fun getInterestProfile(): AppResult<UserInterestIntelligence>
    suspend fun updateTopic(
        topic: String,
        score: Float? = null,
        isAvoided: Boolean? = null,
    ): AppResult<InterestProfileItem>
    suspend fun resetProfile(): AppResult<Unit>

    suspend fun getConstellation(
        sourceTopic: String? = null,
        targetTopic: String? = null,
    ): AppResult<ConstellationGraph> =
        AppResult.Success(ConstellationGraphEngine.buildFallbackConstellation())

    suspend fun reasonNight(
        mood: String,
        energyLevel: Int,
        availableMinutes: Int,
        hourOfDay: Int,
        requestedTopic: String? = null,
        explorationTemperature: Float = 0.35f,
    ): AppResult<BedtimeReasonResult> = AppResult.Success(
        BedtimeLogicEngine.evaluateNightPlanLocally(
            mood = mood,
            energyLevel = energyLevel,
            availableMinutes = availableMinutes,
            hourOfDay = hourOfDay,
            requestedTopic = requestedTopic,
            explorationTemperature = explorationTemperature,
        ),
    )
}
