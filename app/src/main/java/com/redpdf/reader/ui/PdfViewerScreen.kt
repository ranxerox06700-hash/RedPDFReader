package com.redpdf.reader.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.redpdf.reader.data.PdfDocumentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    document: PdfDocumentEntity,
    currentPage: Int,
    extractedText: String,
    onPageChanged: (Int) -> Unit,
    onExtractText: () -> Unit,
    onClearExtractedText: () -> Unit,
    onApplySignature: (List<List<Pair<Float, Float>>>) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showSignatureSheet by remember { mutableStateOf(false) }

    val rendererHolder = remember(document.uri) {
        try {
            val pfd = context.contentResolver.openFileDescriptor(Uri.parse(document.uri), "r")
            val renderer = pfd?.let { PdfRenderer(it) }
            Pair(pfd, renderer)
        } catch (_: Exception) {
            Pair(null, null)
        }
    }

    DisposableEffect(rendererHolder) {
        onDispose {
            rendererHolder.second?.close()
            rendererHolder.first?.close()
        }
    }

    val renderer = rendererHolder.second
    val pageCount = renderer?.pageCount ?: document.pageCount

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(document.displayName, maxLines = 1)
                        Text(
                            text = "Page ${currentPage + 1} / ${pageCount.coerceAtLeast(1)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = onExtractText) {
                        Icon(Icons.Default.TextSnippet, contentDescription = "Extraire le texte")
                    }
                    IconButton(onClick = { showSignatureSheet = true }) {
                        Icon(Icons.Default.Draw, contentDescription = "Signer")
                    }
                }
            )
        }
    ) { padding ->
        if (renderer == null || pageCount <= 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Impossible d'ouvrir ce PDF avec PdfRenderer.")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(List(pageCount) { it }) { index, pageIndex ->
                    LaunchedEffect(pageIndex) {
                        if (pageIndex != currentPage) {
                            onPageChanged(pageIndex)
                        }
                    }
                    PdfPageCard(renderer = renderer, pageIndex = pageIndex)
                }
            }
        }
    }

    if (extractedText.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = onClearExtractedText) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Texte extrait", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Text(extractedText, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showSignatureSheet) {
        ModalBottomSheet(onDismissRequest = { showSignatureSheet = false }) {
            SignaturePadSheet(
                onDismiss = { showSignatureSheet = false },
                onConfirm = { strokes ->
                    showSignatureSheet = false
                    onApplySignature(strokes)
                }
            )
        }
    }
}

@Composable
private fun PdfPageCard(renderer: PdfRenderer, pageIndex: Int) {
    var bitmap by remember(renderer, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(renderer, pageIndex) {
        bitmap = withContext(Dispatchers.IO) {
            synchronized(renderer) {
                renderer.openPage(pageIndex).use { page ->
                    val width = (page.width * 1.5f).toInt().coerceAtLeast(1)
                    val height = (page.height * 1.5f).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Page ${pageIndex + 1}",
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.FillWidth
                )
            } else {
                Row(
                    modifier = Modifier.padding(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}
