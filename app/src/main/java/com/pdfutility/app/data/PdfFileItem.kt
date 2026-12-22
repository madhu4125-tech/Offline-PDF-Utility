package com.pdfutility.app.data

import android.graphics.Bitmap
import android.net.Uri

data class PdfFileItem(
    val uri: Uri,
    val name: String,
    val pageCount: Int = 0,
    val isImage: Boolean = false
)

data class PageThumbnailItem(
    val originalIndex: Int,
    val bitmap: Bitmap,
    val rotationDelta: Int = 0
)

enum class CompressionLevel(
    val title: String,
    val subtitle: String,
    val scaleDpi: Float,
    val jpegQuality: Float
) {
    BALANCED("Balanced", "Good for invoices & forms (120 DPI)", 120f, 0.70f),
    SMALLEST("Smallest", "Best for strict portal limits (90 DPI)", 90f, 0.48f)
}
