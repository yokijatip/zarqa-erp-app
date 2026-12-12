package com.yoki.zarqaproduction.ui.worker.steam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Indonesia: Locale = Locale.forLanguageTag("id-ID")

internal fun formatRupiah(value: Double): String =
    "Rp " + DecimalFormat("#,##0", DecimalFormatSymbols(Indonesia)).format(value)

internal fun formatHari(date: LocalDate): String = when (date) {
    LocalDate.now() -> "Hari ini"
    LocalDate.now().minusDays(1) -> "Kemarin"
    else -> date.format(DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Indonesia))
}

internal fun formatTanggal(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Indonesia))

internal fun formatBulan(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("MMMM yyyy", Indonesia))

@Composable
internal fun WarnaDot(hex: String?, size: Int = 14) {
    val color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color(0xFF94A3B8))
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
    )
}
