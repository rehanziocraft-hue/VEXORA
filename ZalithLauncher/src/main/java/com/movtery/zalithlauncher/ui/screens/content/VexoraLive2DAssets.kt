package com.movtery.zalithlauncher.ui.screens.content

import android.content.Context
import org.json.JSONObject

/**
 * Validates the files referenced by a Cubism 3/4 model bundle.
 *
 * This is an asset preflight only. It does not parse or render Cubism model data;
 * the licensed Live2D Cubism SDK runtime must be integrated separately.
 */
internal object VexoraLive2DAssets {
    const val MODEL_ASSET_PATH = "vexora/live2d/model3.json"
    private const val ASSET_ROOT = "vexora/live2d/"

    data class Status(
        val modelJsonFound: Boolean,
        val mocFound: Boolean,
        val physicsFound: Boolean,
        val motionFilesFound: Int,
        val motionFilesExpected: Int,
        val error: String? = null,
        val textureFilesFound: Int = 0,
        val textureFilesExpected: Int = 0
    ) {
        val bundleReady: Boolean
            get() = modelJsonFound &&
                mocFound &&
                textureFilesExpected > 0 &&
                textureFilesFound == textureFilesExpected &&
                motionFilesFound == motionFilesExpected
    }

    fun inspect(context: Context): Status {
        return try {
            val jsonText = context.assets.open(MODEL_ASSET_PATH)
                .bufferedReader()
                .use { it.readText() }
            val root = JSONObject(jsonText)
            val references = root.optJSONObject("FileReferences")
                ?: return Status(
                    modelJsonFound = true,
                    mocFound = false,
                    physicsFound = false,
                    motionFilesFound = 0,
                    motionFilesExpected = 0,
                    error = "FileReferences missing"
                )

            val mocPath = references.optString("Moc").takeIf(String::isNotBlank)
            val mocFound = mocPath?.let { assetExists(context, it) } ?: false

            val physicsPath = references.optString("Physics").takeIf(String::isNotBlank)
            val physicsFound = physicsPath?.let { assetExists(context, it) } ?: false

            val textures = references.optJSONArray("Textures")
            var textureExpected = 0
            var textureFound = 0
            if (textures != null) {
                for (index in 0 until textures.length()) {
                    val file = textures.optString(index).takeIf(String::isNotBlank) ?: continue
                    textureExpected++
                    if (assetExists(context, file)) textureFound++
                }
            }

            val motions = references.optJSONObject("Motions")
            var motionExpected = 0
            var motionFound = 0
            if (motions != null) {
                val groups = motions.keys()
                while (groups.hasNext()) {
                    val group = motions.optJSONArray(groups.next()) ?: continue
                    for (index in 0 until group.length()) {
                        val file = group.optJSONObject(index)
                            ?.optString("File")
                            ?.takeIf(String::isNotBlank) ?: continue
                        motionExpected++
                        if (assetExists(context, file)) motionFound++
                    }
                }
            }

            val missing = buildList {
                if (!mocFound) add("model moc")
                if (textureExpected == 0) add("texture references")
                else if (textureFound != textureExpected) add("textures")
                if (motionFound != motionExpected) add("motions")
            }
            Status(
                modelJsonFound = true,
                mocFound = mocFound,
                physicsFound = physicsFound,
                motionFilesFound = motionFound,
                motionFilesExpected = motionExpected,
                error = missing.takeIf { it.isNotEmpty() }
                    ?.joinToString(prefix = "Missing: "),
                textureFilesFound = textureFound,
                textureFilesExpected = textureExpected
            )
        } catch (_: java.io.FileNotFoundException) {
            Status(false, false, false, 0, 0, "model3.json not installed")
        } catch (error: Exception) {
            Status(false, false, false, 0, 0, error.message ?: "Invalid Live2D asset bundle")
        }
    }

    /**
     * Model3 references are relative to the live2d asset directory. Reject
     * absolute paths and traversal so a malformed model cannot escape that root.
     */
    private fun assetExists(context: Context, relativePath: String): Boolean {
        val normalized = relativePath.replace('\\\\', '/')
        if (normalized.isBlank() ||
            normalized.startsWith("/") ||
            normalized.split('/').any { it == ".." || it.isBlank() }
        ) return false

        return try {
            context.assets.open(ASSET_ROOT + normalized).use { true }
        } catch (_: Exception) {
            false
        }
    }
}
