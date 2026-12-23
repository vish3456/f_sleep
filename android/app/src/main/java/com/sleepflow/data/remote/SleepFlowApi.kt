package com.sleepflow.data.remote

import com.sleepflow.data.remote.dto.AccountDeletionResponseDto
import com.sleepflow.data.remote.dto.AuthTokenResponseDto
import com.sleepflow.data.remote.dto.AuthUserDto
import com.sleepflow.data.remote.dto.ContentGenerateRequestDto
import com.sleepflow.data.remote.dto.ContentGenerateResponseDto
import com.sleepflow.data.remote.dto.ContentListResponseDto
import com.sleepflow.data.remote.dto.FeedbackCreateRequestDto
import com.sleepflow.data.remote.dto.FeedbackResponseDto
import com.sleepflow.data.remote.dto.InterestUpdateRequestDto
import com.sleepflow.data.remote.dto.InterestUpdateResponseDto
import com.sleepflow.data.remote.dto.LoginRequestDto
import com.sleepflow.data.remote.dto.ProfileResponseDto
import com.sleepflow.data.remote.dto.ProfileUpdateRequestDto
import com.sleepflow.data.remote.dto.RecommendationQueueResponseDto
import com.sleepflow.data.remote.dto.RecommendationRequestDto
import com.sleepflow.data.remote.dto.RecommendedItemDto
import com.sleepflow.data.remote.dto.RefreshTokenRequestDto
import com.sleepflow.data.remote.dto.RegisterRequestDto
import com.sleepflow.data.remote.dto.SavedContentCreateRequestDto
import com.sleepflow.data.remote.dto.SavedContentDeleteResponseDto
import com.sleepflow.data.remote.dto.SavedContentItemDto
import com.sleepflow.data.remote.dto.SavedContentListResponseDto
import com.sleepflow.data.remote.dto.SavedContentUpdateRequestDto
import com.sleepflow.data.remote.dto.SessionCompleteRequestDto
import com.sleepflow.data.remote.dto.SessionCreateRequestDto
import com.sleepflow.data.remote.dto.SessionDetailResponseDto
import com.sleepflow.data.remote.dto.SessionEventCreateRequestDto
import com.sleepflow.data.remote.dto.SessionListResponseDto
import com.sleepflow.data.remote.dto.SessionUpdateRequestDto
import com.sleepflow.data.remote.dto.SharedContentCreateRequestDto
import com.sleepflow.data.remote.dto.VoiceCommandRequestDto
import com.sleepflow.data.remote.dto.VoiceCommandResponseDto
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface SleepFlowApi {

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequestDto): AuthTokenResponseDto

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequestDto): AuthTokenResponseDto

    @POST("auth/refresh")
    suspend fun refresh(@Body request: RefreshTokenRequestDto): AuthTokenResponseDto

    @GET("auth/me")
    suspend fun getMe(): AuthUserDto

    @GET("profile")
    suspend fun getProfile(): ProfileResponseDto

    @PATCH("profile")
    suspend fun updateProfile(@Body request: ProfileUpdateRequestDto): ProfileResponseDto

    @DELETE("profile")
    suspend fun deleteProfile(): AccountDeletionResponseDto

    @POST("profile/interests")
    suspend fun saveInterests(@Body request: InterestUpdateRequestDto): InterestUpdateResponseDto

    @POST("content/generate")
    suspend fun generateContent(@Body request: ContentGenerateRequestDto): ContentGenerateResponseDto

    @GET("content")
    suspend fun listContent(@Query("limit") limit: Int = 20): ContentListResponseDto

    @POST("recommendations")
    suspend fun getRecommendations(@Body request: RecommendationRequestDto): RecommendationQueueResponseDto

    @GET("recommendations/next")
    suspend fun getNextRecommendation(
        @Query("session_stage") sessionStage: String = "beginning",
        @Query("content_mode") contentMode: String? = null,
        @Query("exclude_content_ids") excludeContentIds: List<String> = emptyList(),
    ): RecommendedItemDto

    @POST("feedback")
    suspend fun submitFeedback(@Body request: FeedbackCreateRequestDto): FeedbackResponseDto

    @POST("sessions/{sessionId}/commands")
    suspend fun submitVoiceCommand(
        @Path("sessionId") sessionId: String,
        @Body request: VoiceCommandRequestDto,
    ): VoiceCommandResponseDto

    @POST("sessions")
    suspend fun createSession(
        @Body request: SessionCreateRequestDto,
        @Header("Idempotency-Key") idempotencyKey: String? = null,
    ): SessionDetailResponseDto

    @GET("sessions")
    suspend fun listSessions(@Query("limit") limit: Int = 20): SessionListResponseDto

    @PATCH("sessions/{sessionId}")
    suspend fun updateSession(
        @Path("sessionId") sessionId: String,
        @Body request: SessionUpdateRequestDto,
    ): SessionDetailResponseDto

    @POST("sessions/{sessionId}/complete")
    suspend fun completeSession(
        @Path("sessionId") sessionId: String,
        @Body request: SessionCompleteRequestDto,
    ): SessionDetailResponseDto

    @POST("sessions/{sessionId}/events")
    suspend fun recordSessionEvent(
        @Path("sessionId") sessionId: String,
        @Body request: SessionEventCreateRequestDto,
    )

    @POST("content/shared")
    suspend fun submitSharedContent(
        @Body request: SharedContentCreateRequestDto,
    ): SavedContentItemDto

    @GET("content/saved")
    suspend fun listSavedContent(
        @Query("provider") provider: String? = null,
        @Query("category") category: String? = null,
        @Query("limit") limit: Int = 50,
    ): SavedContentListResponseDto

    @POST("content/saved")
    suspend fun saveContentItem(
        @Body request: SavedContentCreateRequestDto,
    ): SavedContentItemDto

    @PATCH("content/saved/{savedId}")
    suspend fun updateSavedContent(
        @Path("savedId") savedId: String,
        @Body request: SavedContentUpdateRequestDto,
    ): SavedContentItemDto

    @DELETE("content/saved/{savedId}")
    suspend fun deleteSavedContent(
        @Path("savedId") savedId: String,
    ): SavedContentDeleteResponseDto
}
