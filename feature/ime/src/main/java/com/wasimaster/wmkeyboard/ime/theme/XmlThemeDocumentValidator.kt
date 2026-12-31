
package com.wasimaster.wmkeyboard.ime.theme

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream

/**
 * Validates XML documents contained in a scanned theme bundle.
 *
 * XML is parsed in memory. No document content is written to disk.
 */
object XmlThemeDocumentValidator {

    sealed interface ValidationResult {
        data class Valid(
            val validatedFiles: Int,
        ) : ValidationResult

        data class Invalid(
            val path: String,
            val reason: Reason,
        ) : ValidationResult
    }

    enum class Reason {
        MISSING_FILE,
        EMPTY_FILE,
        MALFORMED_XML,
        MISSING_ROOT_ELEMENT,
    }

    fun validate(
        bundle: XmlThemeBundleScanner.Bundle,
    ): ValidationResult {
        for (path in bundle.xmlFiles) {
            val bytes = bundle.files[path]
                ?: return ValidationResult.Invalid(
                    path = path,
                    reason = Reason.MISSING_FILE,
                )

            if (bytes.isEmpty()) {
                return ValidationResult.Invalid(
                    path = path,
                    reason = Reason.EMPTY_FILE,
                )
            }

            val valid = parseDocument(bytes)
            if (!valid) {
                return ValidationResult.Invalid(
                    path = path,
                    reason = Reason.MALFORMED_XML,
                )
            }
        }

        return ValidationResult.Valid(
            validatedFiles = bundle.xmlFiles.size,
        )
    }

    private fun parseDocument(bytes: ByteArray): Boolean {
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

            ByteArrayInputStream(bytes).use { input ->
                parser.setInput(input, null)

                var hasRootElement = false

                while (true) {
                    when (parser.next()) {
                        XmlPullParser.START_TAG -> {
                            hasRootElement = true
                        }

                        XmlPullParser.END_DOCUMENT -> {
                            return hasRootElement
                        }
                    }
                }
            }

            false
        } catch (_: Exception) {
            false
        }
    }
}
