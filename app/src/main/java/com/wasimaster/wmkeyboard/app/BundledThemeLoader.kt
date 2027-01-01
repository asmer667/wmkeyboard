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
import java.io.File
import java.io.InputStream

/**
 * Installs bundled XML and FUTO ZIP themes from:
 *
 * assets/theme-library/
 *
 * Supports nested directories and arbitrary drawable directory names.
 *
 * XML drawable resources are indexed by filename and supplied to
 * XmlThemeCodec, allowing references such as:
 *
 * @drawable/c999
 * @drawable/c999_pressed
 *
 * Resources belonging to different top-level theme folders are isolated.
 */
internal object BundledThemeLoader {

    const val ASSET_DIRECTORY = "theme-library"

    private const val MAX_XML_BYTES = 1024 * 1024
    private const val MAX_DIRECTORY_DEPTH = 12
    private const val MAX_RESOURCE_FILES = 512
    private const val MAX_TOTAL_RESOURCE_BYTES = 16 * 1024 * 1024

    private data class ThemeAssetScope(
        val key: String,
        val xmlFiles: List<String>,
    )

    /**
     * Loads bundled XML and FUTO themes.
     *
     * Existing user-created themes are preserved.
     * Bundled entries are updated by their stable IDs.
     */
    suspend fun install(
        context: Context,
        repository: SettingsRepository,
    ) = withContext(Dispatchers.IO) {

        val assetFiles = collectThemeFiles(context)

        if (assetFiles.isEmpty()) return@withContext

        val xmlFiles = assetFiles.filter {
            it.endsWith(".xml", ignoreCase = true)
        }

        val zipFiles = assetFiles.filter {
            it.endsWith(".zip", ignoreCase = true)
        }

        val xmlResourcesByScope = buildXmlResourceScopes(
            context = context,
            xmlFiles = xmlFiles,
        )

        val imageDirectory = File(
            context.filesDir,
            "theme_images",
        ).apply {
            mkdirs()
        }

        val fontStore = FontStore.get(context)

        val themes = mutableListOf<ThemeSpec>()

        for (assetPath in xmlFiles) {
            val scopeKey = getScopeKey(assetPath)

            val resources = xmlResourcesByScope[scopeKey]
                ?: emptyMap()

            val theme = runCatching {
                loadXml(
                    context = context,
                    assetPath = assetPath,
                    drawableResources = resources,
                )
            }.getOrNull()

            if (theme != null) {
                themes += theme
            }
        }

        for (assetPath in zipFiles) {
            val theme = runCatching {
                loadFutoZip(
                    context = context,
                    assetPath = assetPath,
                    imageDirectory = imageDirectory,
                    fontStore = fontStore,
                )
            }.getOrNull()

            if (theme != null) {
                themes += theme
            }
        }

        // Preserve the existing library if no bundled theme was valid.
        if (themes.isNotEmpty()) {
            repository.replaceCustomThemes(
                removeIds = emptyList(),
                add = themes,
            )
        }
    }

    // ---------------------------------------------------------
    // Asset discovery
    // ---------------------------------------------------------

