package com.pdfutility.app.ui

import android.net.Uri
import com.pdfutility.app.data.PdfFileItem

enum class PdfTab(val title: String) {
    MERGE("Merge"),
    SPLIT("Split"),
    SECURITY("Protect")
}

enum class SecurityMode(val title: String) {
    UNLOCK("Unlock PDF"),
    LOCK("Lock PDF")
}

data class PdfUiState(
    val activeTab: PdfTab = PdfTab.MERGE,

    // Merge tab
    val mergeFiles: List<PdfFileItem> = emptyList(),

    // Split tab
    val splitFile: PdfFileItem? = null,
    val pageRangeInput: String = "",
    val rangeError: String? = null,

    // Security tab
    val securityFile: PdfFileItem? = null,
    val securityMode: SecurityMode = SecurityMode.UNLOCK,
    val passwordInput: String = "",

    // Shared status
    val isProcessing: Boolean = false,
    val errorMessage: String? = null,
    val lastSavedUri: Uri? = null,
    val lastSavedFileName: String? = null
)
