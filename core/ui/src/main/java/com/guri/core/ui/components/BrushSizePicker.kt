package com.guri.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A compact brush-size control for the drawing toolbar: one button showing the current size
 * as a dot, which opens a small menu with every size ([BrushSizeSelector]). Takes one slot
 * instead of five, so it fits next to the tools on a phone-width toolbar.
 */
@Composable
fun BrushSizePicker(
    sizes: List<Float>,
    selectedSize: Float,
    onSizeSelected: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val dotSize = (selectedSize * 1.5f).coerceIn(4f, 22f).dp

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape)
                .clickable { expanded = true }
                .semantics { contentDescription = "Brush size" },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BrushSizeSelector(
                sizes = sizes,
                selectedSize = selectedSize,
                onSizeSelected = {
                    onSizeSelected(it)
                    expanded = false
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}
