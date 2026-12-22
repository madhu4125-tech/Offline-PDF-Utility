package com.pdfutility.app.data

import android.net.Uri

data class PdfFileItem(
    val uri: Uri,
    val name: String,
    val pageCount: Int = 0
)
