package com.sleepflow.core.dsa

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Hand-implemented array-backed Binary Priority Heap (O(log n) push/pop, O(1) peek).
 * Zero android.* imports so it is directly verifiable on JVM.
 */
class BinaryPriorityHeap<T>(
    private val comparator: Comparator<T>,
) {
    private val items = ArrayList<T>()

    val size: Int get() = items.size
    fun isEmpty(): Boolean = items.isEmpty()

    fun peek(): T? = items.firstOrNull()

    fun push(value: T) {
        items.add(value)
        siftUp(items.lastIndex)
    }

    fun pop(): T? {
        if (items.isEmpty()) return null
        val top = items[0]
        val last = items.removeAt(items.lastIndex)
        if (items.isNotEmpty()) {
            items[0] = last
            siftDown(0)
        }
        return top
    }

    fun toSortedList(): List<T> {
        val copy = BinaryPriorityHeap(comparator)
        copy.items.addAll(items)
        val out = ArrayList<T>(items.size)
        while (!copy.isEmpty()) {
            copy.pop()?.let(out::add)
        }
        return out
    }

    private fun siftUp(startIndex: Int) {
        var idx = startIndex
        while (idx > 0) {
            val parent = (idx - 1) / 2
            if (comparator.compare(items[idx], items[parent]) < 0) {
                val tmp = items[idx]
                items[idx] = items[parent]
                items[parent] = tmp
                idx = parent
            } else {
                break
            }
        }
    }

    private fun siftDown(startIndex: Int) {
        var idx = startIndex
        val n = items.size
        while (true) {
            val left = idx * 2 + 1
            val right = left + 1
            var best = idx
            if (left < n && comparator.compare(items[left], items[best]) < 0) {
                best = left
            }
            if (right < n && comparator.compare(items[right], items[best]) < 0) {
                best = right
            }
            if (best == idx) break
            val tmp = items[idx]
            items[idx] = items[best]
            items[best] = tmp
            idx = best
        }
    }
}

/**
 * Progressive speech-rate deceleration curve across a bedtime story:
 *   v(p) = baseSpeed * (1 - 0.14 * p^1.3)
 * Chapter 0 stays exactly at baseSpeed; final chapter eases gently slower.
 */
fun computeAdaptiveSpeechRate(
    baseSpeed: Float,
    chapterIndex: Int,
    totalChapters: Int,
): Float {
    if (totalChapters <= 1 || chapterIndex <= 0) {
        return baseSpeed.coerceIn(0.72f, 1.50f)
    }
    val progress = (chapterIndex.toFloat() / (totalChapters - 1).toFloat()).coerceIn(0f, 1f)
    val factor = 1f - 0.14f * progress.toDouble().pow(1.3).toFloat()
    val raw = (baseSpeed * factor).coerceIn(0.72f, 1.50f)
    return (raw * 100f).roundToInt() / 100f
}

// Pure-Kotlin domain models for Contextual Bandit & Forward-Chaining Logic Reasoner.
data class BanditArm(
    val category: String,
    val label: String,
    val alpha: Float,
    val beta: Float,
    val posteriorMean: Float,
    val uncertainty: Float,
    val ucbScore: Float,
    val thompsonSample: Float,
    val decisionMode: String, // "exploit" | "explore" | "avoided"
)

data class BanditPickResult(
    val context: String,
    val explorationTemperature: Float,
    val selectedCategory: String,
    val decisionMode: String,
    val explanation: String,
    val arms: List<BanditArm>,
)

data class FiredRule(
    val ruleId: String,
    val title: String,
    val premise: String,
    val conclusion: String,
)

data class ResolvedConflict(
    val conflictType: String,
    val description: String,
    val resolution: String,
)

data class NightBlueprint(
    val narrationStyle: String,
    val narrationSpeed: Float,
    val timerMinutes: Int,
    val maxIntensity: String,
    val soundscapePreset: String,
    val breathingPattern: String,
    val breathingMinutes: Int,
    val enableNightDim: Boolean,
    val explorationTemperature: Float,
    val storyPrompt: String,
    val selectedCategory: String,
)

data class BedtimeReasonResult(
    val blueprint: NightBlueprint,
    val firedRules: List<FiredRule>,
    val resolvedConflicts: List<ResolvedConflict>,
    val summary: String,
    val disclaimer: String =
        "Logical bedtime plans reflect user preferences and rule constraints only, not medical or clinical sleep advice.",
)

