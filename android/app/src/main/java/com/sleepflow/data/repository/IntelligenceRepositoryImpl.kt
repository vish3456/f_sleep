package com.sleepflow.data.repository

import com.sleepflow.core.common.AppResult
import com.sleepflow.core.dsa.BedtimeReasonResult
import com.sleepflow.core.network.ApiErrorParser
import com.sleepflow.data.remote.SleepFlowApi
import com.sleepflow.data.remote.dto.BedtimeReasonRequestDto
import com.sleepflow.data.remote.dto.InterestProfilePatchRequestDto
import com.sleepflow.domain.model.InterestProfileItem
import com.sleepflow.domain.model.UserInterestIntelligence
import com.sleepflow.domain.repository.AuthRepository
import com.sleepflow.domain.repository.IntelligenceRepository
import com.sleepflow.features.constellation.ConstellationGraph
import retrofit2.HttpException

class IntelligenceRepositoryImpl(
    private val api: SleepFlowApi,
    private val authRepository: AuthRepository,
) : IntelligenceRepository {

    override suspend fun getInterestProfile(): AppResult<UserInterestIntelligence> =
        withSingleRefresh {
            api.getIntelligenceInterests().toDomain()
        }

    override suspend fun updateTopic(
        topic: String,
        score: Float?,
        isAvoided: Boolean?,
    ): AppResult<InterestProfileItem> = withSingleRefresh {
        api.patchIntelligenceInterest(
            topic = topic,
            request = InterestProfilePatchRequestDto(
                score = score,
                isAvoided = isAvoided,
            ),
        ).toDomain()
    }

    override suspend fun resetProfile(): AppResult<Unit> = withSingleRefresh {
        api.resetIntelligenceInterests()
    }

    override suspend fun getConstellation(
        sourceTopic: String?,
        targetTopic: String?,
    ): AppResult<ConstellationGraph> = withSingleRefresh {
        api.getConstellation(
            sourceTopic = sourceTopic,
            targetTopic = targetTopic,
        ).toDomain()
    }

    override suspend fun reasonNight(
        mood: String,
        energyLevel: Int,
        availableMinutes: Int,
        hourOfDay: Int,
        requestedTopic: String?,
        explorationTemperature: Float,
    ): AppResult<BedtimeReasonResult> = withSingleRefresh {
        api.reasonNight(
            BedtimeReasonRequestDto(
                mood = mood,
                energyLevel = energyLevel,
                availableMinutes = availableMinutes,
                hourOfDay = hourOfDay,
                requestedTopic = requestedTopic,
                explorationTemperature = explorationTemperature,
            ),
        ).toDomain()
    }

    private suspend fun <T> withSingleRefresh(block: suspend () -> T): AppResult<T> {
        return try {
            AppResult.Success(block())
        } catch (exc: HttpException) {
            if (exc.code() == 401) {
                when (authRepository.refreshSession()) {
                    is AppResult.Success -> {
                        try {
                            AppResult.Success(block())
                        } catch (retryExc: Exception) {
                            AppResult.Error(ApiErrorParser.messageFor(retryExc), retryExc)
                        }
                    }

                    is AppResult.Error -> {
                        AppResult.Error("Your session has expired. Please sign in again.", exc)
                    }
                }
            } else {
                AppResult.Error(ApiErrorParser.messageFor(exc), exc)
            }
        } catch (exc: Exception) {
            AppResult.Error(ApiErrorParser.messageFor(exc), exc)
        }
    }
}
