package com.redpdf.reader.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.redpdf.reader.data.AppDatabase
import com.redpdf.reader.data.PdfDocumentEntity
import com.redpdf.reader.data.PdfRepository
import com.redpdf.reader.pdf.PdfBoxHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class ViewerUiState(
    val activeDocument: PdfDocumentEntity? = null,
    val currentPage: Int = 0,
    val extractedText: String = "",
    val statusMessage: String? = null,
    val lastExportedFile: File? = null,
    val isBusy: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: PdfRepository

    val documents: StateFlow<List<PdfDocumentEntity>>
    val favorites: StateFlow<List<PdfDocumentEntity>>

    private val _uiState = MutableStateFlow(ViewerUiState())
    val uiState: StateFlow<ViewerUiState> = _uiState.asStateFlow()

    init {
        val db = AppDatabase.getInstance(application)
        repository = PdfRepository(application, db.pdfDocumentDao())
        documents = repository.documents.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )
        favorites = repository.favorites.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )
    }

    fun openDocument(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, statusMessage = null, extractedText = "")
            val doc = repository.registerDocument(uri)
            _uiState.value = _uiState.value.copy(
                activeDocument = doc,
                currentPage = doc.lastPage.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0)),
                isBusy = false
            )
        }
    }

    fun onPageChanged(page: Int) {fun onPageChanged(page: Int) {
    val currentDoc = _uiState.value.activeDocument ?: return
    _uiState.value = _uiState.value.copy(currentPage = page)
    viewModelScope.launch {
        repository.updateProgress(currentDoc.id, page)
    }
   fun closeDocument() {
        _uiState.value = _uiState.value.copy(
            activeDocument = null,
            currentPage = 0,
            extractedText = ""
        )
    } 
}
        val currentDoc = _uiState.value.activeDocument ?: return
        _uiState.value = _uiState.value.copy(currentPage = page)
        viewModelScope.launch {
            repository.updateProgress(currentDoc.id, page)
        }
    }

    fun toggleFavorite(doc: PdfDocumentEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(doc)
        }
    }

    fun removeDocument(doc: PdfDocumentEntity) {
        viewModelScope.launch {
            repository.removeFromLibrary(doc)
            if (_uiState.value.activeDocument?.id == doc.id) {
                _uiState.value = _uiState.value.copy(activeDocument = null, currentPage = 0)
            }
        }
    }

    fun extractTextFromActive() {
        val doc = _uiState.value.activeDocument ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, statusMessage = null)
            val text = try {
                PdfBoxHelper.extractText(getApplication(), Uri.parse(doc.uri))
            } catch (e: Exception) {
                "Erreur d'extraction : ${e.message}"
            }
            _uiState.value = _uiState.value.copy(
                extractedText = text.ifBlank { "Aucun texte détecté dans ce PDF." },
                isBusy = false
            )
        }
    }

    fun clearExtractedText() {
        _uiState.value = _uiState.value.copy(extractedText = "")
    }

    fun mergeDocuments(uris: List<Uri>) {
        if (uris.size < 2) {
            _uiState.value = _uiState.value.copy(statusMessage = "Sélectionne au moins 2 PDF à fusionner.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, statusMessage = null)
            val outFile = PdfBoxHelper.createExportFile(getApplication(), "merged")
            val result = PdfBoxHelper.mergePdfs(getApplication(), uris, outFile)
            result.fold(
                onSuccess = { file ->
                    val registered = repository.registerDocument(Uri.fromFile(file))
                    _uiState.value = _uiState.value.copy(
                        activeDocument = registered,
                        currentPage = 0,
                        lastExportedFile = file,
                        statusMessage = "Fusion réussie : ${file.name}",
                        isBusy = false
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        statusMessage = "Échec de fusion : ${err.message}",
                        isBusy = false
                    )
                }
            )
        }
    }

    fun applySignature(strokes: List<List<Pair<Float, Float>>>) {
        val doc = _uiState.value.activeDocument ?: return
        if (strokes.isEmpty()) {
            _uiState.value = _uiState.value.copy(statusMessage = "Dessine une signature avant d'appliquer.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, statusMessage = null)
            val outFile = PdfBoxHelper.createExportFile(getApplication(), "signed")
            val result = PdfBoxHelper.stampSignatureOnPage(
                context = getApplication(),
                sourceUri = Uri.parse(doc.uri),
                pageIndex = _uiState.value.currentPage,
                strokes = strokes,
                outputFile = outFile
            )
            result.fold(
                onSuccess = { file ->
                    val registered = repository.registerDocument(Uri.fromFile(file))
                    _uiState.value = _uiState.value.copy(
                        activeDocument = registered,
                        lastExportedFile = file,
                        statusMessage = "Signature enregistrée : ${file.name}",
                        isBusy = false
                    )
                },
                onFailure = { err ->
                    _uiState.value = _uiState.value.copy(
                        statusMessage = "Échec de signature : ${err.message}",
                        isBusy = false
                    )
                }
            )
        }
    }

    fun consumeStatusMessage() {
        _uiState.value = _uiState.value.copy(statusMessage = null)
    }
}