object BedtimeLogicEngine {
    private val STIMULATING_KEYWORDS = setOf("mystery", "thriller", "horror", "crime", "action", "science", "war")

    fun evaluateNightPlanLocally(
        mood: String,
        energyLevel: Int,
        availableMinutes: Int,
        hourOfDay: Int,
        requestedTopic: String? = null,
        explorationTemperature: Float = 0.35f,
        avoidedTopics: Set<String> = emptySet(),
    ): BedtimeReasonResult {
        val moodKey = mood.trim().lowercase()
        val energy = energyLevel.coerceIn(1, 5)
        val timerMin = availableMinutes.coerceIn(10, 180)
        val hour = hourOfDay.coerceIn(0, 23)
        val avoided = avoidedTopics.map { it.trim().lowercase() }.toSet()

        var style = "calm"
        var speed = 0.94f
        var maxIntensity = "low"
        var preset = "RAINY_CABIN"
        var breathingPattern = "4-7-8 Deep Rest"
        var breathingMinutes = 0
        var nightDim = false
        var temp = explorationTemperature.coerceIn(0f, 1f)
        var category = "nature_and_wildlife"

        val rawTopic = requestedTopic?.trim()?.takeIf { it.isNotEmpty() }
        var prompt = rawTopic ?: "A soothing nature and wildlife bedtime story"

        val rules = mutableListOf<FiredRule>()
        val conflicts = mutableListOf<ResolvedConflict>()

        if (hour >= 23 || hour < 4 || moodKey == "exhausted" || energy <= 2) {
            style = "whispered"
            speed = minOf(speed, 0.85f)
            maxIntensity = "very_low"
            rules.add(
                FiredRule(
                    "R1",
                    "Low-Arousal Voice Cap",
                    "hour=$hour:00, mood=$moodKey, energy=$energy/5",
                    "Clamped voice to Deep Sleep (whispered), speed 0.85x, intensity very_low.",
                ),
            )
        }

        if (moodKey == "overthinking") {
            breathingPattern = "4-7-8 Deep Rest"
            breathingMinutes = 2
            preset = "PURE_BROWN_NOISE"
            rules.add(
                FiredRule(
                    "R2",
                    "Cognitive Load Buffer",
                    "mood == overthinking",
                    "Prescribed 2 min 4-7-8 breathing + Pure Brown Noise masking.",
                ),
            )
        }

        if (moodKey == "restless") {
            breathingPattern = "Box Calm"
            breathingMinutes = 2
            preset = "OCEAN_MIDNIGHT"
            rules.add(
                FiredRule(
                    "R3",
                    "Rhythmic Grounding",
                    "mood == restless",
                    "Prescribed 2 min Box Calm breathing + Ocean Midnight waves.",
                ),
            )
        }

        if (rawTopic != null) {
            val lower = rawTopic.lowercase()
            val collided = avoided.firstOrNull { it.isNotEmpty() && (lower.contains(it) || lower.contains(it.replace('_', ' '))) }
            if (collided != null) {
                category = "nature_and_wildlife"
                prompt = "A serene journey through misty pine forests under quiet moonlight"
                rules.add(
                    FiredRule(
                        "R4",
                        "Avoided-Topic Pivot",
                        "topic contains avoided '$collided'",
                        "Pivoted to calm Nature & Wildlife story.",
                    ),
                )
                conflicts.add(
                    ResolvedConflict(
                        "avoided_topic_collision",
                        "Your topic touched '$collided', marked to avoid at bedtime.",
                        "Automatically pivoted to Nature & Wildlife.",
                    ),
                )
            }

            val stimMatch = STIMULATING_KEYWORDS.firstOrNull { lower.contains(it) }
            if (stimMatch != null && (moodKey == "exhausted" || energy <= 2)) {
                prompt = "Cozy zero-suspense, gentle slow-paced version of '$rawTopic' with warm imagery"
                maxIntensity = "very_low"
                speed = minOf(speed, 0.83f)
                rules.add(
                    FiredRule(
                        "R5",
                        "Arousal Mismatch Softening",
                        "topic mentions '$stimMatch' while exhausted (energy=$energy/5)",
                        "Rewrote prompt to zero-suspense cozy framing at 0.83x speed.",
                    ),
                )
                conflicts.add(
                    ResolvedConflict(
                        "arousal_mismatch",
                        "'$rawTopic' can feel stimulating while exhausted (energy $energy/5).",
                        "Soft-constrained to zero-suspense, cozy imagery at 0.83x speed.",
                    ),
                )
            }
        }

        if (timerMin <= 20) {
            if (breathingMinutes >= 2) {
                breathingMinutes = 1
                conflicts.add(
                    ResolvedConflict(
                        "time_budget_compression",
                        "A ${timerMin}m timer is tight for full breathing plus a story.",
                        "Trimmed breathing intro to 1 min.",
                    ),
                )
            }
            rules.add(
                FiredRule(
                    "R6",
                    "Short-Window Packing",
                    "available_minutes=$timerMin <= 20",
                    "Kept narration concise for a single gentle fade.",
                ),
            )
        }

        if (hour >= 22 || hour < 5 || moodKey == "exhausted") {
            nightDim = true
        }
        if (moodKey == "curious") {
            preset = "DEEP_SPACE"
            category = "space_and_astronomy"
        } else if (moodKey == "exhausted") {
            preset = "RAINY_CABIN"
        }
        rules.add(
            FiredRule(
                "R8",
                "Glare & Acoustic Pairing",
                "hour=$hour:00, mood=$moodKey",
                "Paired $preset with Night Dim ${if (nightDim) "ON" else "optional"}.",
            ),
        )

        return BedtimeReasonResult(
            blueprint = NightBlueprint(
                narrationStyle = style,
                narrationSpeed = speed,
                timerMinutes = timerMin,
                maxIntensity = maxIntensity,
                soundscapePreset = preset,
                breathingPattern = breathingPattern,
                breathingMinutes = breathingMinutes,
                enableNightDim = nightDim,
                explorationTemperature = temp,
                storyPrompt = prompt,
                selectedCategory = category,
            ),
            firedRules = rules,
            resolvedConflicts = conflicts,
            summary = "Offline proof: fired ${rules.size} rules and resolved ${conflicts.size} conflict(s).",
        )
    }

