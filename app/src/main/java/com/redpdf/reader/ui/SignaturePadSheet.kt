package com.redpdf.reader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
fun SignaturePadSheet(
    onDismiss: () -> Unit,
    onConfirm: (List<List<Pair<Float, Float>>>) -> Unit
) {
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var currentStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var canvasWidth by remember { mutableStateOf(1f) }
    var canvasHeight by remember { mutableStateOf(1f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Text("Signature manuscrite", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            canvasWidth = size.width.toFloat().coerceAtLeast(1f)
                            canvasHeight = size.height.toFloat().coerceAtLeast(1f)
                            currentStroke = listOf(
                                (offset.x / canvasWidth) to (offset.y / canvasHeight)
                            )
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val point = (change.position.x / canvasWidth) to
                                (change.position.y / canvasHeight)
                            currentStroke = currentStroke + point
                        },
                        onDragEnd = {
                            if (currentStroke.isNotEmpty()) {
                                strokes.add(currentStroke)
                                currentStroke = emptyList()
                            }
                        },
                        onDragCancel = {
                            currentStroke = emptyList()
                        }
                    )
                }
        ) {
            canvasWidth = size.width.coerceAtLeast(1f)
            canvasHeight = size.height.coerceAtLeast(1f)

            val allStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes
            for (stroke in allStrokes) {
                if (stroke.isEmpty()) continue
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

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    strokes.clear()
                    currentStroke = emptyList()
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Effacer")
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            ) {
                Text("Annuler")
            }
            Button(
                onClick = {
                    val finalStrokes = if (currentStroke.isNotEmpty()) strokes + listOf(currentStroke) else strokes.toList()
                    onConfirm(finalStrokes)
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Appliquer")
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}
