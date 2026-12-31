
package com.wasimaster.wmkeyboard.ime.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class XmlThemeDocumentValidatorTest {

    @Test
    fun acceptsValidXmlDocument() {
        val bundle = bundle(
            "theme/layout.xml" to
                """<layout><item name="key"/></layout>""".toByteArray(),
        )

        val result = XmlThemeDocumentValidator.validate(bundle)

        assertEquals(
            XmlThemeDocumentValidator.ValidationResult.Valid(1),
            result,
        )
    }

    @Test
    fun acceptsMultipleValidXmlDocuments() {
        val bundle = bundle(
            "theme/layout.xml" to "<layout/>".toByteArray(),
            "theme/drawable.xml" to "<shape/>".toByteArray(),
        )

        val result = XmlThemeDocumentValidator.validate(bundle)

        assertEquals(
            XmlThemeDocumentValidator.ValidationResult.Valid(2),
            result,
        )
    }

    @Test
    fun rejectsEmptyXmlDocument() {
        val bundle = bundle(
            "theme/layout.xml" to byteArrayOf(),
        )

        val result = XmlThemeDocumentValidator.validate(bundle)

        assertEquals(
            XmlThemeDocumentValidator.ValidationResult.Invalid(
                "theme/layout.xml",
                XmlThemeDocumentValidator.Reason.EMPTY_FILE,
            ),
            result,
        )
    }

    @Test
    fun rejectsMalformedXmlDocument() {
        val bundle = bundle(
            "theme/layout.xml" to
                "<layout><item></layout>".toByteArray(),
        )

        val result = XmlThemeDocumentValidator.validate(bundle)

        assertEquals(
            XmlThemeDocumentValidator.ValidationResult.Invalid(
                "theme/layout.xml",
                XmlThemeDocumentValidator.Reason.MALFORMED_XML,
            ),
            result,
        )
    }

    @Test
    fun rejectsDocumentWithoutRootElement() {
        val bundle = bundle(
            "theme/layout.xml" to
                "<?xml version=\"1.0\"?>".toByteArray(),
        )

        val result = XmlThemeDocumentValidator.validate(bundle)

        assertEquals(
            XmlThemeDocumentValidator.ValidationResult.Invalid(
                "theme/layout.xml",
                XmlThemeDocumentValidator.Reason.MALFORMED_XML,
            ),
            result,
        )
    }

    @Test
    fun rejectsMissingXmlFile() {
        val bundle = XmlThemeBundleScanner.Bundle(
            files = emptyMap(),
            xmlFiles = listOf("theme/missing.xml"),
        )

        val result = XmlThemeDocumentValidator.validate(bundle)

        assertEquals(
            XmlThemeDocumentValidator.ValidationResult.Invalid(
                "theme/missing.xml",
                XmlThemeDocumentValidator.Reason.MISSING_FILE,
            ),
            result,
        )
    }

    private fun bundle(
        vararg entries: Pair<String, ByteArray>,
    ): XmlThemeBundleScanner.Bundle {
        val files = entries.toMap()

        return XmlThemeBundleScanner.Bundle(
            files = files,
            xmlFiles = files.keys.sorted(),
        )
    }
}