    /**
     * Local Beta-Bernoulli Bandit scorer ranked with our hand-rolled BinaryPriorityHeap.
     */
    fun evaluateLocalBandit(
        context: String = "late_night",
        explorationTemperature: Float = 0.35f,
        avoidedCategories: Set<String> = emptySet(),
    ): BanditPickResult {
        val temp = explorationTemperature.coerceIn(0f, 1f)
        val specs = listOf(
            Triple("space_and_astronomy", "Space & Astronomy", 4.1f to 1.4f),
            Triple("nature_and_wildlife", "Nature & Wildlife", 4.0f to 1.5f),
            Triple("fiction_and_storytelling", "Fiction & Stories", 3.4f to 1.7f),
            Triple("mythology", "Mythology", 2.9f to 1.8f),
            Triple("philosophy", "Philosophy", 2.6f to 2.0f),
            Triple("history", "History", 2.4f to 2.1f),
            Triple("mystery", "Mystery", 2.1f to 2.3f),
        )
        val ucbCoef = 0.55f + 1.45f * temp
        val maxHeap = BinaryPriorityHeap<BanditArm>(
            compareByDescending<BanditArm> { it.ucbScore }.thenByDescending { it.posteriorMean },
        )

        for ((cat, label, ab) in specs) {
            val (a, b) = ab
            val total = a + b
            val mu = a / total
            val sigma = sqrt((a * b) / (total * total * (total + 1f)))
            if (cat in avoidedCategories) {
                maxHeap.push(BanditArm(cat, label, a, b, mu, sigma, 0f, 0f, "avoided"))
            } else {
                val ucb = (mu + ucbCoef * sigma).coerceIn(0f, 1f)
                val sample = ((1f - temp) * mu + temp * ucb).coerceIn(0f, 1f)
                maxHeap.push(BanditArm(cat, label, a, b, mu, sigma, ucb, sample, "exploit"))
            }
        }

        val sorted = maxHeap.toSortedList()
        val winner = sorted.firstOrNull { it.decisionMode != "avoided" } ?: sorted.first()
        val mode = if (temp >= 0.6f && winner.category != "space_and_astronomy") "explore" else "exploit"
        val updated = sorted.map {
            if (it.category == winner.category) it.copy(decisionMode = mode) else it
        }
        return BanditPickResult(
            context = context,
            explorationTemperature = temp,
            selectedCategory = winner.category,
            decisionMode = mode,
            explanation = "Ranked via BinaryPriorityHeap · ${mode.uppercase()} ${winner.label} (μ=${"%.2f".format(winner.posteriorMean)} ± ${"%.2f".format(winner.uncertainty)}).",
            arms = updated,
        )
    }
}
