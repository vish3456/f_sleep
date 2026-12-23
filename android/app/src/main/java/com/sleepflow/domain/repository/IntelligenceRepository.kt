package com.sleepflow.domain.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.domain.model.InterestProfileItem
import com.sleepflow.domain.model.UserInterestIntelligence

interface IntelligenceRepository {
    suspend fun getInterestProfile(): AppResult<UserInterestIntelligence>
    suspend fun updateTopic(
        topic: String,
        score: Float? = null,
        isAvoided: Boolean? = null,
    ): AppResult<InterestProfileItem>
    suspend fun resetProfile(): AppResult<Unit>
}
