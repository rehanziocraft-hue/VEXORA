package com.movtery.zalithlauncher.ui.screens.content

import android.content.Context
import org.json.JSONObject

/**
 * Checks whether a Cubism 3/4 model bundle has been placed in the app assets.
 *
 * Expected entry point: assets/vexora/live2d/model3.json
 * The model3.json references the .moc3, physics and motion files.
 *
 * This is an asset preflight only. It does not pretend to render a Cubism model;
 * the licensed Live2D Cubism SDK runtime must be integrated separately.
 */
internal object VexoraLive2DAssets {
    const val MODEL_ASSET_PATH = "vexora/live2d/model3.json"

    data class Status(
        val modelJsonFound: Boolean,
        val mocFound: Boolean,
        val physicsFound: Boolean,
        val motionFilesFound: Int,
        val motionFilesExpected: Int,
        val error: String? = null
    ) {
        val bundleReady: Boolean
            get() = modelJsonFound && mocFound &&
                (motionFilesExpected == 0 || motionFilesFound == motionFilesExpected)
    }

    fun inspect(context: Context): Status {
        return try {
            val jsonText = context.assets.open(MODEL_ASSET_PATH).bufferedReader().use { it.readText() }
            val root = JSONObject(jsonText)
            val references = root.optJSONObject("FileReferences")
                ?: return Status(true, false, false, 0, 0, "FileReferences missing")

            val mocPath = references.optString("Moc").takeIf { it.isNotBlank() }
            val mocFound = mocPath != null && assetExists(context, "vexora/live2d/$mocPath")

            val physicsPath = references.optString("Physics").takeIf { it.isNotBlank() }
            val physicsFound = physicsPath != null &&
                assetExists(context, "vexora/live2d/$physicsPath")

            val motions = references.optJSONObject("Motions")
            var expected = 0
            var found = 0
            if (motions != null) {
                val groups = motions.keys()
                while (groups.hasNext()) {
                    val group = motions.getJSONArray(groups.next())
                    for (index in 0 until group.length()) {
                        val file = group.optJSONObject(index)?.optString("File").orEmpty()
                        if (file.isNotBlank()) {
                            expected++
                            if (assetExists(context, "vexora/live2d/$file")) found++
                        }
                    }
                }
            }

            Status(true, mocFound, physicsFound, found, expected)
        } catch (_: java.io.FileNotFoundException) {
            Status(false, false, false, 0, 0, "model3.json not installed")
        } catch (error: Exception) {
            Status(false, false, false, 0, 0, error.message ?: "Invalid Live2D asset bundle")
        }
    }

    private fun assetExists(context: Context, path: String): Boolean =
        try {
            context.assets.open(path).use { true }
        } catch (_: Exception) {
            false
        }
}
