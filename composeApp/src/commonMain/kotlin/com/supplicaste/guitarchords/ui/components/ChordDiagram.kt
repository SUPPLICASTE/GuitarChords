package com.supplicaste.guitarchords.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supplicaste.guitarchords.music.ChordShape

/**
 * Diagrama de acorde dibujado a mano: cuerdas, trastes, puntos, cejilla y
 * marcas de cuerdas al aire o apagadas.
 */
@Composable
fun ChordDiagram(
    shape: ChordShape,
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.primary,
) {
    val lineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)
    Canvas(modifier = modifier.size(width = 92.dp, height = 116.dp)) {
        val stringCount = shape.frets.size.coerceAtLeast(2)
        val lastString = stringCount - 1
        val left = size.width * 0.16f
        val right = size.width * 0.94f
        val top = size.height * 0.2f
        val bottom = size.height * 0.96f
        val stringGap = (right - left) / lastString
        val fretGap = (bottom - top) / 5f

        for (stringIndex in 0 until stringCount) {
            val x = left + stringIndex * stringGap
            val thick = stringIndex == 0 || stringIndex == lastString
            drawLine(
                color = lineColor,
                start = Offset(x, top),
                end = Offset(x, bottom),
                strokeWidth = if (thick) 2.6f else 1.4f,
            )
        }

        for (fretLine in 0..5) {
            val y = top + fretLine * fretGap
            val isNut = fretLine == 0 && shape.baseFret == 1
            drawLine(
                color = lineColor,
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = if (isNut) 5f else 1.4f,
            )
        }

        val dotRadius = minOf(stringGap, fretGap) * 0.31f
        val markRadius = minOf(stringGap, fretGap) * 0.17f

        for (stringIndex in 0 until stringCount) {
            val fret = shape.fretOn(stringIndex)
            val x = left + stringIndex * stringGap
            when {
                fret < 0 -> {
                    val markY = top - fretGap * 0.45f
                    drawLine(
                        color = lineColor,
                        start = Offset(x - markRadius, markY - markRadius),
                        end = Offset(x + markRadius, markY + markRadius),
                        strokeWidth = 1.8f,
                    )
                    drawLine(
                        color = lineColor,
                        start = Offset(x + markRadius, markY - markRadius),
                        end = Offset(x - markRadius, markY + markRadius),
                        strokeWidth = 1.8f,
                    )
                }
                fret == 0 -> {
                    drawCircle(
                        color = lineColor,
                        radius = markRadius,
                        center = Offset(x, top - fretGap * 0.45f),
                        style = Stroke(width = 1.8f),
                    )
                }
                else -> {
                    val relative = fret - shape.baseFret + 1
                    if (relative in 1..5) {
                        drawCircle(
                            color = dotColor,
                            radius = dotRadius,
                            center = Offset(x, top + (relative - 0.5f) * fretGap),
                        )
                    }
                }
            }
        }

        if (shape.isBarre) {
            val lowest = shape.frets.filter { it > 0 }.minOrNull()
            if (lowest != null && lowest > 0) {
                val relative = lowest - shape.baseFret + 1
                if (relative in 1..5) {
                    val indices = shape.frets.indices.filter { shape.frets[it] == lowest }
                    val first = indices.min()
                    val last = indices.max()
                    if (last > first) {
                        val x1 = left + first * stringGap
                        val x2 = left + last * stringGap
                        val y = top + (relative - 0.5f) * fretGap
                        drawRoundRect(
                            color = dotColor,
                            topLeft = Offset(x1 - dotRadius, y - dotRadius),
                            size = Size(x2 - x1 + dotRadius * 2, dotRadius * 2),
                            cornerRadius = CornerRadius(dotRadius, dotRadius),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChordDiagramCard(
    name: String,
    shape: ChordShape?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        if (shape != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (shape.baseFret > 1) {
                    Text(
                        text = "${shape.baseFret}º",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(end = 2.dp),
                    )
                }
                ChordDiagram(shape = shape)
            }
            if (shape.isBarre) {
                Text(
                    text = "cejilla",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        } else {
            Text(
                text = "sin diagrama",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
