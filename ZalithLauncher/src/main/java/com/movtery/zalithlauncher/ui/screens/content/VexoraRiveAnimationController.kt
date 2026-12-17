package com.movtery.zalithlauncher.ui.screens.content

import app.rive.runtime.kotlin.RiveAnimationView

/**
 * Maps VEXORA personality and TTS state to the inputs defined by
 * docs/VEXORA_RIVE_CHARACTER_CONTRACT.md.
 *
 * The .riv authoring file must expose:
 * - State machine: VexoraPersonality
 * - Number input: mood
 * - Boolean inputs: is_talking, is_thinking
 *
 * Missing inputs are ignored safely so a not-yet-authored asset cannot crash
 * the launcher.
 */
internal object VexoraRiveAnimationController {
    private val moodValues = mapOf(
        "CALM" to 0f,
        "IDLE" to 0f,
        "HAPPY" to 1f,
        "SAD" to 2f,
        "SURPRISED" to 3f,
        "ANGRY" to 4f,
        "TEASING" to 5f,
        "THINKING" to 6f,
        "CARING" to 7f,
        "SLEEPY" to 8f
    )

    fun apply(
        view: RiveAnimationView,
        mood: String,
        isTalking: Boolean
    ) {
        val normalizedMood = mood.trim().uppercase()
        val moodValue = moodValues[normalizedMood] ?: moodValues.getValue("CALM")

        runCatching {
            view.setNumberState("VexoraPersonality", "mood", moodValue)
        }
        runCatching {
            view.setBooleanState("VexoraPersonality", "is_talking", isTalking)
        }
        runCatching {
            view.setBooleanState(
                "VexoraPersonality",
                "is_thinking",
                normalizedMood == "THINKING"
            )
        }
    }
}
