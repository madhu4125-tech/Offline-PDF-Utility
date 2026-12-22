package com.pdfutility.app.ui

import android.net.Uri
import com.pdfutility.app.data.CompressionLevel
import com.pdfutility.app.data.PageThumbnailItem
import com.pdfutility.app.data.PdfFileItem

enum class PdfTab(val title: String) {
    MERGE("Merge"),
    ORGANIZE("Organize"),
    TOOLS("Tools"),
    SECURITY("Protect")
}

enum class ToolMode(val title: String) {
    WATERMARK("Watermark"),
    COMPRESS("Compress")
}

enum class SecurityMode(val title: String) {
    UNLOCK("Unlock PDF"),
    LOCK("Lock PDF")
}

data class PdfUiState(
    val activeTab: PdfTab = PdfTab.MERGE,

    // Merge tab (PDFs + Images)
    val mergeFiles: List<PdfFileItem> = emptyList(),

    // Organize tab (Visual Page Grid: reorder, rotate, delete)
    val organizeFile: PdfFileItem? = null,
    val organizePages: List<PageThumbnailItem> = emptyList(),

    // Tools tab (Watermark & Compress)
    val toolMode: ToolMode = ToolMode.WATERMARK,
    val toolFile: PdfFileItem? = null,
    val watermarkText: String = "FOR KYC ONLY",
    val compressionLevel: CompressionLevel = CompressionLevel.BALANCED,

    // Security tab
    val securityFile: PdfFileItem? = null,
    val securityMode: SecurityMode = SecurityMode.UNLOCK,
    val passwordInput: String = "",

    // Shared status
    val isProcessing: Boolean = false,
    val processingLabel: String = "Processing PDF...",
    val errorMessage: String? = null,
    val lastSavedUri: Uri? = null,
    val lastSavedFileName: String? = null
)
