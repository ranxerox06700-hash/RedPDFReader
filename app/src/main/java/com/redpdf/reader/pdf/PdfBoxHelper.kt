package com.redpdf.reader.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object PdfBoxHelper {

    suspend fun extractText(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            PDDocument.load(input).use { doc ->
                PDFTextStripper().getText(doc).trim()
            }
        } ?: ""
    }

    suspend fun mergePdfs(
        context: Context,
        uris: List<Uri>,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = PDDocument()
            try {
                for (uri in uris) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        PDDocument.load(input).use { source ->
                            for (page in source.pages) {
                                target.importPage(page)
                            }
                        }
                    }
                }
                outputFile.parentFile?.mkdirs()
                target.save(outputFile)
                outputFile
            } finally {
                target.close()
            }
        }
    }

    suspend fun stampSignatureOnPage(
        suspend fun addTextOnPage(
        context: Context,
        sourceUri: Uri,
        pageIndex: Int,
        text: String,
        xRatio: Float,
        yRatio: Float,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanText = text.trim()
            require(cleanText.isNotEmpty()) { "Le texte est vide." }

            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                PDDocument.load(input).use { doc ->
                    val safeIndex = pageIndex.coerceIn(0, (doc.numberOfPages - 1).coerceAtLeast(0))
                    val page: PDPage = doc.getPage(safeIndex)
                    val mediaBox: PDRectangle = page.mediaBox

                    val x = (xRatio.coerceIn(0.05f, 0.9f) * mediaBox.width)
                    // En PDF, l'origine Y (0) est en bas de page.
                    val y = ((1f - yRatio.coerceIn(0.05f, 0.9f)) * mediaBox.height)

                    PDPageContentStream(
                        doc,
                        page,
                        PDPageContentStream.AppendMode.APPEND,
                        true,
                        true
                    ).use { contentStream ->
                        contentStream.beginText()
                        contentStream.setFont(com.tom_roush.pdfbox.pdmodel.font.PDType1Font.HELVETICA, 12f)
                        contentStream.newLineAtOffset(x, y)
                        contentStream.showText(cleanText)
                        contentStream.endText()
                    }

                    outputFile.parentFile?.mkdirs()
                    doc.save(outputFile)
                }
            }
            outputFile
        }
    }
        context: Context,
        sourceUri: Uri,
        pageIndex: Int,
        strokes: List<List<Pair<Float, Float>>>,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderStrokesBitmap(strokes, width = 600, height = 240)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                PDDocument.load(input).use { doc ->
                    val safeIndex = pageIndex.coerceIn(0, (doc.numberOfPages - 1).coerceAtLeast(0))
                    val page: PDPage = doc.getPage(safeIndex)
                    val pdImage = LosslessFactory.createFromImage(doc, bitmap)
                    val mediaBox: PDRectangle = page.mediaBox
                    val sigWidth = mediaBox.width * 0.35f
                    val sigHeight = sigWidth * (bitmap.height.toFloat() / bitmap.width.toFloat())
                    val x = mediaBox.width - sigWidth - 36f
                    val y = 36f

                    PDPageContentStream(
                        doc,
                        page,
                        PDPageContentStream.AppendMode.APPEND,
                        true,
                        true
                    ).use { contentStream ->
                        contentStream.drawImage(pdImage, x, y, sigWidth, sigHeight)
                    }
                    outputFile.parentFile?.mkdirs()
                    doc.save(outputFile)
                }
            }
            bitmap.recycle()
            outputFile
        }
    }

    private fun renderStrokesBitmap(
        strokes: List<List<Pair<Float, Float>>>,
        width: Int,
        height: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            color = android.graphics.Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 6f
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (stroke in strokes) {
            if (stroke.isEmpty()) continue
            val path = Path()
            stroke.forEachIndexed { idx, (nx, ny) ->
                val px = nx.coerceIn(0f, 1f) * width
                val py = ny.coerceIn(0f, 1f) * height
                if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            canvas.drawPath(path, paint)
        }
        return bitmap
    }

    fun createExportFile(context: Context, prefix: String): File {
        val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        return File(dir, "${prefix}_${System.currentTimeMillis()}.pdf")
    }
}
