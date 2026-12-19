package com.redpdf.reader.data

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class PdfRepository(
    private val context: Context,
    private val dao: PdfDocumentDao
) {
    val documents: Flow<List<PdfDocumentEntity>> = dao.observeAll()
    val favorites: Flow<List<PdfDocumentEntity>> = dao.observeFavorites()

    suspend fun registerDocument(uri: Uri): PdfDocumentEntity = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        val existing = dao.findByUri(uriString)
        val (displayName, sizeBytes) = queryMetadata(uri)
        val pageCount = countPages(uri)
        val now = System.currentTimeMillis()

        val entity = existing?.copy(
            displayName = displayName,
            fileSizeBytes = sizeBytes,
            pageCount = pageCount,
            lastOpenedEpochMs = now
        ) ?: PdfDocumentEntity(
            uri = uriString,
            displayName = displayName,
            fileSizeBytes = sizeBytes,
            pageCount = pageCount,
            lastOpenedEpochMs = now,
            lastPage = 0,
            isFavorite = false
        )

        val id = dao.upsert(entity)
        entity.copy(id = id)
    }

    suspend fun updateProgress(id: Long, page: Int) = withContext(Dispatchers.IO) {
        dao.updateProgress(id, page, System.currentTimeMillis())
    }

    suspend fun toggleFavorite(document: PdfDocumentEntity) = withContext(Dispatchers.IO) {
        dao.setFavorite(document.id, !document.isFavorite)
    }

    suspend fun removeFromLibrary(document: PdfDocumentEntity) = withContext(Dispatchers.IO) {
        dao.delete(document)
    }

    private fun queryMetadata(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment ?: "document.pdf"
        var size = 0L

        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                    name = cursor.getString(nameIndex)
                }
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }
        return name to size
    }

    private fun countPages(uri: Uri): Int {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }
}
