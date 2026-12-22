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
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlin.math.min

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

    fun isImageUri(contentResolver: ContentResolver, uri: Uri): Boolean {
        val mime = contentResolver.getType(uri)?.lowercase() ?: ""
        if (mime.startsWith("image/")) return true
        val name = getFileName(contentResolver, uri).lowercase()
        return name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp")
    }

    fun getPageCount(contentResolver: ContentResolver, uri: Uri): Int {
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    doc.numberOfPages
                }
            } ?: 0
        } catch (e: InvalidPasswordException) {
            -1
        } catch (e: Exception) {
            0
        }
    }

    /**
     * Merges a mixed list of PDFs and Images. Images are automatically scaled and
     * centered onto clean A4 pages before merging.
     */
    fun mergeMixedFiles(
        contentResolver: ContentResolver,
        items: List<PdfFileItem>,
        outputUri: Uri
    ) {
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
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            } ?: throw IllegalStateException("Could not create output file.")
        } finally {
            openedStreams.forEach { runCatching { it.close() } }
        }
    }

    private fun convertImageToA4PdfBytes(contentResolver: ContentResolver, imageUri: Uri): ByteArray {
        val rawBitmap = contentResolver.openInputStream(imageUri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: throw IllegalStateException("Could not decode image.")

        // Downscale very large camera photos so A4 PDF stays crisp & lightweight
        val maxDim = 2000
        val scaledBitmap = if (rawBitmap.width > maxDim || rawBitmap.height > maxDim) {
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
                        val targetWidth = 260
                        val targetHeight = ((page.height.toFloat() / page.width.toFloat()) * targetWidth)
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
        inputUri: Uri,
        pages: List<PageThumbnailItem>,
        outputUri: Uri
    ) {
        if (pages.isEmpty()) throw IllegalArgumentException("At least one page must remain.")
        contentResolver.openInputStream(inputUri)?.use { input ->
            PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { sourceDoc ->
                PDDocument().use { targetDoc ->
                    for (item in pages) {
                        if (item.originalIndex in 0 until sourceDoc.numberOfPages) {
                            val imported = targetDoc.importPage(sourceDoc.getPage(item.originalIndex))
                            if (item.rotationDelta != 0) {
                                val newRotation = (imported.rotation + item.rotationDelta) % 360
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

    /**
     * Stamps a light diagonal watermark text across every page of the PDF.
     */
    fun addDiagonalWatermark(
        contentResolver: ContentResolver,
        inputUri: Uri,
        watermarkText: String,
        outputUri: Uri
    ) {
        val cleanText = watermarkText.trim()
        if (cleanText.isEmpty()) throw IllegalArgumentException("Watermark text cannot be empty.")

        contentResolver.openInputStream(inputUri)?.use { input ->
            PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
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
                        cs.setNonStrokingColor(100, 116, 139) // Slate gray
                        cs.beginText()
                        cs.setFont(font, fontSize)
                        val centerX = pageWidth / 2f
                        val centerY = pageHeight / 2f
                        val angleRad = Math.toRadians(45.0)
                        val offsetX = (textWidth / 2f) * kotlin.math.cos(angleRad).toFloat()
                        val offsetY = (textWidth / 2f) * kotlin.math.sin(angleRad).toFloat()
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
