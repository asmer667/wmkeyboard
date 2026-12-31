
package com.wasimaster.wmkeyboard.ime.theme

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Safely reads an XML theme archive without extracting files to disk.
 */
object XmlThemeBundleScanner {

    private const val MAX_ENTRIES = 512
    private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 32L * 1024 * 1024
    private const val BUFFER_SIZE = 8192

    data class Bundle(
        val files: Map<String, ByteArray>,
        val xmlFiles: List<String>,
    )

    sealed interface ScanResult {
        data class Success(val bundle: Bundle) : ScanResult
        data class Failure(val reason: Reason) : ScanResult
    }

    enum class Reason {
        INVALID_ARCHIVE,
        TOO_MANY_ENTRIES,
        ENTRY_TOO_LARGE,
        ARCHIVE_TOO_LARGE,
        INVALID_PATH,
        EMPTY_ARCHIVE,
        NO_XML_FILES,
    }

    fun scan(input: InputStream): ScanResult {
        return try {
            readArchive(input)
        } catch (_: Exception) {
            ScanResult.Failure(Reason.INVALID_ARCHIVE)
        }
    }

    private fun readArchive(input: InputStream): ScanResult {
        val files = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        var entryCount = 0

        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break

                if (entry.isDirectory) {
                    zip.closeEntry()
                    continue
                }

                entryCount++
                if (entryCount > MAX_ENTRIES) {
                    return ScanResult.Failure(Reason.TOO_MANY_ENTRIES)
                }

                val path = normalizePath(entry.name)
                    ?: return ScanResult.Failure(Reason.INVALID_PATH)

                if (path in files) {
                    return ScanResult.Failure(Reason.INVALID_PATH)
                }

                val output = ByteArrayOutputStream()
                val buffer = ByteArray(BUFFER_SIZE)
                var entryBytes = 0

                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break

                    entryBytes += count
                    totalBytes += count

                    if (entryBytes > MAX_ENTRY_BYTES) {
                        return ScanResult.Failure(Reason.ENTRY_TOO_LARGE)
                    }

                    if (totalBytes > MAX_TOTAL_BYTES) {
                        return ScanResult.Failure(Reason.ARCHIVE_TOO_LARGE)
                    }

                    output.write(buffer, 0, count)
                }

                files[path] = output.toByteArray()
                zip.closeEntry()
            }
        }

        if (files.isEmpty()) {
            return ScanResult.Failure(Reason.EMPTY_ARCHIVE)
        }

        val xmlFiles = files.keys
            .filter { it.endsWith(".xml", ignoreCase = true) }
            .sorted()

        if (xmlFiles.isEmpty()) {
            return ScanResult.Failure(Reason.NO_XML_FILES)
        }

        return ScanResult.Success(
            Bundle(
                files = files.toMap(),
                xmlFiles = xmlFiles,
            ),
        )
    }

    private fun normalizePath(raw: String): String? {
        if (raw.isBlank() || raw.startsWith("/") || '\\' in raw) {
            return null
        }

        val segments = raw.split('/')

        if (segments.any {
                it.isBlank() || it == "." || it == ".."
            }
        ) {
            return null
        }

        if (segments.first().contains(':')) {
            return null
        }

        return segments.joinToString("/")
    }
}
