package com.sleepflow.features.intelligence

import com.sleepflow.domain.model.UserInterestIntelligence

data class InterestIntelligenceUiState(
    val profile: UserInterestIntelligence = UserInterestIntelligence(),
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)
