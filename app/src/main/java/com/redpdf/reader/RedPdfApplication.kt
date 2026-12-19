package com.redpdf.reader

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class RedPdfApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
    }
}
