
package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.net.Uri
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.XmlThemeCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads one XML theme and saves it in the existing custom-theme store.
 *
 * Returns the saved theme, or null when the file cannot be imported.
 */
internal suspend fun importXmlTheme(
    context: Context,
    repository: SettingsRepository,
    uri: Uri,
    id: String,
): ThemeSpec? = withContext(Dispatchers.IO) {
    try {
        val bytes = context.contentResolver
            .openInputStream(uri)
            ?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0

                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break

                    total += count
                    if (total > 1024 * 1024) return@withContext null

                    output.write(buffer, 0, count)
                }

                output.toByteArray()
            } ?: return@withContext null

        val decoded = XmlThemeCodec.decode(bytes)
        val theme = (decoded as? XmlThemeCodec.Result.Success)
            ?.theme
            ?.copy(id = id)
            ?: return@withContext null

        repository.upsertCustomTheme(theme)
        theme
    } catch (_: Exception) {
        null
    }
}