    /**
     * Recursively discovers XML and ZIP files.
     *
     * Directory names are not interpreted as resource types.
     * Any nested directory can contain drawable resources.
     */
    private fun collectThemeFiles(
        context: Context,
    ): List<String> {

        val found = mutableListOf<String>()

        fun walk(
            directory: String,
            depth: Int,
        ) {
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
                        walk(
                            directory = path,
                            depth = depth + 1,
                        )
                    }
                }
            }
        }

        walk(
            directory = ASSET_DIRECTORY,
            depth = 0,
        )

        return found.distinct().sorted()
    }

    // ---------------------------------------------------------
    // Theme resource scopes
    // ---------------------------------------------------------

    /**
     * Determines the resource scope of an asset.
     *
     * Example:
     *
     * theme-library/Blue/theme.xml
     * theme-library/Blue/drawable/c999.xml
     *
     * Both belong to the Blue scope.
     *
     * Root-level XML assets share the root scope.
     */
    private fun getScopeKey(
        assetPath: String,
    ): String {
        val relative = assetPath
            .removePrefix("$ASSET_DIRECTORY/")
            .replace('\\', '/')

        return relative.substringBefore(
            delimiter = "/",
            missingDelimiterValue = "",
        )
    }

    /**
     * Builds an isolated drawable resource map for each theme scope.
     *
     * Resource lookup is performed by filename, not directory name.
     *
     * Therefore all of these are valid:
     *
     * drawable/c999.xml
     * drawable-1/c999.xml
     * drawable-2/c999.xml
     * drawable-v2/c999.xml
     * resources/custom/c999.xml
     */
    private fun buildXmlResourceScopes(
        context: Context,
        xmlFiles: List<String>,
    ): Map<String, Map<String, ByteArray>> {

        val grouped = xmlFiles.groupBy {
            getScopeKey(it)
        }

        val result =
            mutableMapOf<String, Map<String, ByteArray>>()

        for ((scopeKey, paths) in grouped) {

            val resources =
                linkedMapOf<String, ByteArray>()

            var totalBytes = 0

            for (path in paths.sorted()) {

                if (resources.size >= MAX_RESOURCE_FILES) {
                    break
                }

                val bytes = runCatching {
                    context.assets.open(path).use {
                        readLimited(it, MAX_XML_BYTES)
                    }
                }.getOrNull() ?: continue

                totalBytes += bytes.size

                if (totalBytes > MAX_TOTAL_RESOURCE_BYTES) {
                    break
                }

                val relativePath = path
                    .removePrefix("$ASSET_DIRECTORY/")
                    .replace('\\', '/')

                resources[relativePath] = bytes
            }

            result[scopeKey] = resources
        }

        return result
    }

    // ---------------------------------------------------------
    // XML theme loading
    // ---------------------------------------------------------

    /**
     * Decodes one XML theme and supplies all XML resources
     * belonging to the same theme scope.
     */
    private fun loadXml(
        context: Context,
        assetPath: String,
        drawableResources: Map<String, ByteArray>,
    ): ThemeSpec? {

        val bytes = context.assets.open(assetPath).use {
            readLimited(
                input = it,
                maximumBytes = MAX_XML_BYTES,
            )
        } ?: return null

        val decoded = XmlThemeCodec.decode(
            xml = bytes,
            drawableResources = drawableResources,
        )

        val theme = when (decoded) {
            is XmlThemeCodec.Result.Success ->
                decoded.theme

            is XmlThemeCodec.Result.Failure ->
                null
        } ?: return null

        return theme.copy(
            id = stableId(
                prefix = "bundled_xml",
                assetPath = assetPath,
            ),
        )
    }

    // ---------------------------------------------------------
    // FUTO ZIP loading
    // ---------------------------------------------------------

    /**
     * Reads and stores one FUTO ZIP theme.
     *
     * Uses the same storage path as manual FUTO imports.
     */
    private fun loadFutoZip(
        context: Context,
        assetPath: String,
        imageDirectory: File,
        fontStore: FontStore,
    ): ThemeSpec? {

        val result = context.assets.open(assetPath).use {
            FutoTheme.read(it)
        }

        val converted =
            result as? FutoThemeResult.Converted
                ?: return null

        return converted.converted.stored(
            id = stableId(
                prefix = "bundled_futo",
                assetPath = assetPath,
            ),
            dir = imageDirectory,
            fontStore = fontStore,
        )
    }

    // ---------------------------------------------------------
    // Limited stream reading
    // ---------------------------------------------------------

    /**
     * Reads an asset while enforcing a strict size limit.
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

            if (total > maximumBytes) {
                return null
            }

            output.write(
                buffer,
                0,
                count,
            )
        }

        return output.toByteArray()
    }

    // ---------------------------------------------------------
    // Stable theme IDs
    // ---------------------------------------------------------

    /**
     * Generates a stable ID from the complete asset path.
     *
     * Including the directory path prevents two themes with
     * the same filename in different folders from colliding.
     */
    private fun stableId(
        prefix: String,
        assetPath: String,
    ): String {

        val safePath = assetPath
            .substringAfter("$ASSET_DIRECTORY/")
            .lowercase()
            .replace(
                Regex("[^a-z0-9_-]+"),
                "_",
            )
            .trim('_')
            .ifBlank {
                "theme"
            }

        val pathHash = Integer.toHexString(
            assetPath.hashCode(),
        )

        return "${prefix}_${safePath}_$pathHash"
    }
}
