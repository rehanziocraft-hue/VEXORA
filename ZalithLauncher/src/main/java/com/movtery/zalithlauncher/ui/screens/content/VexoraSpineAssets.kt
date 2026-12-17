package com.movtery.zalithlauncher.ui.screens.content

import android.content.Context
import org.json.JSONObject

/**
 * Preflights a Spine JSON/atlas/texture export.
 *
 * This intentionally does not claim to render Spine data. Rendering requires
 * the matching licensed Spine runtime and a compatible Android view bridge.
 */
internal object VexoraSpineAssets {
    private const val ROOT = "vexora/spine/"
    const val SKELETON_PATH = ROOT + "VEXORA.json"
    const val ATLAS_PATH = ROOT + "VEXORA.atlas"
    val REQUIRED_ANIMATIONS = setOf(
        "idle", "blink", "talk", "happy", "sad", "surprised",
        "angry", "teasing", "thinking", "caring", "sleepy"
    )

    data class Status(
        val skeletonFound: Boolean,
        val atlasFound: Boolean,
        val texturePagesFound: Int,
        val texturePagesExpected: Int,
        val animationNames: Set<String>,
        val missingAnimationNames: Set<String>,
        val error: String? = null
    ) {
        val bundleReady: Boolean
            get() = skeletonFound && atlasFound &&
                texturePagesExpected > 0 &&
                texturePagesFound == texturePagesExpected &&
                missingAnimationNames.isEmpty()
    }

    fun inspect(context: Context): Status = try {
        val skeletonText = context.assets.open(SKELETON_PATH)
            .bufferedReader().use { it.readText() }
        val skeleton = JSONObject(skeletonText)
        val animations = skeleton.optJSONObject("animations")
        val animationNames = buildSet {
            if (animations != null) {
                val keys = animations.keys()
                while (keys.hasNext()) add(keys.next())
            }
        }

        val atlasText = context.assets.open(ATLAS_PATH)
            .bufferedReader().use { it.readText() }
        val pages = atlasText.lineSequence()
            .map { it.trim() }
            .filter { it.endsWith(".png", ignoreCase = true) }
            .distinct()
            .toList()
        val found = pages.count { page ->
            val safeName = page.substringAfterLast('/')
            runCatching {
                context.assets.open(ROOT + safeName).use { true }
            }.getOrDefault(false)
        }
        val skeletonValid = skeleton.optJSONObject("bones") != null ||
            skeleton.optJSONArray("bones") != null
        val missingAnimations = REQUIRED_ANIMATIONS - animationNames
        val missing = buildList {
            if (!skeletonValid) add("skeleton bones")
            if (pages.isEmpty()) add("atlas texture page references")
            if (found != pages.size) add("texture pages")
            if (missingAnimations.isNotEmpty()) add("animations: ${missingAnimations.sorted().joinToString()}")
        }
        Status(
            skeletonFound = skeletonValid,
            atlasFound = true,
            texturePagesFound = found,
            texturePagesExpected = pages.size,
            animationNames = animationNames,
            missingAnimationNames = missingAnimations,
            error = missing.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Missing: ")
        )
    } catch (error: Exception) {
        Status(
            skeletonFound = false,
            atlasFound = false,
            texturePagesFound = 0,
            texturePagesExpected = 0,
            animationNames = emptySet(),
            missingAnimationNames = REQUIRED_ANIMATIONS,
            error = error.message ?: "Spine model bundle not installed"
        )
    }
}

/** Maps shared VEXORA mood states to the agreed Spine animation names. */
internal object VexoraSpineAnimationMap {
    fun forMood(mood: String): String = when (mood.uppercase()) {
        "HAPPY" -> "happy"
        "THINKING" -> "thinking"
        "CARING", "GENTLE" -> "caring"
        "SAD" -> "sad"
        "SURPRISED" -> "surprised"
        "ANGRY" -> "angry"
        "TEASING" -> "teasing"
        "SLEEPY" -> "sleepy"
        else -> "idle"
    }

    const val TALK = "talk"
    const val BLINK = "blink"
}
