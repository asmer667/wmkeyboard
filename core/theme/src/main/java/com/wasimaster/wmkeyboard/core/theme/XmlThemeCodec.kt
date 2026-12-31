
package com.wasimaster.wmkeyboard.core.theme

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream

/**
 * Imports the documented WMKeyboard XML theme format.
 *
 * Supported root element:
 * <wmkeyboard-theme
 *   name="Example"
 *   dark="true"
 *   boardBackground="#FF17181C"
 *   keyBackground="#FF303338"
 *   keyText="#FFE9E9EE"
 *   modifierKeyBackground="#FF222428"
 *   enterKeyBackground="#FF4C8DF6"
 *   enterKeyText="#FF0B1220"
 *   accent="#FF8AB4F8"
 * />
 */
object XmlThemeCodec {

    sealed interface Result {
        data class Success(val theme: ThemeSpec) : Result
        data class Failure(val reason: Reason) : Result
    }

    enum class Reason {
        INVALID_XML,
        INVALID_ROOT,
        MISSING_NAME,
        INVALID_COLOR,
        INVALID_BOOLEAN,
    }

    fun decode(xml: ByteArray): Result {
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(
                XmlPullParser.FEATURE_PROCESS_NAMESPACES,
                true,
            )
            parser.setFeature(
                XmlPullParser.FEATURE_PROCESS_DOCDECL,
                false,
            )
            parser.setInput(ByteArrayInputStream(xml), "UTF-8")

            var rootFound = false
            var name: String? = null
            var dark = true

            var boardBackground: Long? = null
            var keyBackground: Long? = null
            var keyText: Long? = null
            var modifierKeyBackground: Long? = null
            var enterKeyBackground: Long? = null
            var enterKeyText: Long? = null
            var accent: Long? = null

            while (true) {
                when (parser.next()) {
                    XmlPullParser.START_TAG -> {
                        if (rootFound) {
                            continue
                        }

                        if (parser.name != "wmkeyboard-theme") {
                            return Result.Failure(Reason.INVALID_ROOT)
                        }

                        rootFound = true

                        fun attribute(key: String): String? =
                            parser.getAttributeValue(null, key)?.trim()

                        name = attribute("name")
                            ?.takeIf { it.isNotBlank() }

                        val darkValue = attribute("dark")
                        if (darkValue != null) {
                            dark = when (darkValue.lowercase()) {
                                "true" -> true
                                "false" -> false
                                else -> return Result.Failure(
                                    Reason.INVALID_BOOLEAN,
                                )
                            }
                        }

                        fun color(key: String): Long? {
                            val value = attribute(key) ?: return null
                            return parseColor(value)
                        }

                        boardBackground = color("boardBackground")
                        keyBackground = color("keyBackground")
                        keyText = color("keyText")
                        modifierKeyBackground =
                            color("modifierKeyBackground")
                        enterKeyBackground =
                            color("enterKeyBackground")
                        enterKeyText = color("enterKeyText")
                        accent = color("accent")

                        val colorNames = listOf(
                            "boardBackground",
                            "keyBackground",
                            "keyText",
                            "modifierKeyBackground",
                            "enterKeyBackground",
                            "enterKeyText",
                            "accent",
                        )

                        if (colorNames.any {
                                attribute(it) != null &&
                                    color(it) == null
                            }
                        ) {
                            return Result.Failure(Reason.INVALID_COLOR)
                        }
                    }

                    XmlPullParser.END_DOCUMENT -> break
                }
            }

            if (!rootFound) {
                return Result.Failure(Reason.INVALID_ROOT)
            }

            val themeName = name
                ?: return Result.Failure(Reason.MISSING_NAME)

            Result.Success(
                ThemeSpec(
                    id = "xml_${System.currentTimeMillis()}",
                    name = themeName,
                    dark = dark,
                    boardBackground = boardBackground
                        ?: ThemeSpec(
                            id = "xml_defaults",
                            name = themeName,
                        ).boardBackground,
                    keyBackground = keyBackground
                        ?: 0xFF303338,
                    keyText = keyText
                        ?: 0xFFE9E9EE,
                    modifierKeyBackground = modifierKeyBackground
                        ?: 0xFF222428,
                    enterKeyBackground = enterKeyBackground
                        ?: 0xFF4C8DF6,
                    enterKeyText = enterKeyText
                        ?: 0xFF0B1220,
                    accent = accent
                        ?: 0xFF8AB4F8,
                ),
            )
        } catch (_: Exception) {
            Result.Failure(Reason.INVALID_XML)
        }
    }

    private fun parseColor(value: String): Long? {
        val text = value.removePrefix("#")

        if (text.length != 6 && text.length != 8) {
            return null
        }

        val parsed = text.toLongOrNull(16) ?: return null

        return if (text.length == 6) {
            (0xFF000000L or parsed) and 0xFFFFFFFFL
        } else {
            parsed and 0xFFFFFFFFL
        }
    }
}
