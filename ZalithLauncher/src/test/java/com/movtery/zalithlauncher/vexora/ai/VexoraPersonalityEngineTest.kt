package com.movtery.zalithlauncher.vexora.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class VexoraPersonalityEngineTest {
    @Test
    fun mapsAllNineCharacterExpressions() {
        val cases = listOf(
            "A simple update." to VexoraEmotion.NEUTRAL,
            "Awesome, great job!" to VexoraEmotion.HAPPY,
            "Unfortunately, that is disappointing." to VexoraEmotion.SAD,
            "Wow, no way!" to VexoraEmotion.SURPRISED,
            "That is unacceptable." to VexoraEmotion.ANGRY,
            "Haha, just teasing." to VexoraEmotion.TEASING,
            "Hmm, let me think." to VexoraEmotion.THINKING,
            "Sorry, that sounds hard." to VexoraEmotion.CARING,
            "Good night, rest well." to VexoraEmotion.SLEEPY
        )

        cases.forEach { (reply, expected) ->
            assertEquals(reply, expected, VexoraPersonalityEngine.styleForReply(reply).emotion)
        }
    }

    @Test
    fun keepsTheCompanionEnglishOnly() {
        val prompt = VexoraPersonalityEngine.systemPrompt()
        assert(prompt.contains("Speak in English only"))
        assertEquals("Hey, welcome back! I'm VEXORA. What are we working on today?",
            VexoraPersonalityEngine.greeting())
    }
}
