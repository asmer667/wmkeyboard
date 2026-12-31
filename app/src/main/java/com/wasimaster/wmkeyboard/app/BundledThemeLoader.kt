package com.wasimaster.wmkeyboard.app

import android.content.Context
import com.wasimaster.wmkeyboard.core.fonts.FontStore
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.theme.FutoTheme
import com.wasimaster.wmkeyboard.core.theme.FutoThemeResult
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.XmlThemeCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Installs bundled XML and FUTO ZIP themes from:
 *
 * assets/theme-library/
 *
 * Subdirectories are supported. Bundled IDs are stable, so opening the app
 * repeatedly updates existing bundled entries instead of creating duplicates.
 */
internal object BundledThemeLoader {

    const val ASSET_DIRECTORY = "theme-library"

    private const val MAX_XML_BYTES = 1024 * 1024
    private const val MAX_DIRECTORY_DEPTH = 8

    /**
     * Loads all valid bundled themes and writes them to the custom theme store
     * in one repository update.
     *
     * Invalid files are skipped. Existing user-created themes are preserved.
     */
    suspend fun install(
        context: Context,
        repository: SettingsRepository,
    ) = withContext(Dispatchers.IO) {
        val assetFiles = collectThemeFiles(context)

        if (assetFiles.isEmpty()) return@withContext

        val imageDirectory = java.io.File(
            context.filesDir,
            "theme_images",
        ).apply {
            mkdirs()
        }

        val fontStore = FontStore.get(context)

        val themes = assetFiles.mapNotNull { assetPath ->
            runCatching {
                when {
                    assetPath.endsWith(".xml", ignoreCase = true) -> {
                        loadXml(context, assetPath)
                    }

                    assetPath.endsWith(".zip", ignoreCase = true) -> {
                        loadFutoZip(
                            context = context,
                            assetPath = assetPath,
                            imageDirectory = imageDirectory,
                            fontStore = fontStore,
                        )
                    }

                    else -> null
                }
            }.getOrNull()
        }

        // Do not touch the existing library if every bundled file failed.
        if (themes.isNotEmpty()) {
            repository.replaceCustomThemes(
                removeIds = emptyList(),
                add = themes,
            )
        }
    }

    /**
     * Recursively discovers XML and ZIP files under the asset directory.
     */
    private fun collectThemeFiles(context: Context): List<String> {
        val found = mutableListOf<String>()

        fun walk(directory: String, depth: Int) {
            if (depth > MAX_DIRECTORY_DEPTH) return

            val children = runCatching {
                context.assets.list(directory).orEmpty()
            }.getOrDefault(emptyArray())

            for (child in children.sorted()) {
                val path = "$directory/$child"

                when {
                    child.endsWith(".xml", ignoreCase = true) ||
                        child.endsWith(".zip", ignoreCase = true) -> {
                        found += path
                    }

                    else -> {
                        walk(path, depth + 1)
                    }
                }
            }
        }

        walk(ASSET_DIRECTORY, 0)
        return found.distinct().sorted()
    }

    /**
     * Decodes one WMKeyboard XML theme.
     */
    private fun loadXml(
        context: Context,
        assetPath: String,
    ): ThemeSpec? {
        val bytes = context.assets.open(assetPath).use {
            readLimited(it, MAX_XML_BYTES)
        } ?: return null

        val decoded = XmlThemeCodec.decode(bytes)

        val theme = when (decoded) {
            is XmlThemeCodec.Result.Success -> decoded.theme
            is XmlThemeCodec.Result.Failure -> null
        } ?: return null

        return theme.copy(
            id = stableId("bundled_xml", assetPath),
        )
    }

    /**
     * Reads and stores one FUTO ZIP theme.
     *
     * ConvertedTheme.stored() is the same storage path used by manual imports,
     * so background images, key images, and supported fonts are preserved.
     */
    private fun loadFutoZip(
        context: Context,
        assetPath: String,
        imageDirectory: java.io.File,
        fontStore: FontStore,
    ): ThemeSpec? {
        val result = context.assets.open(assetPath).use { input ->
            FutoTheme.read(input)
        }

        val converted = result as? FutoThemeResult.Converted
            ?: return null

        return converted.converted.stored(
            id = stableId("bundled_futo", assetPath),
            dir = imageDirectory,
            fontStore = fontStore,
        )
    }

    /**
     * Reads a small XML asset without allowing an unexpectedly large file
     * to consume excessive memory.
     */
    private fun readLimited(
        input: InputStream,
        maximumBytes: Int,
    ): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break

            total += count
            if (total > maximumBytes) return null

            output.write(buffer, 0, count)
        }

        return output.toByteArray()
    }

    /**
     * Stable ID derived from the complete asset path.
     */
    private fun stableId(
        prefix: String,
        assetPath: String,
    ): String {
        val safePath = assetPath
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .ifBlank { "theme" }

        val pathHash = Integer.toHexString(assetPath.hashCode())

        return "${prefix}_${safePath}_$pathHash"
    }
}
