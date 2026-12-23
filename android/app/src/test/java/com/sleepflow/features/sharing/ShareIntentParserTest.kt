package com.sleepflow.features.sharing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ShareIntentParserTest {

    @Test
    fun parse_validSendTextPlain_returnsPayload() {
        val result = ShareIntentParser.parse(
            action = ShareIntentParser.ACTION_SEND,
            mimeType = "text/plain",
            extraText = "  https://www.youtube.com/watch?v=abc123  ",
            extraSubject = "  Space doc  ",
        )
        assertNotNull(result)
        assertEquals("https://www.youtube.com/watch?v=abc123", result?.sharedText)
        assertEquals("Space doc", result?.subject)
    }

    @Test
    fun parse_invalidActionMimeOrBlankText_returnsNull() {
        assertNull(ShareIntentParser.parse("android.intent.action.VIEW", "text/plain", "https://x.com", null))
        assertNull(ShareIntentParser.parse(ShareIntentParser.ACTION_SEND, "image/png", "https://x.com", null))
        assertNull(ShareIntentParser.parse(ShareIntentParser.ACTION_SEND, "text/plain", "   ", null))
    }
}
