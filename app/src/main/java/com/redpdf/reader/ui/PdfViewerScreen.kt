package com.redpdf.reader.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.redpdf.reader.data.PdfDocumentEntity
import com.redpdf.reader.pdf.PdfBoxHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    document: PdfDocumentEntity,
    currentPage: Int,
    extractedText: String,
    formFields: List<PdfBoxHelper.FormFieldItem>,
    showFormSheet: Boolean,
    onBack: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onExtractText: () -> Unit,
    onClearExtractedText: () -> Unit,
    onOpenForm: () -> Unit,
    onDismissForm: () -> Unit,
    onSaveForm: (Map<String, String>, Map<String, Boolean>) -> Unit,
    onApplySignature: (List<List<Pair<Float, Float>>>) -> Unit,
    onApplyFreeText: (String, Float, Float) -> Unit
) {
    val context = LocalContext.current
    var showSignatureSheet by remember { mutableStateOf(false) }
    var showTextSheet by remember { mutableStateOf(false) }
    var scale by remember(document.uri) { mutableFloatStateOf(1f) }
    var offset by remember(document.uri) { mutableStateOf(Offset.Zero) }

    val rendererHolder = remember(document.uri) {
        runCatching {
            val pfd: ParcelFileDescriptor? =
                context.contentResolver.openFileDescriptor(Uri.parse(document.uri), "r")
            pfd?.let { it to PdfRenderer(it) }
        }.getOrNull()
    }

    DisposableEffect(rendererHolder) {
        onDispose {
            rendererHolder?.second?.close()
            rendererHolder?.first?.close()
        }
    }

    val renderer = rendererHolder?.second
    val pageCount = renderer?.pageCount ?: document.pageCount.coerceAtLeast(1)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(document.title, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Page ${currentPage + 1} / $pageCount • ${(scale * 100).toInt()}%",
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
                    if (scale > 1.01f) {
                        IconButton(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            }
                        ) {
                            Icon(Icons.Default.ZoomOutMap, contentDescription = "Réinitialiser le zoom")
                        }
                    }
                    IconButton(onClick = onOpenForm) {
                        Icon(Icons.Default.Assignment, contentDescription = "Remplir le formulaire")
                    }
                    IconButton(onClick = { showTextSheet = true }) {
                        Icon(Icons.Default.EditNote, contentDescription = "Ajouter un texte")
                    }
                    IconButton(onClick = { showSignatureSheet = true }) {
                        Icon(Icons.Default.Draw, contentDescription = "Signer")
                    }
                    IconButton(onClick = onExtractText) {
                        Icon(Icons.Default.TextSnippet, contentDescription = "Extraire texte")
                    }
                }
            )
        }
    ) { padding ->
        if (renderer == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Impossible d'ouvrir l'aperçu de ce PDF.")
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .pointerInput(document.uri) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pointerCount = event.changes.count { it.pressed }
                                val isZoomed = scale > 1.01f

                                if (pointerCount >= 2 || isZoomed) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()

                                    if (pointerCount >= 2 && zoomChange != 1f) {
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                        if (nextScale <= 1.01f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else {
                                            val maxX = (size.width * (nextScale - 1f)) / 2f
                                            val maxY = (size.height * (nextScale - 1f)) / 2f
                                            scale = nextScale
                                            offset = Offset(
                                                x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                                y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                            )
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else if (isZoomed && panChange != Offset.Zero) {
                                        val maxX = (size.width * (scale - 1f)) / 2f
                                        val maxY = (size.height * (scale - 1f)) / 2f
                                        offset = Offset(
                                            x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                            y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                        )
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            ) {
                LazyColumn(
                    userScrollEnabled = scale <= 1.01f,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin.Center
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(List(pageCount) { it }) { _, pageIndex ->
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
    }

    if (extractedText.isNotBlank()) {
        ModalBottomSheet(onDismissRequest = onClearExtractedText) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Texte extrait", style = MaterialTheme.typography.titleMedium)
                Text(extractedText, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onClearExtractedText, modifier = Modifier.fillMaxWidth()) {
                    Text("Fermer")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showTextSheet) {
        ModalBottomSheet(onDismissRequest = { showTextSheet = false }) {
            var fieldText by remember { mutableStateOf("") }
            var xRatio by remember { mutableFloatStateOf(0.15f) }
            var yRatio by remember { mutableFloatStateOf(0.25f) }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Champ texte libre (page ${currentPage + 1})", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = fieldText,
                    onValueChange = { fieldText = it },
                    label = { Text("Texte à insérer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Position horizontale : ${(xRatio * 100).toInt()}%")
                Slider(value = xRatio, onValueChange = { xRatio = it })
                Text("Position verticale : ${(yRatio * 100).toInt()}%")
                Slider(value = yRatio, onValueChange = { yRatio = it })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showTextSheet = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Annuler")
                    }
                    Button(
                        onClick = {
                            showTextSheet = false
                            onApplyFreeText(fieldText, xRatio, yRatio)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Insérer")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showFormSheet && formFields.isNotEmpty()) {
        val textMap = remember(formFields) {
            mutableStateMapOf<String, String>().apply {
                formFields.filter { !it.isCheckBox }.forEach { put(it.name, it.value) }
            }
        }
        val checkMap = remember(formFields) {
            mutableStateMapOf<String, Boolean>().apply {
                formFields.filter { it.isCheckBox }.forEach { put(it.name, it.isChecked) }
            }
        }

        ModalBottomSheet(onDismissRequest = onDismissForm) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Champs du formulaire (${formFields.size})", style = MaterialTheme.typography.titleMedium)
                formFields.forEach { field ->
                    if (field.isCheckBox) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checkMap[field.name] ?: field.isChecked,
                                onCheckedChange = { checkMap[field.name] = it }
                            )
                            Text(field.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        OutlinedTextField(
                            value = textMap[field.name] ?: field.value,
                            onValueChange = { textMap[field.name] = it },
                            label = { Text(field.name) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onDismissForm, modifier = Modifier.weight(1f)) {
                        Text("Annuler")
                    }
                    Button(
                        onClick = { onSaveForm(textMap.toMap(), checkMap.toMap()) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Enregistrer PDF")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showSignatureSheet) {
        SignaturePadSheet(
            onDismiss = { showSignatureSheet = false },
            onApply = { strokes ->
                showSignatureSheet = false
                onApplySignature(strokes)
            }
        )
    }
}

@Composable
private fun PdfPageCard(renderer: PdfRenderer, pageIndex: Int) {
    val bitmap by remember(renderer, pageIndex) {
        mutableStateOf(renderPageBitmap(renderer, pageIndex))
    }
    DisposableEffect(bitmap) {
        onDispose { bitmap?.recycle() }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        tonalElevation = 2.dp
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Page ${pageIndex + 1}")
            }
        }
    }
}

private fun renderPageBitmap(renderer: PdfRenderer, pageIndex: Int): Bitmap? {
    return runCatching {
        renderer.openPage(pageIndex).use { page ->
            val targetWidth = 1080
            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
            val targetHeight = (page.height * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }
    }.getOrNull()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignaturePadSheet(
    onDismiss: () -> Unit,
    onApply: (List<List<Pair<Float, Float>>>) -> Unit
) {
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var activeStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(Offset(1f, 1f)) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Signature manuscrite", style = MaterialTheme.typography.titleMedium)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                color = Color.White,
                tonalElevation = 1.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            canvasSize = Offset(size.width.toFloat(), size.height.toFloat())
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val norm = Offset(
                                        (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                        (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    )
                                    activeStroke = listOf(norm.x to norm.y)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pos = change.position
                                    val norm = Offset(
                                        (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                        (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    )
                                    activeStroke = activeStroke + (norm.x to norm.y)
                                },
                                onDragEnd = {
                                    if (activeStroke.isNotEmpty()) {
                                        strokes.add(activeStroke)
                                        activeStroke = emptyList()
                                    }
                                }
                            )
                        }
                ) {
                    val allStrokes = strokes + listOfNotNull(activeStroke.takeIf { it.isNotEmpty() })
                    for (stroke in allStrokes) {
                        val path = Path()
                        stroke.forEachIndexed { idx, (nx, ny) ->
                            val x = nx * size.width
                            val y = ny * size.height
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = Color.Black,
                            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        strokes.clear()
                        activeStroke = emptyList()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Effacer")
                }
                Button(
                    onClick = { onApply(strokes.toList()) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Appliquer")
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
