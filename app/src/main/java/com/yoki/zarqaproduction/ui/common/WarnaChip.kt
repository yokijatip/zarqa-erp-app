package com.yoki.zarqaproduction.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WarnaChip(
    namaWarna: String?,
    kodeHexWarna: String?,
    kodeHexList: String? = null,
) {
    if (namaWarna == null) return

    // Parse hex list from kode_hex_list (comma-separated), fallback to single kode_hex_warna
    val hexCodes: List<String> = when {
        !kodeHexList.isNullOrBlank() -> kodeHexList.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        !kodeHexWarna.isNullOrBlank() -> listOf(kodeHexWarna)
        else -> emptyList()
    }

    val colors = hexCodes.map { hex ->
        try { Color(android.graphics.Color.parseColor(hex)) } catch (e: Exception) { Color.Gray }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        colors.forEach { color ->
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(0.5.dp, Color.Black.copy(alpha = 0.2f), CircleShape)
            )
        }
        if (colors.isEmpty()) {
            // No hex at all — just show text
        }
        Text(
            text = namaWarna,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
