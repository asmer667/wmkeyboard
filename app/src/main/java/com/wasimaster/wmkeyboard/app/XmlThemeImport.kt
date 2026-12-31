
package com.wasimaster.wmkeyboard.app

import android.content.Context
import android.net.Uri
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import com.wasimaster.wmkeyboard.core.theme.XmlThemeCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Reads and decodes one WMKeyboard XML theme.
 *
 * Does not save or apply the theme.
 * The caller owns repository updates and batch handling.
 */
internal suspend fun readXmlTheme(
    context: Context,
    uri: Uri,
    id: String,
): ThemeSpec? = withContext(Dispatchers.IO) {
    try {
        val bytes = context.contentResolver
            .openInputStream(uri)
            ?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0

                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break

                    total += count
                    if (total > 1024 * 1024) {
                        return@withContext null
                    }

                    output.write(buffer, 0, count)
                }

                output.toByteArray()
            } ?: return@withContext null

        val decoded = XmlThemeCodec.decode(bytes)

        (decoded as? XmlThemeCodec.Result.Success)
            ?.theme
            ?.copy(id = id)
    } catch (_: Exception) {
        null
    }
}
