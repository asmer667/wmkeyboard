package com.wasimaster.wmkeyboard.app

import android.content.Context
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.XmlThemeCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Loads WMKeyboard XML themes bundled in app assets.
 *
 * Files are read from:
 * assets/theme-library/
 *
 * Every filename gets a stable reserved ID, so bundled themes
 * can be updated without creating duplicate entries.
 */
internal object BundledThemeLoader {

    const val ASSET_DIRECTORY = "theme-library"

    private const val MAX_THEME_BYTES = 1024 * 1024

    suspend fun load(context: Context): List<ThemeSpec> =
        withContext(Dispatchers.IO) {
            val files = runCatching {
                context.assets
                    .list(ASSET_DIRECTORY)
                    .orEmpty()
                    .filter { it.endsWith(".xml", ignoreCase = true) }
                    .sorted()
            }.getOrDefault(emptyList())

            files.mapNotNull { fileName ->
                runCatching {
                    val bytes = context.assets
                        .open("$ASSET_DIRECTORY/$fileName")
                        .use { readLimited(it) }
                        ?: return@runCatching null

                    val decoded = XmlThemeCodec.decode(bytes)

                    val theme = when (decoded) {
                        is XmlThemeCodec.Result.Success -> decoded.theme
                        is XmlThemeCodec.Result.Failure -> null
                    } ?: return@runCatching null

                    val stem = fileName
                        .substringBeforeLast('.')
                        .lowercase()

                    val safeName = stem
                        .replace(Regex("[^a-z0-9_-]+"), "_")
                        .trim('_')
                        .ifBlank { "theme" }

                    val stableSuffix =
                        Integer.toHexString(fileName.hashCode())

                    theme.copy(
                        id = "bundled_xml_${safeName}_$stableSuffix"
                    )
                }.getOrNull()
            }
        }

    private fun readLimited(input: InputStream): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0

        while (true) {
            val count = input.read(buffer)
            if (count < 0) break

            total += count
            if (total > MAX_THEME_BYTES) return null

            output.write(buffer, 0, count)
        }

        return output.toByteArray()
    }
}
