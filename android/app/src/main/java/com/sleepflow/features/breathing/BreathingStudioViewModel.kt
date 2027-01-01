package com.sleepflow.features.breathing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BreathingStudioViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(BreathingStudioUiState())
    val uiState: StateFlow<BreathingStudioUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null

    fun selectPattern(pattern: BreathingPattern) {
        stopTimer()
        _uiState.update { current ->
            current.copy(
                pattern = pattern,
                isRunning = false,
                isPaused = false,
                phase = BreathingPhase.IDLE,
                phaseSecondsRemaining = 0,
                phaseTotalSeconds = pattern.inhaleSeconds.coerceAtLeast(1),
                totalSecondsRemaining = current.selectedDurationMinutes * 60,
                completedCycles = 0,
            )
        }
    }

    fun selectDuration(minutes: Int) {
        val safeMinutes = minutes.coerceIn(1, 20)
        stopTimer()
        _uiState.update { current ->
            current.copy(
                selectedDurationMinutes = safeMinutes,
                isRunning = false,
                isPaused = false,
                phase = BreathingPhase.IDLE,
                phaseSecondsRemaining = 0,
                totalSecondsRemaining = safeMinutes * 60,
                completedCycles = 0,
            )
        }
    }

    fun toggleHaptics(enabled: Boolean) {
        _uiState.update { it.copy(hapticsEnabled = enabled) }
    }

    fun startOrResume() {
        val current = _uiState.value
        if (current.isRunning && !current.isPaused) return

        if (current.phase == BreathingPhase.IDLE || current.phase == BreathingPhase.COMPLETED) {
            val firstStep = current.pattern.sequence().first()
            _uiState.update {
                it.copy(
                    isRunning = true,
                    isPaused = false,
                    phase = firstStep.phase,
                    phaseSecondsRemaining = firstStep.durationSeconds,
                    phaseTotalSeconds = firstStep.durationSeconds,
                    totalSecondsRemaining = it.selectedDurationMinutes * 60,
                    completedCycles = 0,
                )
            }
        } else {
            _uiState.update { it.copy(isRunning = true, isPaused = false) }
        }
        launchTickLoop()
    }

    fun pause() {
        stopTimer()
        _uiState.update { it.copy(isPaused = true) }
    }

    fun reset() {
        stopTimer()
        _uiState.update { current ->
            current.copy(
                isRunning = false,
                isPaused = false,
                phase = BreathingPhase.IDLE,
                phaseSecondsRemaining = 0,
                phaseTotalSeconds = current.pattern.inhaleSeconds.coerceAtLeast(1),
                totalSecondsRemaining = current.selectedDurationMinutes * 60,
                completedCycles = 0,
            )
        }
    }

    private fun launchTickLoop() {
        stopTimer()
        timerJob = viewModelScope.launch {
            while (_uiState.value.isRunning && !_uiState.value.isPaused) {
                delay(1000L)
                _uiState.update { computeNextBreathingStep(it) }
                if (!_uiState.value.isRunning) break
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    override fun onCleared() {
        stopTimer()
        super.onCleared()
    }
}
