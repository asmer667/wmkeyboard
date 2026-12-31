
package com.wasimaster.wmkeyboard.ime.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XmlThemeBundleScannerTest {

    @Test
    fun scansArchiveAndFindsXmlFiles() {
        val archive = zip(
            "theme/layout.xml" to "<layout/>".toByteArray(),
            "theme/drawable.xml" to "<shape/>".toByteArray(),
            "theme/readme.txt" to "Theme".toByteArray(),
        )

        val result = XmlThemeBundleScanner.scan(archive.inputStream())

        assertTrue(result is XmlThemeBundleScanner.ScanResult.Success)
        val bundle = (result as XmlThemeBundleScanner.ScanResult.Success).bundle

        assertEquals(
            listOf("theme/drawable.xml", "theme/layout.xml"),
            bundle.xmlFiles,
        )
        assertEquals(3, bundle.files.size)
    }

    @Test
    fun rejectsArchiveWithoutXmlFiles() {
        val archive = zip(
            "readme.txt" to "No XML".toByteArray(),
        )

        val result = XmlThemeBundleScanner.scan(archive.inputStream())

        assertEquals(
            XmlThemeBundleScanner.ScanResult.Failure(
                XmlThemeBundleScanner.Reason.NO_XML_FILES,
            ),
            result,
        )
    }

    @Test
    fun rejectsEmptyArchive() {
        val result = XmlThemeBundleScanner.scan(
            zip().inputStream(),
        )

        assertEquals(
            XmlThemeBundleScanner.ScanResult.Failure(
                XmlThemeBundleScanner.Reason.EMPTY_ARCHIVE,
            ),
            result,
        )
    }

    @Test
    fun rejectsInvalidArchive() {
        val result = XmlThemeBundleScanner.scan(
            "not a zip archive".toByteArray().inputStream(),
        )

        assertEquals(
            XmlThemeBundleScanner.ScanResult.Failure(
                XmlThemeBundleScanner.Reason.INVALID_ARCHIVE,
            ),
            result,
        )
    }

    @Test
    fun rejectsParentDirectoryTraversal() {
        val archive = zip(
            "../outside.xml" to "<layout/>".toByteArray(),
        )

        val result = XmlThemeBundleScanner.scan(archive.inputStream())

        assertEquals(
            XmlThemeBundleScanner.ScanResult.Failure(
                XmlThemeBundleScanner.Reason.INVALID_PATH,
            ),
            result,
        )
    }

    @Test
    fun rejectsAbsolutePaths() {
        val archive = zip(
            "/outside.xml" to "<layout/>".toByteArray(),
        )

        val result = XmlThemeBundleScanner.scan(archive.inputStream())

        assertEquals(
            XmlThemeBundleScanner.ScanResult.Failure(
                XmlThemeBundleScanner.Reason.INVALID_PATH,
            ),
            result,
        )
    }

    @Test
    fun rejectsDuplicateEntryNames() {
        val output = ByteArrayOutputStream()

        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("theme.xml"))
            zip.write("<first/>".toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("theme.xml"))
            zip.write("<second/>".toByteArray())
            zip.closeEntry()
        }

        val result = XmlThemeBundleScanner.scan(
            output.toByteArray().inputStream(),
        )

        assertEquals(
            XmlThemeBundleScanner.ScanResult.Failure(
                XmlThemeBundleScanner.Reason.INVALID_PATH,
            ),
            result,
        )
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()

        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }

        return output.toByteArray()
    }
}
