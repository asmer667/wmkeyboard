
package com.wasimaster.wmkeyboard.core.theme

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import kotlin.math.roundToInt

/**
 * Imports both:
 * 1. The documented WMKeyboard XML theme format.
 * 2. A supported subset of Android Drawable XML:
 *    selector, item, shape, solid, gradient, stroke and corners.
 */
object XmlThemeCodec {

    private const val ANDROID_NS =
        "http://schemas.android.com/apk/res/android"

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
        INVALID_DRAWABLE,
    }

    private data class DrawableStyle(
        var solidColor: Long? = null,
        var gradient: GradientSpec? = null,
        var borderColor: Long? = null,
        var borderWidthDp: Float? = null,
        var cornerRadiusDp: Int? = null,
    )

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

            parser.setInput(
                ByteArrayInputStream(xml),
                "UTF-8",
            )

            var root: String? = null

            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG) {
                    root = parser.name
                    break
                }
            }

            when (root) {
                "wmkeyboard-theme" -> decodeWmTheme(parser)

                "selector", "shape" ->
                    decodeDrawable(parser, root)

                else -> Result.Failure(Reason.INVALID_ROOT)
            }
        } catch (_: Exception) {
            Result.Failure(Reason.INVALID_XML)
        }
    }

    // ---------------------------------------------------------
    // WMKeyboard XML
    // ---------------------------------------------------------

    private fun decodeWmTheme(
        parser: XmlPullParser,
    ): Result {
        fun attribute(key: String): String? =
            parser.getAttributeValue(null, key)?.trim()

        val name = attribute("name")
            ?.takeIf { it.isNotBlank() }
            ?: return Result.Failure(Reason.MISSING_NAME)

        val dark = when (val value = attribute("dark")) {
            null -> true
            "true" -> true
            "false" -> false
            else -> return Result.Failure(Reason.INVALID_BOOLEAN)
        }

        fun color(key: String): Long? {
            val value = attribute(key) ?: return null
            return parseColor(value)
        }

        val colorNames = listOf(
            "boardBackground",
            "keyBackground",
            "keyText",
            "modifierKeyBackground",
            "enterKeyBackground",
            "enterKeyText",
            "accent",
        )

        for (key in colorNames) {
            if (attribute(key) != null && color(key) == null) {
                return Result.Failure(Reason.INVALID_COLOR)
            }
        }

        val defaults = ThemeSpec(
            id = "xml_defaults",
            name = name,
        )

        return Result.Success(
            ThemeSpec(
                id = newThemeId(),
                name = name,
                dark = dark,
                boardBackground =
                    color("boardBackground")
                        ?: defaults.boardBackground,
                keyBackground =
                    color("keyBackground")
                        ?: 0xFF303338,
                keyText =
                    color("keyText")
                        ?: 0xFFE9E9EE,
                modifierKeyBackground =
                    color("modifierKeyBackground")
                        ?: 0xFF222428,
                enterKeyBackground =
                    color("enterKeyBackground")
                        ?: 0xFF4C8DF6,
                enterKeyText =
                    color("enterKeyText")
                        ?: 0xFF0B1220,
                accent =
                    color("accent")
                        ?: 0xFF8AB4F8,
            ),
        )
    }

    // ---------------------------------------------------------
    // Android Drawable XML
    // ---------------------------------------------------------

    private fun decodeDrawable(
        parser: XmlPullParser,
        rootName: String,
    ): Result {
        var normalStyle: DrawableStyle? = null
        var pressedStyle: DrawableStyle? = null

        var currentStyle: DrawableStyle? = null
        var currentItemPressed = false
        var insideItem = false

        fun androidAttribute(key: String): String? {
            return parser.getAttributeValue(ANDROID_NS, key)
                ?: parser.getAttributeValue(null, key)
        }

        fun parseCurrentGradient(): GradientSpec? {
            val start = androidAttribute("startColor")
                ?.let(::parseColor)
                ?: return null

            val center = androidAttribute("centerColor")
                ?.let(::parseColor)

            val end = androidAttribute("endColor")
                ?.let(::parseColor)
                ?: return null

            val colors = if (center != null) {
                listOf(start, center, end)
            } else {
                listOf(start, end)
            }

            val angle = androidAttribute("angle")
                ?.toFloatOrNull()
                ?: 0f

            val type = when (
                androidAttribute("type")?.lowercase()
            ) {
                "radial" -> GradientType.RADIAL
                "sweep" -> GradientType.SWEEP
                else -> GradientType.LINEAR
            }

            return GradientSpec(
                colors = colors,
                type = type,
                angleDeg = angle,
            )
        }

        fun finishItem() {
            val style = currentStyle ?: return

            if (currentItemPressed) {
                pressedStyle = style
            } else {
                normalStyle = style
            }

            currentStyle = null
            insideItem = false
        }

        while (true) {
            when (parser.next()) {

                XmlPullParser.START_TAG -> {
                    when (parser.name) {

                        "item" -> {
                            insideItem = true
                            currentStyle = DrawableStyle()

                            currentItemPressed =
                                androidAttribute("state_pressed")
                                    ?.equals("true", true)
                                    ?: false
                        }

                        "shape" -> {
                            if (currentStyle == null) {
                                currentStyle = DrawableStyle()
                            }
                        }

                        "solid" -> {
                            val value =
                                androidAttribute("color")
                                    ?: return Result.Failure(
                                        Reason.INVALID_DRAWABLE,
                                    )

                            val parsed = parseColor(value)
                                ?: return Result.Failure(
                                    Reason.INVALID_COLOR,
                                )

                            currentStyle?.solidColor = parsed
                        }

                        "gradient" -> {
                            val gradient =
                                parseCurrentGradient()
                                    ?: return Result.Failure(
                                        Reason.INVALID_DRAWABLE,
                                    )

                            currentStyle?.gradient = gradient
                        }

                        "stroke" -> {
                            val colorValue =
                                androidAttribute("color")
                                    ?: return Result.Failure(
                                        Reason.INVALID_DRAWABLE,
                                    )

                            val borderColor =
                                parseColor(colorValue)
                                    ?: return Result.Failure(
                                        Reason.INVALID_COLOR,
                                    )

                            val widthValue =
                                androidAttribute("width")
                                    ?: "0dp"

                            val width =
                                parseDimensionDp(widthValue)
                                    ?: return Result.Failure(
                                        Reason.INVALID_DRAWABLE,
                                    )

                            currentStyle?.borderColor = borderColor
                            currentStyle?.borderWidthDp =
                                width.coerceAtLeast(0f)
                        }

                        "corners" -> {
                            val radius =
                                androidAttribute("radius")
                                    ?: return Result.Failure(
                                        Reason.INVALID_DRAWABLE,
                                    )

                            val parsed =
                                parseDimensionDp(radius)
                                    ?: return Result.Failure(
                                        Reason.INVALID_DRAWABLE,
                                    )

                            currentStyle?.cornerRadiusDp =
                                parsed.roundToInt().coerceAtLeast(0)
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    if (parser.name == "item" && insideItem) {
                        finishItem()
                    }

                    if (parser.name == rootName) {
                        break
                    }
                }

                XmlPullParser.END_DOCUMENT -> break
            }
        }

        if (rootName == "shape" && normalStyle == null) {
            normalStyle = currentStyle
        }

        val normal = normalStyle
            ?: return Result.Failure(Reason.INVALID_DRAWABLE)

        val background =
            normal.solidColor
                ?: normal.gradient?.colors?.firstOrNull()
                ?: return Result.Failure(Reason.INVALID_DRAWABLE)

        val pressedBackground =
            pressedStyle?.solidColor
                ?: pressedStyle?.gradient?.colors?.lastOrNull()

        val theme = ThemeSpec(
            id = newThemeId(),
            name = "Imported Drawable Theme",

            // Normal key appearance
            keyBackground = background,
            keyGradient = normal.gradient,
            keyGradientEveryKey = true,

            // Pressed key appearance
            pressedKeyBackground = pressedBackground,
            pressedKeyGradient = pressedStyle?.gradient,

            // Normal border
            keyBorderColor = normal.borderColor,
            keyBorderWidthDp = normal.borderWidthDp ?: 0f,

            // Pressed border
            pressedKeyBorderColor = pressedStyle?.borderColor,
            pressedKeyBorderWidthDp = pressedStyle?.borderWidthDp,

            // Normal corner radius
            keyCornerRadiusDp = normal.cornerRadiusDp,
        )

        return Result.Success(theme)
    }

    // ---------------------------------------------------------
    // Color parsing
    // ---------------------------------------------------------

    private fun parseColor(value: String): Long? {
        val text = value.trim().removePrefix("#")

        return try {
            when (text.length) {
                3 -> {
                    val r = text[0].digitToInt(16)
                    val g = text[1].digitToInt(16)
                    val b = text[2].digitToInt(16)

                    argb(
                        255,
                        r * 17,
                        g * 17,
                        b * 17,
                    )
                }

                4 -> {
                    val a = text[0].digitToInt(16)
                    val r = text[1].digitToInt(16)
                    val g = text[2].digitToInt(16)
                    val b = text[3].digitToInt(16)

                    argb(
                        a * 17,
                        r * 17,
                        g * 17,
                        b * 17,
                    )
                }

                6 -> {
                    val parsed = text.toLong(16)
                    (0xFF000000L or parsed) and 0xFFFFFFFFL
                }

                8 -> {
                    text.toLong(16) and 0xFFFFFFFFL
                }

                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun argb(
        a: Int,
        r: Int,
        g: Int,
        b: Int,
    ): Long {
        return (
            (a.toLong() shl 24) or
                (r.toLong() shl 16) or
                (g.toLong() shl 8) or
                b.toLong()
            ) and 0xFFFFFFFFL
    }

    // ---------------------------------------------------------
    // Drawable dimensions
    // ---------------------------------------------------------

    private fun parseDimensionDp(value: String): Float? {
        val text = value.trim().lowercase()

        val number = when {
            text.endsWith("dip") ->
                text.removeSuffix("dip")

            text.endsWith("dp") ->
                text.removeSuffix("dp")

            else -> return null
        }

        return number.trim().toFloatOrNull()
            ?.takeIf { it.isFinite() }
    }

    private fun newThemeId(): String {
        return "xml_${System.currentTimeMillis()}"
    }
}
