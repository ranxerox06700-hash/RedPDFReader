package com.redpdf.reader.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pdf_documents")
data class PdfDocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val displayName: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val lastOpenedEpochMs: Long,
    val lastPage: Int = 0,
    val isFavorite: Boolean = false
)
