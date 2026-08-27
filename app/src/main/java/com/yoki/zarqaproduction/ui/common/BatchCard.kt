package com.yoki.zarqaproduction.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.util.daysSince
import com.yoki.zarqaproduction.util.toFormattedDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchCard(
    batch: BatchProduksi,
    onPrimaryAction: () -> Unit,
    primaryLabel: String,
    focusLabel: String = "Yang dikerjakan",
    helperText: String? = null,
    actionEnabled: Boolean = true
) {
    val totalAwal = batch.total_pcs.coerceAtLeast(0)
    val pcsSaatIni = (batch.pcs_saat_ini ?: batch.total_pcs).coerceAtLeast(0)
    val progress = if (totalAwal > 0) (pcsSaatIni.toFloat() / totalAwal.toFloat()).coerceIn(0f, 1f) else 0f
    val needsSync = batch.pcs_saat_ini == null
    val sizeText = batch.detail_ukuran
        .filter { it.jumlah_pcs > 0 }
        .joinToString("  ") { "${it.ukuran} ${it.jumlah_pcs}" }
        .ifBlank { "-" }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = batch.nama_model,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    WarnaChip(
                        namaWarna = batch.nama_warna,
                        kodeHexWarna = batch.kode_hex_warna,
                        kodeHexList = batch.kode_hex_list,
                    )
                }
                StatusChip(status = batch.status)
            }

            if (needsSync) {
                Text(
                    text = "Data belum sinkron, tarik refresh sebelum input hasil.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = focusLabel,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$pcsSaatIni pcs",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Ukuran: $sizeText",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                batch.detail_ukuran
                    .filter { it.jumlah_pcs > 0 }
                    .take(8)
                    .forEach { detail ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "${detail.ukuran} x${detail.jumlah_pcs}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            )
                        }
                    }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InfoMetric(label = "Total batch", value = "$totalAwal pcs")
                InfoMetric(label = "Ukuran", value = "${batch.detail_ukuran.size}")
                InfoMetric(label = "Dibuat", value = batchAgeLabel(batch), alignEnd = true)
            }

            helperText?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = onPrimaryAction,
                enabled = actionEnabled
            ) {
                Text(text = primaryLabel)
            }
        }
    }
}

@Composable
fun WorkerQueueSummary(
    title: String,
    batches: List<BatchProduksi>,
    activeStatuses: Set<String>
) {
    val active = batches.filter { it.status in activeStatuses }
    val waiting = batches.size - active.size
    val activePcs = active.sumOf { it.pcs_saat_ini ?: it.total_pcs }
    val totalPcs = batches.sumOf { it.pcs_saat_ini ?: it.total_pcs }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "${batches.size} batch - $totalPcs pcs",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "$activePcs pcs aktif",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryPill(label = "Menunggu", value = waiting.toString(), modifier = Modifier.weight(1f))
                SummaryPill(label = "Diproses", value = active.size.toString(), modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InfoMetric(label: String, value: String, alignEnd: Boolean = false) {
    Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun batchAgeLabel(batch: BatchProduksi): String {
    val createdAt = batch.createdAt ?: return "-"
    val daysSince = createdAt.daysSince()
    val dateStr = createdAt.toFormattedDate()
    val dayLabel = when (daysSince) {
        0L -> "Hari ini"
        1L -> "Kemarin"
        else -> "H-$daysSince"
    }
    return "$dayLabel, $dateStr"
}
