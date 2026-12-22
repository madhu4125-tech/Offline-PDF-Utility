package com.pdfutility.app.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.InputStream

object PdfHelper {

    fun getFileName(contentResolver: ContentResolver, uri: Uri): String {
        var name = "Document.pdf"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(nameIndex) ?: name
            }
        }
        return name
    }

    fun getPageCount(contentResolver: ContentResolver, uri: Uri): Int {
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    doc.numberOfPages
                }
            } ?: 0
        } catch (e: InvalidPasswordException) {
            -1 // Indicates password-protected PDF
        } catch (e: Exception) {
            0
        }
    }

    fun mergePdfs(
        contentResolver: ContentResolver,
        inputUris: List<Uri>,
        outputUri: Uri
    ) {
        val merger = PDFMergerUtility()
        val openedStreams = mutableListOf<InputStream>()
        try {
            for (uri in inputUris) {
                val stream = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Could not open one of the selected PDFs.")
                openedStreams.add(stream)
                merger.addSource(stream)
            }
            contentResolver.openOutputStream(outputUri)?.use { out ->
                merger.destinationStream = out
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            } ?: throw IllegalStateException("Could not create output file.")
        } finally {
            openedStreams.forEach { runCatching { it.close() } }
        }
    }

    fun parsePageRanges(input: String, maxPages: Int): Result<List<Int>> {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter at least one page number or range (e.g. 1-3, 5)."))
        }
        val pages = mutableListOf<Int>()
        val parts = trimmed.split(",")
        for (rawPart in parts) {
            val part = rawPart.trim()
            if (part.isEmpty()) continue
            if (part.contains("-")) {
                val bounds = part.split("-")
                if (bounds.size != 2) {
                    return Result.failure(IllegalArgumentException("Invalid range format: '$part'"))
                }
                val start = bounds[0].trim().toIntOrNull()
                val end = bounds[1].trim().toIntOrNull()
                if (start == null || end == null || start < 1 || end > maxPages || start > end) {
                    return Result.failure(IllegalArgumentException("Range '$part' is out of bounds (1-$maxPages)."))
                }
                for (p in start..end) pages.add(p)
            } else {
                val page = part.toIntOrNull()
                if (page == null || page < 1 || page > maxPages) {
                    return Result.failure(IllegalArgumentException("Page '$part' is out of bounds (1-$maxPages)."))
                }
                pages.add(page)
            }
        }
        if (pages.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid pages found."))
        }
        return Result.success(pages)
    }

    fun splitPdf(
        contentResolver: ContentResolver,
        inputUri: Uri,
        pagesOneBased: List<Int>,
        outputUri: Uri
    ) {
        contentResolver.openInputStream(inputUri)?.use { input ->
            PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { sourceDoc ->
                PDDocument().use { targetDoc ->
                    for (pageNum in pagesOneBased) {
                        val pageIndex = pageNum - 1
                        if (pageIndex in 0 until sourceDoc.numberOfPages) {
                            targetDoc.importPage(sourceDoc.getPage(pageIndex))
                        }
                    }
                    contentResolver.openOutputStream(outputUri)?.use { out ->
                        targetDoc.save(out)
                    } ?: throw IllegalStateException("Could not create output file.")
                }
            }
        } ?: throw IllegalStateException("Could not open source PDF.")
    }

    fun unlockPdf(
        contentResolver: ContentResolver,
        inputUri: Uri,
        password: String,
        outputUri: Uri
    ) {
        contentResolver.openInputStream(inputUri)?.use { input ->
            PDDocument.load(input, password, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                contentResolver.openOutputStream(outputUri)?.use { out ->
                    doc.save(out)
                } ?: throw IllegalStateException("Could not create output file.")
            }
        } ?: throw IllegalStateException("Could not open source PDF.")
    }

    fun lockPdf(
        contentResolver: ContentResolver,
        inputUri: Uri,
        password: String,
        outputUri: Uri
    ) {
        if (password.isBlank()) {
            throw IllegalArgumentException("Password cannot be empty.")
        }
        contentResolver.openInputStream(inputUri)?.use { input ->
            PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                val accessPermission = AccessPermission()
                val policy = StandardProtectionPolicy(password, password, accessPermission).apply {
                    encryptionKeyLength = 128
                }
                doc.protect(policy)
                contentResolver.openOutputStream(outputUri)?.use { out ->
                    doc.save(out)
                } ?: throw IllegalStateException("Could not create output file.")
            }
        } ?: throw IllegalStateException("Could not open source PDF.")
    }
}
