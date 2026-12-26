package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Authentic 4-square Microsoft logo matching the user's reference screenshots. */
@Composable
fun MicrosoftLogoIcon(
    size: Dp = 22.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val gap = this.size.width * 0.09f
        val tile = (this.size.width - gap) / 2f
        val tileSize = Size(tile, tile)
        drawRect(color = Color(0xFFF25022), topLeft = Offset(0f, 0f), size = tileSize)
        drawRect(color = Color(0xFF7FBA00), topLeft = Offset(tile + gap, 0f), size = tileSize)
        drawRect(color = Color(0xFF00A4EF), topLeft = Offset(0f, tile + gap), size = tileSize)
        drawRect(color = Color(0xFFFFB900), topLeft = Offset(tile + gap, tile + gap), size = tileSize)
    }
}
