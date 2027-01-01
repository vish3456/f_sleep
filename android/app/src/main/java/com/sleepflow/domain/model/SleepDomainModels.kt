package com.sleepflow.domain.model

enum class ContentCategory(val key: String, val displayName: String) {
    SCIENCE_AND_TECHNOLOGY("science_and_technology", "Science & Technology"),
    HISTORY("history", "History"),
    MYSTERY("mystery", "Mystery"),
    SPACE_AND_ASTRONOMY("space_and_astronomy", "Space & Astronomy"),
    PSYCHOLOGY("psychology", "Psychology"),
    PHILOSOPHY("philosophy", "Philosophy"),
    MYTHOLOGY("mythology", "Mythology"),
    FICTION_AND_STORYTELLING("fiction_and_storytelling", "Fiction & Storytelling"),
    GENERAL_KNOWLEDGE("general_knowledge", "General Knowledge"),
    NATURE_AND_WILDLIFE("nature_and_wildlife", "Nature & Wildlife"),
    EDUCATIONAL_PODCASTS("educational_podcasts", "Educational Podcasts");

    companion object {
        fun fromKey(key: String): ContentCategory? =
            entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

enum class AppLanguage(val code: String, val displayName: String, val nativeLabel: String) {
    ENGLISH("en", "English", "English"),
    HINDI("hi", "Hindi", "हिन्दी (Hindi)");

    companion object {
        fun fromCode(code: String?): AppLanguage {
            val normalized = code?.trim()?.lowercase()?.replace("_", "-") ?: return ENGLISH
            return if (normalized == "hi" || normalized == "hi-in" || normalized == "hin" || normalized == "hindi") {
                HINDI
            } else {
                ENGLISH
            }
        }
    }
}

enum class NarrationStyle(val key: String, val displayName: String) {
    CALM("calm", "Calm"),
    WARM("warm", "Warm"),
    STORYTELLER("storyteller", "Storyteller"),
    DOCUMENTARY("documentary", "Documentary"),
    WHISPERED("whispered", "Deep Sleep");

    companion object {
        fun fromKey(key: String): NarrationStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CALM
    }
}

enum class ContentMode(val key: String, val displayName: String) {
    AI_GENERATED("ai_generated", "AI Stories"),
    CURATED("curated", "Curated"),
    HYBRID("hybrid", "Balanced Mix");

    companion object {
        fun fromKey(key: String): ContentMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: HYBRID
    }
}

enum class ContentIntensity(val key: String, val displayName: String) {
    VERY_LOW("very_low", "Very Calm"),
    LOW("low", "Calm"),
    MODERATE("moderate", "Engaging");

    companion object {
        fun fromKey(key: String): ContentIntensity =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: LOW
    }
}

/**
 * Adaptive session pacing stages used as personalization strategies.
 * These are NOT medically validated sleep stages.
 */
enum class SessionStage(val key: String, val displayName: String) {
    BEGINNING("beginning", "Beginning"),
    MIDDLE("middle", "Middle"),
    WIND_DOWN("wind_down", "Wind-down"),
    FINAL("final", "Final");

    companion object {
        fun forProgress(elapsedFraction: Float): SessionStage = when {
            elapsedFraction < 0.25f -> BEGINNING
            elapsedFraction < 0.65f -> MIDDLE
            elapsedFraction < 0.90f -> WIND_DOWN
            else -> FINAL
        }
    }
}

data class ContentChunk(
    val chunkIndex: Int,
    val text: String,
    val audioStorageKey: String? = null,
    val safetyStatus: String = "approved",
)

data class ContentItem(
    val contentId: String,
    val title: String,
    val description: String? = null,
    val category: String,
    val contentType: String = "story",
    val sourceType: String = "ai_generated",
    val durationSeconds: Int? = null,
    val languageCode: String = "en",
    val narrationStyle: String? = null,
    val intensityLevel: String = "low",
    val sourceName: String? = null,
    val sourceUrl: String? = null,
    val attribution: String? = null,
    val generationModel: String? = null,
)

enum class FeedbackType(val key: String) {
    LIKE("like"),
    DISLIKE("dislike"),
    SKIP("skip"),
    RATING("rating"),
}

enum class VoiceIntent(val key: String) {
    START_NIGHT("start_night"),
    PAUSE("pause"),
    STOP("stop"),
    NEXT_STORY("next_story"),
    PREVIOUS_CHUNK("previous_chunk"),
    REPEAT("repeat"),
    SHORTER("shorter"),
    LONGER("longer"),
    CALMER("calmer"),
    SLOWER("slower"),
    FASTER("faster"),
    CHANGE_LANGUAGE("change_language"),
    CHANGE_TOPIC("change_topic"),
    UNKNOWN("unknown");

    companion object {
        fun fromKey(key: String?): VoiceIntent =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: UNKNOWN
    }
}

data class VoiceCommandResult(
    val commandId: String,
    val transcript: String,
    val intent: VoiceIntent,
    val routingMode: String = "rule_based",
    val confidence: Float? = null,
    val executionStatus: String = "executed",
    val category: String? = null,
    val topic: String? = null,
    val languageCode: String? = null,
    val durationMinutes: Int? = null,
    val addMinutes: Int? = null,
    val assistantMessage: String = "",
)

data class SleepSessionSummary(
    val sessionId: String,
    val status: String,
    val currentStage: SessionStage = SessionStage.BEGINNING,
    val startedAt: String,
    val endedAt: String? = null,
    val configuredDurationMinutes: Int,
    val contentMode: String = "hybrid",
    val itemsPlayedCount: Int = 0,
)

data class CategoryAffinity(
    val category: String,
    val count: Int,
    val share: Float,
)

data class EveningRhythmInsights(
    val totalSessions: Int = 0,
    val completedSessions: Int = 0,
    val totalCalmMinutes: Int = 0,
    val averageDurationMinutes: Int = 0,
    val preferredContentMode: String = "hybrid",
    val favoriteCategories: List<CategoryAffinity> = emptyList(),
    val calmTip: String = "",
    val disclaimer: String =
        "Evening rhythm summaries reflect your SleepFlow listening habits only and are not medical or sleep-quality measurements.",
)

data class IncomingSharePayload(
    val sharedText: String,
    val subject: String? = null,
)

data class SavedContentItem(
    val savedId: String,
    val provider: String,
    val providerContentId: String? = null,
    val externalUrl: String? = null,
    val title: String,
    val description: String? = null,
    val creator: String? = null,
    val contentType: String = "article",
    val category: String = "general_knowledge",
    val topics: List<String> = emptyList(),
    val language: String = "en",
    val durationSeconds: Int? = null,
    val bedtimeSuitability: String = "medium",
    val suitabilityNote: String? = null,
    val playbackCapability: String = "external_handoff",
    val influenceRecommendations: Boolean = false,
    val userConfirmedTopics: Boolean = false,
    val isDuplicate: Boolean = false,
    val metadataAccessible: Boolean = true,
    val createdAt: String = "",
)

data class InterestProfileItem(
    val topic: String,
    val category: String? = null,
    val score: Float = 0.5f,
    val confidence: Float = 0.5f,
    val source: String = "onboarding",
    val horizon: String = "long_term",
    val isAvoided: Boolean = false,
    val signalCount: Int = 0,
)

data class UserInterestIntelligence(
    val longTerm: List<InterestProfileItem> = emptyList(),
    val emerging: List<InterestProfileItem> = emptyList(),
    val avoided: List<InterestProfileItem> = emptyList(),
    val totalTopics: Int = 0,
)

data class RecommendedStory(
    val content: ContentItem,
    val chunks: List<ContentChunk>,
    val score: Float = 0f,
    val reason: String = "",
)

data class GeneratedStoryResult(
    val jobId: String? = null,
    val cacheHit: Boolean = false,
    val provider: String = "local_template",
    val modelName: String = "",
    val latencyMs: Int = 0,
    val content: ContentItem,
    val chunks: List<ContentChunk>,
)

enum class SleepTimerPreset(val minutes: Int, val label: String) {
    FIFTEEN(15, "15 min"),
    THIRTY(30, "30 min"),
    FORTY_FIVE(45, "45 min"),
    SIXTY(60, "60 min"),
    NINETY(90, "90 min"),
    ONE_TWENTY(120, "120 min");

    companion object {
        const val MIN_CUSTOM_MINUTES = 5
        const val MAX_CUSTOM_MINUTES = 240
        val DEFAULT = SIXTY

        fun isValidCustomMinutes(minutes: Int): Boolean =
            minutes in MIN_CUSTOM_MINUTES..MAX_CUSTOM_MINUTES
    }
}

data class AuthUser(
    val userId: String,
    val email: String,
    val displayName: String?,
    val onboardingCompleted: Boolean,
)

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val user: AuthUser,
)

data class UserProfile(
    val userId: String,
    val email: String,
    val displayName: String?,
    val onboardingCompleted: Boolean,
    val languageCode: String = "en",
    val defaultSessionMinutes: Int = SleepTimerPreset.DEFAULT.minutes,
    val narrationStyle: NarrationStyle = NarrationStyle.CALM,
    val narrationSpeed: Float = 1.0f,
    val preferredContentMode: ContentMode = ContentMode.HYBRID,
    val preferredIntensity: ContentIntensity = ContentIntensity.LOW,
    val interests: List<String> = emptyList(),
)

data class ProfileUpdate(
    val displayName: String? = null,
    val onboardingCompleted: Boolean? = null,
    val languageCode: String? = null,
    val defaultSessionMinutes: Int? = null,
    val narrationStyle: NarrationStyle? = null,
    val narrationSpeed: Float? = null,
    val preferredContentMode: ContentMode? = null,
    val preferredIntensity: ContentIntensity? = null,
)

data class ProviderIntegration(
    val provider: String,
    val displayName: String,
    val category: String,
    val description: String,
    val authType: String,
    val playbackMode: String,
    val capabilities: List<String> = emptyList(),
    val limitations: List<String> = emptyList(),
    val isConfigured: Boolean = false,
    val supportsConnect: Boolean = true,
    val setupHint: String? = null,
    val connectionStatus: String = "not_connected",
    val displayLabel: String? = null,
    val feedUrl: String? = null,
    val scopes: List<String> = emptyList(),
) {
    val isConnected: Boolean get() = connectionStatus == "connected"
}

data class ProviderAuthorizeResult(
    val provider: String,
    val status: String,
    val message: String,
    val authorizationUrl: String? = null,
    val displayLabel: String? = null,
    val feedUrl: String? = null,
    val episodeCount: Int? = null,
)

data class ProviderDiscoveredItem(
    val provider: String,
    val providerContentId: String,
    val title: String,
    val description: String? = null,
    val contentType: String = "podcast",
    val durationSeconds: Int? = null,
    val creator: String? = null,
    val externalUrl: String? = null,
    val audioUrl: String? = null,
    val playbackCapability: String = "external_handoff",
)

enum class AutomationMode(val wireValue: String, val displayName: String, val description: String) {
    SMART_HYBRID(
        "smart_hybrid",
        "Smart Hybrid",
        "Auto-searches and opens your best bedtime YouTube pick.",
    ),
    AUTOMATIC(
        "automatic",
        "Automatic",
        "Immediately opens the top-ranked calm YouTube match.",
    ),
    ASSISTED(
        "assisted",
        "Assisted",
        "Shows the best match first and waits for your tap.",
    );

