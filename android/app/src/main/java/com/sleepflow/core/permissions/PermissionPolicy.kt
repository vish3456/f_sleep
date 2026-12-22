package com.sleepflow.core.permissions

/**
 * Privacy policy constants governing runtime permission requests.
 * Voice capture in SleepFlow v1 is strictly user-initiated (tap-to-talk);
 * always-on wake-word listening and background recording are prohibited.
 */
object PermissionPolicy {
    const val ALWAYS_ON_MICROPHONE_ENABLED = false
    const val RETAIN_RAW_VOICE_RECORDINGS_BY_DEFAULT = false
    const val MICROPHONE_RATIONALE =
        "SleepFlow only listens after you tap the voice button to handle your bedtime command."
}
