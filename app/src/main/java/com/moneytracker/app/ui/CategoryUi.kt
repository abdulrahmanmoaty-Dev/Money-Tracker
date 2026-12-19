package com.moneytracker.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.Category

/** A category's colour, or grey when it has none. */
fun catColor(c: Category?): Color = c?.color?.takeIf { it != 0L }?.let { Color(it.toInt()) } ?: Color(0xFF78716C)

/** A soft coloured tile with an emoji icon. */
@Composable
fun IconTile(icon: String, color: Color, size: Dp = 36.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(color.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(icon, fontSize = (size.value * 0.5f).sp)
    }
}

@Composable
fun CategoryIcon(c: Category?, size: Dp = 36.dp, modifier: Modifier = Modifier) {
    IconTile(c?.icon?.ifBlank { null } ?: "🏷️", catColor(c), size, modifier)
}
