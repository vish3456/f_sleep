package com.sleepflow.features.sharing

import com.sleepflow.domain.model.IncomingSharePayload

/**
 * Pure JVM-testable parser for incoming Android Sharesheet ACTION_SEND text/plain payloads.
 */
object ShareIntentParser {
    const val ACTION_SEND = "android.intent.action.SEND"
    const val MIME_TEXT_PLAIN = "text/plain"

    fun parse(
        action: String?,
        mimeType: String?,
        extraText: String?,
        extraSubject: String?,
    ): IncomingSharePayload? {
        if (action != ACTION_SEND) return null
        if (mimeType == null || !mimeType.startsWith(MIME_TEXT_PLAIN, ignoreCase = true)) return null
        val cleanedText = extraText?.trim().orEmpty()
        if (cleanedText.isEmpty()) return null
        val cleanedSubject = extraSubject?.trim()?.ifEmpty { null }
        return IncomingSharePayload(
            sharedText = cleanedText,
            subject = cleanedSubject,
        )
    }
}
