package com.pdfutility.app

import android.app.Application
import com.pdfutility.app.data.PdfHelper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class PdfApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Sweep any orphaned scratch files left behind if the app was killed mid-operation.
        PdfHelper.cleanupTempRoot(cacheDir)
        PDFBoxResourceLoader.init(applicationContext)
    }
}
