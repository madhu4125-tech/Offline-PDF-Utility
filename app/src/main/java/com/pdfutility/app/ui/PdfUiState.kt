package com.pdfutility.app.ui

import android.net.Uri
import com.pdfutility.app.data.CompressionLevel
import com.pdfutility.app.data.ExtractedTextResult
import com.pdfutility.app.data.PageThumbnailItem
import com.pdfutility.app.data.PdfFileItem
import com.pdfutility.app.data.SplitOutputMode
import com.pdfutility.app.data.SplitZipStrategy

enum class PdfTab(val title: String) {
    MERGE("Merge"),
    ORGANIZE("Organize"),
    TOOLS("Tools"),
    SECURITY("Protect")
}

enum class OrganizeMode(val title: String) {
    GRID("Visual Grid"),
    SPLIT("Split Pages")
}

enum class ToolMode(val title: String) {
    WATERMARK("Watermark"),
    COMPRESS("Compress"),
    EXTRACT_TEXT("Text")
}

enum class SecurityMode(val title: String) {
    UNLOCK("Unlock PDF"),
    LOCK("Lock PDF")
}

data class PdfUiState(
    val activeTab: PdfTab = PdfTab.MERGE,

    // Merge tab (PDFs + Images)
    val mergeFiles: List<PdfFileItem> = emptyList(),

    // Organize tab (Visual Page Grid + Split Pages)
    val organizeMode: OrganizeMode = OrganizeMode.GRID,
    val organizeFile: PdfFileItem? = null,
    val organizePages: List<PageThumbnailItem> = emptyList(),
    val splitOutputMode: SplitOutputMode = SplitOutputMode.SINGLE_PDF,
    val splitZipStrategy: SplitZipStrategy = SplitZipStrategy.EVERY_N_PAGES,
    val splitRangeInput: String = "",
    val splitChunkSizeInput: String = "1",

    // Tools tab (Watermark, Compress, Extract Text)
    val toolMode: ToolMode = ToolMode.WATERMARK,
    val toolFile: PdfFileItem? = null,
    val watermarkText: String = "FOR KYC ONLY",
    val compressionLevel: CompressionLevel = CompressionLevel.BALANCED,
    val extractRangeInput: String = "",
    val extractIncludeHeaders: Boolean = true,
    val extractedTextResult: ExtractedTextResult? = null,

    // Security tab
    val securityFile: PdfFileItem? = null,
    val securityMode: SecurityMode = SecurityMode.UNLOCK,
    val passwordInput: String = "",

    // Shared status
    val isProcessing: Boolean = false,
    val processingLabel: String = "Processing PDF...",
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val lastSavedUri: Uri? = null,
    val lastSavedFileName: String? = null,
    val lastSavedMimeType: String = "application/pdf",
    val lastSavedTitle: String = "PDF Saved"
)
