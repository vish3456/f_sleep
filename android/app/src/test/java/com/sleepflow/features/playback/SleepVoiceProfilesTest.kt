package com.sleepflow.features.playback

import com.sleepflow.domain.model.AppLanguage
import com.sleepflow.domain.model.NarrationStyle
import com.sleepflow.domain.model.SessionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepVoiceProfilesTest {

    @Test
    fun deepSleepWhispered_isSlowerLowerSofterAndMorePausedThanCalmAndStoryteller() {
        val deepSleep = SleepVoiceProfiles.resolve(
            userSpeed = 1.0f,
            style = NarrationStyle.WHISPERED,
            stage = SessionStage.BEGINNING,
        )
        val calm = SleepVoiceProfiles.resolve(
            userSpeed = 1.0f,
            style = NarrationStyle.CALM,
            stage = SessionStage.BEGINNING,
        )
        val storyteller = SleepVoiceProfiles.resolve(
            userSpeed = 1.0f,
            style = NarrationStyle.STORYTELLER,
            stage = SessionStage.BEGINNING,
        )

        assertTrue(deepSleep.speechRate < calm.speechRate)
        assertTrue(calm.speechRate < storyteller.speechRate)
        assertTrue(deepSleep.pitch < calm.pitch)
        assertTrue(calm.pitch < storyteller.pitch)
        assertTrue(deepSleep.volume < calm.volume)
        assertTrue(deepSleep.sentencePauseMs > calm.sentencePauseMs)
        assertTrue(deepSleep.chunkEndPauseMs > calm.chunkEndPauseMs)
    }

    @Test
    fun windDownAndFinalStages_progressivelySoftenAndSlowVoice() {
        val beginning = SleepVoiceProfiles.resolve(1.0f, NarrationStyle.WHISPERED, SessionStage.BEGINNING)
        val windDown = SleepVoiceProfiles.resolve(1.0f, NarrationStyle.WHISPERED, SessionStage.WIND_DOWN)
        val finalStage = SleepVoiceProfiles.resolve(1.0f, NarrationStyle.WHISPERED, SessionStage.FINAL)

        assertTrue(windDown.speechRate < beginning.speechRate)
        assertTrue(finalStage.speechRate < windDown.speechRate)
        assertTrue(windDown.pitch <= beginning.pitch)
        assertTrue(finalStage.pitch <= windDown.pitch)
        assertTrue(windDown.volume < beginning.volume)
        assertTrue(finalStage.volume < windDown.volume)
        assertTrue(finalStage.sentencePauseMs > windDown.sentencePauseMs)
    }

    @Test
    fun splitIntoCalmSentences_handlesEnglishAndHindiPunctuation() {
        val english = SleepVoiceProfiles.splitIntoCalmSentences(
            "Settle gently. Breathe slowly... Tomorrow can wait!",
        )
        assertEquals(
            listOf("Settle gently.", "Breathe slowly...", "Tomorrow can wait!"),
            english,
        )

        val hindi = SleepVoiceProfiles.splitIntoCalmSentences(
            "एक धीमी साँस लें। रात बहुत शांत है॥ शुभ रात्रि...",
        )
        assertEquals(
            listOf("एक धीमी साँस लें।", "रात बहुत शांत है॥", "शुभ रात्रि..."),
            hindi,
        )
    }

    @Test
    fun appLanguage_normalizesHindiVariantsAndLabelsDeepSleep() {
        assertEquals(AppLanguage.HINDI, AppLanguage.fromCode("hi"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromCode("hi-IN"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en-US"))
        assertEquals("Deep Sleep", NarrationStyle.WHISPERED.displayName)
        assertEquals("whispered", NarrationStyle.WHISPERED.key)
        assertEquals("hi", SleepVoiceProfiles.localeForLanguage("hi").language)
    }
}
