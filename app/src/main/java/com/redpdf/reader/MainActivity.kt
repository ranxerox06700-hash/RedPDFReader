package com.redpdf.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.redpdf.reader.data.PdfDocumentEntity
import com.redpdf.reader.ui.MainViewModel
import com.redpdf.reader.ui.PdfViewerScreen
import com.redpdf.reader.ui.theme.RedPDFTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val initialPdfUri: Uri? = extractPdfUri(intent)

        setContent {
            RedPDFTheme {
                val viewModel: MainViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val documents by viewModel.documents.collectAsStateWithLifecycle()
                val favorites by viewModel.favorites.collectAsStateWithLifecycle()

                LaunchedEffect(initialPdfUri) {
                    if (initialPdfUri != null) {
                        viewModel.openDocument(initialPdfUri)
                    }
                }

                val activeDoc = uiState.activeDocument
                if (activeDoc != null) {
                    PdfViewerScreen(
                        document = activeDoc,
                        currentPage = uiState.currentPage,
                        extractedText = uiState.extractedText,
                        onPageChanged = viewModel::onPageChanged,
                        onExtractText = viewModel::extractTextFromActive,
                        onClearExtractedText = viewModel::clearExtractedText,
                        onApplySignature = viewModel::applySignature,
                        onBack = {
                            viewModel.removeDocument(activeDoc.copy(id = -1)) // no-op guard below
                        }
                    )
                } else {
                    LibraryScaffold(
                        documents = documents,
                        favorites = favorites,
                        uiState = uiState,
                        onOpenUri = { uri ->
                            takePersistableReadPermission(uri)
                            viewModel.openDocument(uri)
                        },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onDeleteDocument = viewModel::removeDocument,
                        onMergeUris = { uris ->
                            uris.forEach(::takePersistableReadPermission)
                            viewModel.mergeDocuments(uris)
                        },
                        onConsumeStatus = viewModel::consumeStatusMessage
                    )
                }
            }
        }
    }

    private fun extractPdfUri(intent: Intent?): Uri? {
        if (intent?.action == Intent.ACTION_VIEW) {
            return intent.data
        }
        return null
    }

    private fun takePersistableReadPermission(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Certains fournisseurs (ex. exports locaux) ne supportent pas les permissions persistantes.
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryScaffold(
    documents: List<PdfDocumentEntity>,
    favorites: List<PdfDocumentEntity>,
    uiState: com.redpdf.reader.ui.ViewerUiState,
    onOpenUri: (Uri) -> Unit,
    onToggleFavorite: (PdfDocumentEntity) -> Unit,
    onDeleteDocument: (PdfDocumentEntity) -> Unit,
    onMergeUris: (List<Uri>) -> Unit,
    onConsumeStatus: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onOpenUri(uri)
    }

    val mergePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onMergeUris(uris)
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onConsumeStatus()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (selectedTab) {
                            0 -> "RedPDF Reader"
                            1 -> "Favoris"
                            else -> "Outils PDF"
                        }
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "Ouvrir un PDF")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                    label = { Text("Bibliothèque") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Favorite, contentDescription = null) },
                    label = { Text("Favoris") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Build, contentDescription = null) },
                    label = { Text("Outils") }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (uiState.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when (selectedTab) {
                0 -> DocumentList(
                    documents = documents,
                    emptyText = "Aucun PDF récent. Appuie sur le dossier pour ouvrir un fichier.",
                    onOpen = { onOpenUri(Uri.parse(it.uri)) },
                    onToggleFavorite = onToggleFavorite,
                    onDelete = onDeleteDocument
                )
                1 -> DocumentList(
                    documents = favorites,
                    emptyText = "Aucun favori pour l'instant.",
                    onOpen = { onOpenUri(Uri.parse(it.uri)) },
                    onToggleFavorite = onToggleFavorite,
                    onDelete = onDeleteDocument
                )
                else -> ToolsTab(
                    onMergeClick = { mergePdfLauncher.launch(arrayOf("application/pdf")) }
                )
            }
        }
    }
}

@Composable
private fun DocumentList(
    documents: List<PdfDocumentEntity>,
    emptyText: String,
    onOpen: (PdfDocumentEntity) -> Unit,
    onToggleFavorite: (PdfDocumentEntity) -> Unit,
    onDelete: (PdfDocumentEntity) -> Unit
) {
    if (documents.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(24.dp)
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(documents, key = { it.id }) { doc ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(doc) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(doc.displayName, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${doc.pageCount} pages • Page ${doc.lastPage + 1}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(doc) }) {
                        Icon(
                            imageVector = if (doc.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favori"
                        )
                    }
                    IconButton(onClick = { onDelete(doc) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Retirer")
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsTab(onMergeClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Fusionner des PDF", style = MaterialTheme.typography.titleLarge)
        Text(
            "Sélectionne plusieurs fichiers PDF pour les assembler dans un nouveau document enregistré dans l'application.",
            style = MaterialTheme.typography.bodyMedium
        )
        Button(onClick = onMergeClick) {
            Text("Choisir les PDF à fusionner")
        }
    }
}
