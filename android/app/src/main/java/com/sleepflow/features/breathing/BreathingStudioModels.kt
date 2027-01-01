package com.sleepflow.features.breathing

enum class BreathingPhase(
    val label: String,
    val instruction: String,
    val targetOrbScale: Float,
) {
    IDLE("Ready", "Find a quiet position and tap Begin", 0.56f),
    INHALE("Inhale", "Breathe in gently through your nose", 1.0f),
    HOLD_IN("Hold", "Let your shoulders settle softly", 1.0f),
    EXHALE("Exhale", "Release slowly with a soft sigh", 0.48f),
    HOLD_OUT("Rest", "Pause effortlessly before the next breath", 0.48f),
    COMPLETED("Complete", "Your body is ready to drift into a story", 0.62f),
}

enum class BreathingPattern(
    val title: String,
    val cadenceLabel: String,
    val subtitle: String,
    val inhaleSeconds: Int,
    val holdInSeconds: Int,
    val exhaleSeconds: Int,
    val holdOutSeconds: Int,
) {
    RELAX_478(
        title = "4-7-8 Deep Rest",
        cadenceLabel = "4 • 7 • 8",
        subtitle = "Long exhales to quiet a busy evening mind",
        inhaleSeconds = 4,
        holdInSeconds = 7,
        exhaleSeconds = 8,
        holdOutSeconds = 0,
    ),
    BOX_CALM(
        title = "Box Calm",
        cadenceLabel = "4 • 4 • 4 • 4",
        subtitle = "Steady balanced rhythm to slow down gently",
        inhaleSeconds = 4,
        holdInSeconds = 4,
        exhaleSeconds = 4,
        holdOutSeconds = 4,
    ),
    COHERENT_SLOW(
        title = "Coherent Slow",
        cadenceLabel = "5 • 5",
        subtitle = "Soft ocean-like breathing without holds",
        inhaleSeconds = 5,
        holdInSeconds = 0,
        exhaleSeconds = 5,
        holdOutSeconds = 0,
    ),
}

data class BreathingStepSequenceItem(
    val phase: BreathingPhase,
    val durationSeconds: Int,
)

fun BreathingPattern.sequence(): List<BreathingStepSequenceItem> = buildList {
    if (inhaleSeconds > 0) add(BreathingStepSequenceItem(BreathingPhase.INHALE, inhaleSeconds))
    if (holdInSeconds > 0) add(BreathingStepSequenceItem(BreathingPhase.HOLD_IN, holdInSeconds))
    if (exhaleSeconds > 0) add(BreathingStepSequenceItem(BreathingPhase.EXHALE, exhaleSeconds))
    if (holdOutSeconds > 0) add(BreathingStepSequenceItem(BreathingPhase.HOLD_OUT, holdOutSeconds))
}

data class BreathingStudioUiState(
    val pattern: BreathingPattern = BreathingPattern.RELAX_478,
    val selectedDurationMinutes: Int = 2,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val phase: BreathingPhase = BreathingPhase.IDLE,
    val phaseSecondsRemaining: Int = 0,
    val phaseTotalSeconds: Int = 1,
    val totalSecondsRemaining: Int = 120,
    val completedCycles: Int = 0,
    val hapticsEnabled: Boolean = true,
) {
    val phaseProgress: Float
        get() = if (phaseTotalSeconds <= 0) 0f
        else (1f - phaseSecondsRemaining.toFloat() / phaseTotalSeconds.toFloat()).coerceIn(0f, 1f)
}

/**
 * Pure deterministic state transition for JVM unit testing.
 * Advances the breathing session by 1 second.
 */
fun computeNextBreathingStep(current: BreathingStudioUiState): BreathingStudioUiState {
    if (!current.isRunning || current.isPaused) return current

    val steps = current.pattern.sequence()
    if (steps.isEmpty()) return current

    val nextTotal = (current.totalSecondsRemaining - 1).coerceAtLeast(0)
    if (nextTotal == 0) {
        return current.copy(
            isRunning = false,
            isPaused = false,
            phase = BreathingPhase.COMPLETED,
            phaseSecondsRemaining = 0,
            totalSecondsRemaining = 0,
            completedCycles = current.completedCycles + 1,
        )
    }

    if (current.phaseSecondsRemaining > 1) {
        return current.copy(
            phaseSecondsRemaining = current.phaseSecondsRemaining - 1,
            totalSecondsRemaining = nextTotal,
        )
    }

    val currentIndex = steps.indexOfFirst { it.phase == current.phase }
    val nextIndex = if (currentIndex < 0) 0 else (currentIndex + 1) % steps.size
    val wrappedCycle = currentIndex >= 0 && nextIndex == 0
    val nextStep = steps[nextIndex]

    return current.copy(
        phase = nextStep.phase,
        phaseSecondsRemaining = nextStep.durationSeconds,
        phaseTotalSeconds = nextStep.durationSeconds,
        totalSecondsRemaining = nextTotal,
        completedCycles = if (wrappedCycle) current.completedCycles + 1 else current.completedCycles,
    )
}
