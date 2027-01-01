package com.sleepflow.data.remote

import com.sleepflow.data.remote.dto.AccountDeletionResponseDto
import com.sleepflow.data.remote.dto.AuthTokenResponseDto
import com.sleepflow.data.remote.dto.AuthUserDto
import com.sleepflow.data.remote.dto.AutomationExecuteRequestDto
import com.sleepflow.data.remote.dto.AutomationExecuteResponseDto
import com.sleepflow.data.remote.dto.AutomationPreferencesDto
import com.sleepflow.data.remote.dto.AutomationPreferencesUpdateRequestDto
import com.sleepflow.data.remote.dto.AutomationStatusResponseDto
import com.sleepflow.data.remote.dto.AutomationStopResponseDto
import com.sleepflow.data.remote.dto.BanditPickRequestDto
import com.sleepflow.data.remote.dto.BanditPickResponseDto
import com.sleepflow.data.remote.dto.BedtimeReasonRequestDto
import com.sleepflow.data.remote.dto.BedtimeReasonResponseDto
import com.sleepflow.data.remote.dto.ConstellationResponseDto
import com.sleepflow.data.remote.dto.ContentGenerateRequestDto
import com.sleepflow.data.remote.dto.ContentGenerateResponseDto
import com.sleepflow.data.remote.dto.ContentListResponseDto
import com.sleepflow.data.remote.dto.FeedbackCreateRequestDto
import com.sleepflow.data.remote.dto.FeedbackResponseDto
import com.sleepflow.data.remote.dto.InterestProfileItemDto
import com.sleepflow.data.remote.dto.InterestProfilePatchRequestDto
import com.sleepflow.data.remote.dto.InterestProfileResetResponseDto
import com.sleepflow.data.remote.dto.InterestUpdateRequestDto
import com.sleepflow.data.remote.dto.InterestUpdateResponseDto
import com.sleepflow.data.remote.dto.LoginRequestDto
import com.sleepflow.data.remote.dto.ProfileResponseDto
import com.sleepflow.data.remote.dto.ProfileUpdateRequestDto
import com.sleepflow.data.remote.dto.ProviderAuthorizeRequestDto
import com.sleepflow.data.remote.dto.ProviderAuthorizeResponseDto
import com.sleepflow.data.remote.dto.ProviderDisconnectResponseDto
import com.sleepflow.data.remote.dto.ProviderDiscoverRequestDto
import com.sleepflow.data.remote.dto.ProviderDiscoverResponseDto
import com.sleepflow.data.remote.dto.ProviderListResponseDto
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
import com.sleepflow.data.remote.dto.SessionInsightsResponseDto
import com.sleepflow.data.remote.dto.SessionListResponseDto
import com.sleepflow.data.remote.dto.SessionUpdateRequestDto
import com.sleepflow.data.remote.dto.SharedContentCreateRequestDto
import com.sleepflow.data.remote.dto.SleepArcRequestDto
import com.sleepflow.data.remote.dto.SleepArcResponseDto
import com.sleepflow.data.remote.dto.StoryVideoGenerateRequestDto
import com.sleepflow.data.remote.dto.StoryVideoResponseDto
import com.sleepflow.data.remote.dto.UserInterestProfileResponseDto
import com.sleepflow.data.remote.dto.VoiceCommandRequestDto
import com.sleepflow.data.remote.dto.VoiceCommandResponseDto
import okhttp3.ResponseBody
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

    @POST("recommendations/sleep-arc")
    suspend fun buildSleepArc(@Body request: SleepArcRequestDto): SleepArcResponseDto

    @POST("recommendations/bandit-pick")
    suspend fun banditPick(@Body request: BanditPickRequestDto): BanditPickResponseDto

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

    @GET("sessions/insights")
    suspend fun getSessionInsights(): SessionInsightsResponseDto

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

    @GET("intelligence/interests")
    suspend fun getIntelligenceInterests(): UserInterestProfileResponseDto

    @PATCH("intelligence/interests/{topic}")
    suspend fun patchIntelligenceInterest(
        @Path("topic") topic: String,
        @Body request: InterestProfilePatchRequestDto,
    ): InterestProfileItemDto

    @DELETE("intelligence/interests")
    suspend fun resetIntelligenceInterests(): InterestProfileResetResponseDto

    @GET("intelligence/constellation")
    suspend fun getConstellation(
        @Query("source_topic") sourceTopic: String? = null,
        @Query("target_topic") targetTopic: String? = null,
    ): ConstellationResponseDto

    @POST("intelligence/reason-night")
    suspend fun reasonNight(@Body request: BedtimeReasonRequestDto): BedtimeReasonResponseDto

    @GET("integrations")
    suspend fun listIntegrations(): ProviderListResponseDto

    @POST("integrations/{provider}/authorize")
    suspend fun authorizeProvider(
        @Path("provider") provider: String,
        @Body request: ProviderAuthorizeRequestDto,
    ): ProviderAuthorizeResponseDto

    @POST("integrations/{provider}/discover")
    suspend fun discoverProviderContent(
        @Path("provider") provider: String,
        @Body request: ProviderDiscoverRequestDto,
    ): ProviderDiscoverResponseDto

    @DELETE("integrations/{provider}")
    suspend fun disconnectProvider(
        @Path("provider") provider: String,
    ): ProviderDisconnectResponseDto

    @GET("automation/status")
    suspend fun getAutomationStatus(): AutomationStatusResponseDto

    @PATCH("automation/preferences")
    suspend fun updateAutomationPreferences(
        @Body request: AutomationPreferencesUpdateRequestDto,
    ): AutomationPreferencesDto

    @POST("automation/execute")
    suspend fun executeAutomation(
        @Body request: AutomationExecuteRequestDto,
    ): AutomationExecuteResponseDto

    @POST("automation/stop")
    suspend fun stopAutomation(): AutomationStopResponseDto

    @POST("content/{contentId}/video")
    suspend fun generateStoryVideo(
        @Path("contentId") contentId: String,
        @Body request: StoryVideoGenerateRequestDto,
    ): StoryVideoResponseDto

    @GET("content/{contentId}/video")
    suspend fun getStoryVideo(
        @Path("contentId") contentId: String,
    ): StoryVideoResponseDto

    @GET("content/{contentId}/video/scenes/{chunkIndex}/image")
    suspend fun getStoryVideoSceneImage(
        @Path("contentId") contentId: String,
        @Path("chunkIndex") chunkIndex: Int,
    ): ResponseBody
}
