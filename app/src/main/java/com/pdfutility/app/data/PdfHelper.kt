package com.pdfutility.app.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.font.encoding.WinAnsiEncoding
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object PdfHelper {

    private const val TEMP_ROOT_NAME = "pdf_scratch"
    private const val MAX_IMAGE_DIM = 2000

    /**
     * Deletes any orphaned PDFBox temporary scratch files left inside [cacheDir].
     */
    fun cleanupTempRoot(cacheDir: File) {
        val root = File(cacheDir, TEMP_ROOT_NAME)
        if (root.exists()) {
            runCatching { root.deleteRecursively() }
        }
        // Clean legacy pdfbox*.tmp files if any were written directly to cacheDir.
        cacheDir.listFiles { file ->
            file.isFile && file.name.startsWith("PDFBox") && file.name.endsWith(".tmp")
        }?.forEach { runCatching { it.delete() } }
    }

    /**
     * Allocates an isolated temporary directory for a single PDFBox operation and wipes it
     * unconditionally in a finally block so decrypted/scratch PDF bytes never linger on disk.
     */
    private inline fun <T> withTempMemory(cacheDir: File, block: (MemoryUsageSetting) -> T): T {
        val opDir = File(File(cacheDir, TEMP_ROOT_NAME), "op_${UUID.randomUUID()}")
        opDir.mkdirs()
        val memSetting = MemoryUsageSetting.setupTempFileOnly().setTempDir(opDir)
        return try {
            block(memSetting)
        } finally {
            runCatching { opDir.deleteRecursively() }
        }
    }

    fun getFileName(contentResolver: ContentResolver, uri: Uri): String {
        var name = "Document.pdf"
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex) ?: name
                }
            }
        }
        return sanitizeFileName(name)
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace(Regex("[\\r\\n\\t/\\\\:*?\"<>|]+"), "_")
            .trim()
        return cleaned.ifEmpty { "Document.pdf" }
    }

    fun isImageUri(contentResolver: ContentResolver, uri: Uri): Boolean {
        val mime = contentResolver.getType(uri)?.lowercase() ?: ""
        if (mime.startsWith("image/")) return true
        val name = getFileName(contentResolver, uri).lowercase()
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp")
    }

    fun getPageCount(contentResolver: ContentResolver, cacheDir: File, uri: Uri): Int {
        return try {
            withTempMemory(cacheDir) { mem ->
                contentResolver.openInputStream(uri)?.use { input ->
                    PDDocument.load(input, mem).use { doc ->
                        doc.numberOfPages
                    }
                } ?: 0
            }
        } catch (e: InvalidPasswordException) {
            -1
        } catch (e: Exception) {
            0
        }
    }

    /**
     * Parses a 1-based page selection like "1-3, 5, 8-10" into a deduplicated, ordered
     * list of 0-based page indices. Throws [IllegalArgumentException] on invalid syntax or bounds.
     */
    fun parsePageSelection(spec: String, totalPages: Int): List<Int> {
        if (totalPages <= 0) throw IllegalArgumentException("This PDF has no pages.")
        val cleaned = spec.trim()
        if (cleaned.isEmpty()) throw IllegalArgumentException("Enter page numbers or ranges (e.g., 1-3, 5).")

        val result = mutableListOf<Int>()
        val seen = mutableSetOf<Int>()
        val tokens = cleaned.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) throw IllegalArgumentException("Enter page numbers or ranges (e.g., 1-3, 5).")

        for (token in tokens) {
            if (token.contains("-")) {
                val parts = token.split("-").map { it.trim() }
                if (parts.size != 2) throw IllegalArgumentException("Invalid range: \"$token\"")
                val start = parts[0].toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid page number in \"$token\"")
                val end = parts[1].toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid page number in \"$token\"")
                if (start < 1 || end < 1 || start > totalPages || end > totalPages) {
                    throw IllegalArgumentException("Pages in \"$token\" must be between 1 and $totalPages.")
                }
                val range = if (start <= end) start..end else start downTo end
                for (p in range) {
                    val idx = p - 1
                    if (seen.add(idx)) result.add(idx)
                }
            } else {
                val page = token.toIntOrNull()
                    ?: throw IllegalArgumentException("Invalid page number: \"$token\"")
                if (page < 1 || page > totalPages) {
                    throw IllegalArgumentException("Page $page is out of range (1–$totalPages).")
                }
                val idx = page - 1
                if (seen.add(idx)) result.add(idx)
            }
        }
        if (result.isEmpty()) throw IllegalArgumentException("No valid pages selected.")
        return result
    }

    /**
     * Parses comma-separated range groups like "1-2, 3-5, 6" into separate output PDF specs.
     * Each entry is Pair(labelSuffix, zeroBasedIndices).
     */
    fun parseRangeGroups(spec: String, totalPages: Int): List<Pair<String, List<Int>>> {
        if (totalPages <= 0) throw IllegalArgumentException("This PDF has no pages.")
        val tokens = spec.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) throw IllegalArgumentException("Enter range groups (e.g., 1-2, 3-5, 6).")

        val groups = mutableListOf<Pair<String, List<Int>>>()
        for (token in tokens) {
            val indices = parsePageSelection(token, totalPages)
            val label = token.replace(Regex("[^0-9\\-]"), "")
            groups.add(label to indices)
        }
        return groups
    }

    /**
     * Splits a PDF into contiguous chunks of [chunkSize] pages.
     */
    fun buildChunkGroups(chunkSize: Int, totalPages: Int): List<Pair<String, List<Int>>> {
        if (totalPages <= 0) throw IllegalArgumentException("This PDF has no pages.")
        if (chunkSize < 1) throw IllegalArgumentException("Pages per file must be at least 1.")

        val groups = mutableListOf<Pair<String, List<Int>>>()
        var start = 0
        while (start < totalPages) {
            val end = min(start + chunkSize, totalPages)
            val indices = (start until end).toList()
            val label = if (indices.size == 1) "${start + 1}" else "${start + 1}-$end"
            groups.add(label to indices)
            start = end
        }
        return groups
    }

    /**
     * Merges a mixed list of PDFs and Images. Images are automatically scaled and
     * centered onto clean A4 pages before merging.
     */
    fun mergeMixedFiles(
        contentResolver: ContentResolver,
        cacheDir: File,
        items: List<PdfFileItem>,
        outputUri: Uri
    ) {
        withTempMemory(cacheDir) { mem ->
            val merger = PDFMergerUtility()
            val openedStreams = mutableListOf<InputStream>()
            try {
                for (item in items) {
                    if (item.isImage) {
                        val imagePdfBytes = convertImageToA4PdfBytes(contentResolver, item.uri)
                        val stream = ByteArrayInputStream(imagePdfBytes)
                        openedStreams.add(stream)
                        merger.addSource(stream)
                    } else {
                        val stream = contentResolver.openInputStream(item.uri)
                            ?: throw IllegalStateException("Could not open ${item.name}")
                        openedStreams.add(stream)
                        merger.addSource(stream)
                    }
                }
                contentResolver.openOutputStream(outputUri)?.use { out ->
                    merger.destinationStream = out
                    merger.mergeDocuments(mem)
                } ?: throw IllegalStateException("Could not create output file.")
            } finally {
                openedStreams.forEach { runCatching { it.close() } }
            }
        }
    }

    private fun decodeSampledBitmap(contentResolver: ContentResolver, imageUri: Uri, maxDim: Int): Bitmap {
        // First pass: decode bounds only to prevent OutOfMemoryError on huge images.
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(imageUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, boundsOpts)
        } ?: throw IllegalStateException("Could not open image.")

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            throw IllegalStateException("Unsupported or corrupted image file.")
        }

        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDim * 2 || boundsOpts.outHeight / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val rawBitmap = contentResolver.openInputStream(imageUri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: throw IllegalStateException("Could not decode image.")

        return if (rawBitmap.width > maxDim || rawBitmap.height > maxDim) {
            val ratio = min(maxDim.toFloat() / rawBitmap.width, maxDim.toFloat() / rawBitmap.height)
            Bitmap.createScaledBitmap(
                rawBitmap,
                (rawBitmap.width * ratio).toInt().coerceAtLeast(1),
                (rawBitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            ).also { rawBitmap.recycle() }
        } else {
            rawBitmap
        }
    }

    private fun convertImageToA4PdfBytes(contentResolver: ContentResolver, imageUri: Uri): ByteArray {
        val scaledBitmap = decodeSampledBitmap(contentResolver, imageUri, MAX_IMAGE_DIM)
        val out = ByteArrayOutputStream()
        try {
            PDDocument().use { doc ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)

                val margin = 24f
                val maxW = PDRectangle.A4.width - (margin * 2)
                val maxH = PDRectangle.A4.height - (margin * 2)
                val scale = min(maxW / scaledBitmap.width.toFloat(), maxH / scaledBitmap.height.toFloat())
                val drawW = scaledBitmap.width * scale
                val drawH = scaledBitmap.height * scale
                val x = (PDRectangle.A4.width - drawW) / 2f
                val y = (PDRectangle.A4.height - drawH) / 2f

                val pdImage = JPEGFactory.createFromImage(doc, scaledBitmap, 0.85f)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(pdImage, x, y, drawW, drawH)
                }
                doc.save(out)
            }
        } finally {
            scaledBitmap.recycle()
        }
        return out.toByteArray()
    }

    /**
     * Renders lightweight page thumbnails sequentially using Android's native PdfRenderer.
     */
    fun renderThumbnails(contentResolver: ContentResolver, uri: Uri): List<PageThumbnailItem> {
        val results = mutableListOf<PageThumbnailItem>()
        contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val safeW = page.width.coerceAtLeast(1)
                        val safeH = page.height.coerceAtLeast(1)
                        val targetWidth = 260
                        val targetHeight = ((safeH.toFloat() / safeW.toFloat()) * targetWidth)
                            .toInt()
                            .coerceIn(120, 420)
                        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        results.add(PageThumbnailItem(originalIndex = i, bitmap = bitmap, rotationDelta = 0))
                    }
                }
            }
        } ?: throw IllegalStateException("Could not open PDF for preview.")
        return results
    }

    /**
     * Exports a PDF using the user's organized page order, deletions, and 90-degree rotations.
     */
    fun saveOrganizedPdf(
        contentResolver: ContentResolver,
        cacheDir: File,
        inputUri: Uri,
        pages: List<PageThumbnailItem>,
        outputUri: Uri
    ) {
        if (pages.isEmpty()) throw IllegalArgumentException("At least one page must remain.")
        withTempMemory(cacheDir) { mem ->
            contentResolver.openInputStream(inputUri)?.use { input ->
                PDDocument.load(input, mem).use { sourceDoc ->
                    PDDocument().use { targetDoc ->
                        for (item in pages) {
                            if (item.originalIndex in 0 until sourceDoc.numberOfPages) {
                                val imported = targetDoc.importPage(sourceDoc.getPage(item.originalIndex))
                                if (item.rotationDelta != 0) {
                                    val newRotation = ((imported.rotation + item.rotationDelta) % 360 + 360) % 360
                                    imported.rotation = newRotation
                                }
                            }
                        }
                        contentResolver.openOutputStream(outputUri)?.use { out ->
                            targetDoc.save(out)
                        } ?: throw IllegalStateException("Could not create output file.")
                    }
                }
            } ?: throw IllegalStateException("Could not open source PDF.")
        }
    }

    /**
     * Extracts selected 0-based page indices into a single new PDF.
     */
    fun splitPdfToSingle(
        contentResolver: ContentResolver,
        cacheDir: File,
        inputUri: Uri,
        pageIndices: List<Int>,
        outputUri: Uri
    ) {
        if (pageIndices.isEmpty()) throw IllegalArgumentException("Select at least one page.")
        withTempMemory(cacheDir) { mem ->
            contentResolver.openInputStream(inputUri)?.use { input ->
                PDDocument.load(input, mem).use { sourceDoc ->
                    PDDocument().use { targetDoc ->
                        for (idx in pageIndices) {
                            if (idx in 0 until sourceDoc.numberOfPages) {
                                targetDoc.importPage(sourceDoc.getPage(idx))
                            }
                        }
                        if (targetDoc.numberOfPages == 0) {
                            throw IllegalArgumentException("No matching pages found in this PDF.")
                        }
                        contentResolver.openOutputStream(outputUri)?.use { out ->
                            targetDoc.save(out)
                        } ?: throw IllegalStateException("Could not create output file.")
                    }
                }
            } ?: throw IllegalStateException("Could not open source PDF.")
        }
    }

    /**
     * Splits a PDF into multiple separate PDF files bundled inside a single ZIP archive.
     */
    fun splitPdfToZip(
        contentResolver: ContentResolver,
        cacheDir: File,
        inputUri: Uri,
        baseName: String,
        groups: List<Pair<String, List<Int>>>,
        outputUri: Uri
    ) {
        if (groups.isEmpty()) throw IllegalArgumentException("No split groups specified.")
        val cleanBase = sanitizeFileName(baseName.removeSuffix(".pdf").removeSuffix(".PDF"))
            .ifEmpty { "Split" }

        withTempMemory(cacheDir) { mem ->
            contentResolver.openInputStream(inputUri)?.use { input ->
                PDDocument.load(input, mem).use { sourceDoc ->
                    contentResolver.openOutputStream(outputUri)?.use { rawOut ->
                        ZipOutputStream(rawOut).use { zip ->
                            groups.forEachIndexed { i, (label, indices) ->
                                PDDocument().use { partDoc ->
                                    for (idx in indices) {
                                        if (idx in 0 until sourceDoc.numberOfPages) {
                                            partDoc.importPage(sourceDoc.getPage(idx))
                                        }
                                    }
                                    if (partDoc.numberOfPages > 0) {
                                        val entryName = "${cleanBase}_part${String.format(java.util.Locale.US, "%02d", i + 1)}_p${label}.pdf"
                                        zip.putNextEntry(ZipEntry(entryName))
                                        partDoc.save(zip)
                                        zip.closeEntry()
                                    }
                                }
                            }
                        }
                    } ?: throw IllegalStateException("Could not create output ZIP file.")
                }
            } ?: throw IllegalStateException("Could not open source PDF.")
        }
    }

    /**
     * Extracts text offline using PDFBox's bundled PDFTextStripper.
     * When [rangeSpec] is blank, extracts all pages.
     */
    fun extractText(
        contentResolver: ContentResolver,
        cacheDir: File,
        inputUri: Uri,
        rangeSpec: String,
        includePageHeaders: Boolean
    ): ExtractedTextResult {
        return withTempMemory(cacheDir) { mem ->
            contentResolver.openInputStream(inputUri)?.use { input ->
                PDDocument.load(input, mem).use { doc ->
                    val totalPages = doc.numberOfPages
                    if (totalPages == 0) {
                        return@use ExtractedTextResult("", 0, 0, 0, 0)
                    }

                    val targetIndices = if (rangeSpec.isBlank()) {
                        (0 until totalPages).toList()
                    } else {
                        parsePageSelection(rangeSpec, totalPages)
                    }

                    val stripper = PDFTextStripper().apply {
                        sortByPosition = true
                    }

                    val builder = StringBuilder()
                    for ((pos, idx) in targetIndices.withIndex()) {
                        val pageNumber = idx + 1
                        stripper.startPage = pageNumber
                        stripper.endPage = pageNumber
                        val pageText = stripper.getText(doc).trim()

                        if (includePageHeaders && targetIndices.size > 1) {
                            if (pos > 0) builder.append("\n\n")
                            builder.append("--- Page ").append(pageNumber).append(" ---\n")
                        } else if (pos > 0 && pageText.isNotEmpty()) {
                            builder.append("\n\n")
                        }

                        if (pageText.isNotEmpty()) {
                            builder.append(pageText)
                        }
                    }

                    val finalText = builder.toString().trim()
                    val words = if (finalText.isEmpty()) 0 else finalText.split(Regex("\\s+")).size
                    ExtractedTextResult(
                        text = finalText,
                        pagesProcessed = targetIndices.size,
                        totalPages = totalPages,
                        wordCount = words,
                        charCount = finalText.length
                    )
                }
            } ?: throw IllegalStateException("Could not open source PDF.")
        }
    }

    fun saveTextFile(contentResolver: ContentResolver, outputUri: Uri, text: String) {
        contentResolver.openOutputStream(outputUri)?.use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Could not create output text file.")
    }

    /**
     * Stamps a light diagonal watermark text across every page of the PDF.
     */
    fun addDiagonalWatermark(
        contentResolver: ContentResolver,
        cacheDir: File,
        inputUri: Uri,
        watermarkText: String,
        outputUri: Uri
    ) {
        val rawText = watermarkText.replace(Regex("[\\r\\n\\t]+"), " ").trim()
        if (rawText.isEmpty()) throw IllegalArgumentException("Watermark text cannot be empty.")

        // PDType1Font.HELVETICA_BOLD supports WinAnsiEncoding only; filter unsupported glyphs safely.
        val cleanText = buildString {
            for (ch in rawText) {
                if (WinAnsiEncoding.INSTANCE.contains(ch.code)) {
                    append(ch)
                }
            }
        }.trim()
        if (cleanText.isEmpty()) {
            throw IllegalArgumentException("Watermark text contains unsupported characters. Use standard letters, numbers, or punctuation.")
        }

        withTempMemory(cacheDir) { mem ->
            contentResolver.openInputStream(inputUri)?.use { input ->
                PDDocument.load(input, mem).use { doc ->
                    val font = PDType1Font.HELVETICA_BOLD
                    for (page in doc.pages) {
                        val box = page.mediaBox
                        val pageWidth = box.width
                        val pageHeight = box.height
                        val fontSize = (pageWidth / (cleanText.length.coerceAtLeast(10) * 0.65f)).coerceIn(22f, 52f)
                        val textWidth = font.getStringWidth(cleanText) / 1000f * fontSize

                        val gs = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = 0.25f
                        }

                        PDPageContentStream(
                            doc,
                            page,
                            PDPageContentStream.AppendMode.APPEND,
                            true,
                            true
                        ).use { cs ->
                            cs.setGraphicsStateParameters(gs)
                            cs.setNonStrokingColor(100 / 255f, 116 / 255f, 139 / 255f) // Slate gray
                            cs.beginText()
                            cs.setFont(font, fontSize)
                            val centerX = pageWidth / 2f
                            val centerY = pageHeight / 2f
                            val angleRad = Math.toRadians(45.0)
                            val offsetX = (textWidth / 2f) * cos(angleRad).toFloat()
                            val offsetY = (textWidth / 2f) * sin(angleRad).toFloat()
                            cs.setTextMatrix(Matrix.getRotateInstance(angleRad, centerX - offsetX, centerY - offsetY))
                            cs.showText(cleanText)
                            cs.endText()
                        }
                    }
                    contentResolver.openOutputStream(outputUri)?.use { out ->
                        doc.save(out)
                    } ?: throw IllegalStateException("Could not create output file.")
                }
            } ?: throw IllegalStateException("Could not open source PDF.")
        }
    }

    /**
     * Compresses a PDF by re-rendering pages at a lower DPI and JPEG quality.
     */
    fun compressPdf(
        contentResolver: ContentResolver,
        inputUri: Uri,
        level: CompressionLevel,
        outputUri: Uri
    ) {
        contentResolver.openFileDescriptor(inputUri, "r")?.use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                PDDocument().use { targetDoc ->
                    val scaleFactor = level.scaleDpi / 72f
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val bmpW = (page.width * scaleFactor).toInt().coerceAtLeast(100)
                            val bmpH = (page.height * scaleFactor).toInt().coerceAtLeast(100)
                            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            try {
                                val canvas = Canvas(bitmap)
                                canvas.drawColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                                val pdPage = PDPage(PDRectangle(page.width.toFloat(), page.height.toFloat()))
                                targetDoc.addPage(pdPage)
                                val pdImage = JPEGFactory.createFromImage(targetDoc, bitmap, level.jpegQuality)
                                PDPageContentStream(targetDoc, pdPage).use { cs ->
                                    cs.drawImage(pdImage, 0f, 0f, page.width.toFloat(), page.height.toFloat())
                                }
                            } finally {
                                bitmap.recycle()
                            }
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
        cacheDir: File,
        inputUri: Uri,
        password: String,
        outputUri: Uri
    ) {
        withTempMemory(cacheDir) { mem ->
            contentResolver.openInputStream(inputUri)?.use { input ->
                PDDocument.load(input, password, mem).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    contentResolver.openOutputStream(outputUri)?.use { out ->
                        doc.save(out)
                    } ?: throw IllegalStateException("Could not create output file.")
                }
            } ?: throw IllegalStateException("Could not open source PDF.")
        }
    }

    fun lockPdf(
        contentResolver: ContentResolver,
        cacheDir: File,
        inputUri: Uri,
        password: String,
        outputUri: Uri
    ) {
        if (password.isBlank()) {
            throw IllegalArgumentException("Password cannot be empty.")
        }
        withTempMemory(cacheDir) { mem ->
            contentResolver.openInputStream(inputUri)?.use { input ->
                PDDocument.load(input, mem).use { doc ->
                    val accessPermission = AccessPermission()
                    val policy = StandardProtectionPolicy(password, password, accessPermission).apply {
                        encryptionKeyLength = 256
                        isPreferAES = true
                    }
                    doc.protect(policy)
                    contentResolver.openOutputStream(outputUri)?.use { out ->
                        doc.save(out)
                    } ?: throw IllegalStateException("Could not create output file.")
                }
            } ?: throw IllegalStateException("Could not open source PDF.")
        }
    }
}