    companion object {
        fun fromWire(raw: String?): AutomationMode =
            entries.firstOrNull { it.wireValue == raw } ?: SMART_HYBRID
    }
}

data class AutomationPreferences(
    val exhaustedModeEnabled: Boolean = false,
    val automationMode: AutomationMode = AutomationMode.SMART_HYBRID,
    val preferredProvider: String = "youtube",
    val autoHandoffYoutube: Boolean = true,
    val maxVideoDurationMinutes: Int = 45,
    val allowNativeFallback: Boolean = true,
)

data class AutomationCandidate(
    val provider: String,
    val contentId: String,
    val title: String,
    val description: String? = null,
    val creator: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Int? = null,
    val externalUrl: String? = null,
    val playbackCapability: String = "external_handoff",
    val sourceOrigin: String = "youtube_smart_search",
    val score: Float = 0f,
    val matchPercent: Int = 0,
    val reason: String = "",
    val topics: List<String> = emptyList(),
)

data class AutomationExecutionResult(
    val eventId: String,
    val status: String,
    val automationMode: AutomationMode,
    val shouldAutoOpenHandoff: Boolean,
    val requiresConfirmation: Boolean,
    val searchQuery: String,
    val selectedPick: AutomationCandidate,
    val alternatives: List<AutomationCandidate> = emptyList(),
    val handoffUrl: String? = null,
    val youtubeLiveSearchAvailable: Boolean = false,
    val disclosure: String = "",
    val setupHint: String? = null,
)

data class AutomationEventItem(
    val eventId: String,
    val automationMode: AutomationMode,
    val trigger: String,
    val searchQuery: String? = null,
    val selectedProvider: String? = null,
    val selectedTitle: String? = null,
    val handoffUrl: String? = null,
    val status: String,
    val reason: String? = null,
    val createdAt: String,
)

data class AutomationStatus(
    val preferences: AutomationPreferences,
    val youtubeLiveSearchAvailable: Boolean = false,
    val youtubeOauthConnected: Boolean = false,
    val setupHint: String? = null,
    val topTopics: List<String> = emptyList(),
    val avoidedTopics: List<String> = emptyList(),
    val lastEvent: AutomationEventItem? = null,
    val recentEvents: List<AutomationEventItem> = emptyList(),
)

data class StoryVideoScene(
    val chunkIndex: Int,
    val sceneTitle: String,
    val caption: String,
    val visualPrompt: String,
    val atmosphere: String,
    val palette: List<String> = emptyList(),
    val motionStyle: String = "slow_drift",
    val durationSeconds: Int = 60,
    val imageUrl: String? = null,
)

data class StoryVideo(
    val videoId: String,
    val contentId: String,
    val title: String,
    val languageCode: String = "en",
    val provider: String = "ambient_cinema",
    val modelName: String = "",
    val renderMode: String = "ambient_cinema",
    val status: String = "ready",
    val aspectRatio: String = "16:9",
    val totalDurationSeconds: Int = 60,
    val videoUrl: String? = null,
    val streamUrl: String? = null,
    val scenes: List<StoryVideoScene> = emptyList(),
    val disclosure: String? = null,
)

enum class CalmSlopeOption(val wireValue: String, val label: String, val decayK: Float) {
    GENTLE("gentle", "Gentle", 0.8f),
    BALANCED("balanced", "Balanced", 1.4f),
    DEEP_DROP("deep_drop", "Deep Drop", 2.2f);

    companion object {
        fun fromWire(raw: String?): CalmSlopeOption =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

data class SleepArcSlot(
    val position: Int,
    val startMinute: Int,
    val endMinute: Int,
    val stage: SessionStage,
    val targetEnergy: Float,
    val itemEnergy: Float,
    val item: RecommendedStory,
)

data class SleepArcTelemetry(
    val algorithm: String,
    val complexity: String,
    val candidatesConsidered: Int,
    val dpStatesEvaluated: Int,
    val targetDurationMinutes: Int,
    val plannedDurationMinutes: Int,
    val utilizationRatio: Float,
    val arcSmoothnessScore: Float,
    val calmnessSlope: CalmSlopeOption = CalmSlopeOption.BALANCED,
)

data class SleepArcPlan(
    val slots: List<SleepArcSlot>,
    val telemetry: SleepArcTelemetry,
    val summary: String,
)
