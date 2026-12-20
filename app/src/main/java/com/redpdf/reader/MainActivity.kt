package com.redpdf.reader

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.redpdf.reader.ui.LibraryScreen
import com.redpdf.reader.ui.MainViewModel
import com.redpdf.reader.ui.PdfViewerScreen
import com.redpdf.reader.ui.theme.RedPdfTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            RedPdfTheme {
                val documents by viewModel.documents.collectAsState()
                val favorites by viewModel.favorites.collectAsState()
                val uiState by viewModel.uiState.collectAsState()

                var selectedTab by remember { mutableIntStateOf(0) }
                val snackbarHostState = remember { SnackbarHostState() }

                val openPdfLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    uri?.let { viewModel.openDocument(it) }
                }

                val mergePdfLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris: List<Uri> ->
                    if (uris.isNotEmpty()) {
                        viewModel.mergeDocuments(uris)
                    }
                }

                LaunchedEffect(uiState.statusMessage) {
                    val msg = uiState.statusMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(msg)
                    viewModel.consumeStatusMessage()
                }

                val activeDoc = uiState.activeDocument
                if (activeDoc != null) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PdfViewerScreen(
                            document = activeDoc,
                            currentPage = uiState.currentPage,
                            extractedText = uiState.extractedText,
                            formFields = uiState.formFields,
                            showFormSheet = uiState.showFormSheet,
                            onBack = viewModel::closeDocument,
                            onPageChanged = viewModel::onPageChanged,
                            onExtractText = viewModel::extractTextFromActive,
                            onClearExtractedText = viewModel::clearExtractedText,
                            onOpenForm = viewModel::loadFormFields,
                            onDismissForm = viewModel::dismissFormSheet,
                            onSaveForm = viewModel::saveFormFields,
                            onApplySignature = viewModel::applySignature,
                            onApplyFreeText = viewModel::applyFreeText
                        )

                        if (uiState.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                } else {
                    MainLibraryScaffold(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                        snackbarHostState = snackbarHostState,
                        isBusy = uiState.isBusy,
                        documents = if (selectedTab == 0) documents else favorites,
                        onOpenPicker = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                        onMergePicker = { mergePdfLauncher.launch(arrayOf("application/pdf")) },
                        onOpenDoc = { uri -> viewModel.openDocument(Uri.parse(uri)) },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onRemoveDoc = viewModel::removeDocument
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainLibraryScaffold(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    snackbarHostState: SnackbarHostState,
    isBusy: Boolean,
    documents: List<com.redpdf.reader.data.PdfDocumentEntity>,
    onOpenPicker: () -> Unit,
    onMergePicker: () -> Unit,
    onOpenDoc: (String) -> Unit,
    onToggleFavorite: (com.redpdf.reader.data.PdfDocumentEntity) -> Unit,
    onRemoveDoc: (com.redpdf.reader.data.PdfDocumentEntity) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selectedTab == 0) "RedPDF Reader" else "Favoris") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    icon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
                    label = { Text("Bibliothèque") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    icon = { Icon(Icons.Default.Favorite, contentDescription = null) },
                    label = { Text("Favoris") }
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onMergePicker) {
                Icon(Icons.Default.Merge, contentDescription = "Fusionner des PDF")
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LibraryScreen(
                documents = documents,
                emptyMessage = if (selectedTab == 0) {
                    "Aucun PDF dans la bibliothèque. Ouvre un fichier pour commencer."
                } else {
                    "Aucun PDF favori pour le moment."
                },
                onOpenPicker = onOpenPicker,
                onOpenDocument = onOpenDoc,
                onToggleFavorite = onToggleFavorite,
                onRemoveDocument = onRemoveDoc
            )

            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}
