package com.yoki.zarqaproduction.ui.common

import com.yoki.zarqaproduction.data.model.kode
import com.yoki.zarqaproduction.ui.theme.zqIndigoCard
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.heightIn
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
    val isHijab = batch.jenis_produk == "hijab"
    val redup = MaterialTheme.colorScheme.onSurfaceVariant

    ZqCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(batch.nama_model, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(batch.kode(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    WarnaChip(
                        namaWarna = batch.nama_warna,
                        kodeHexWarna = batch.kode_hex_warna,
                        kodeHexList = batch.kode_hex_list,
                    )
                }
                StatusChip(status = batch.status)
            }

            Column {
                Text("$pcsSaatIni pcs", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    listOfNotNull(
                        focusLabel,
                        "dari $totalAwal pcs".takeIf { pcsSaatIni != totalAwal },
                        "Hijab".takeIf { isHijab },
                        batchAgeLabel(batch)
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = redup
                )
            }

            if (!isHijab) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    batch.detail_ukuran.filter { it.jumlah_pcs > 0 }.forEach { detail ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                "${detail.ukuran} x ${detail.jumlah_pcs}",
                                style = MaterialTheme.typography.labelMedium,
                                color = redup,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (batch.pcs_saat_ini == null) {
                Text(
                    "Data belum sinkron, tarik refresh sebelum input hasil.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            helperText?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = redup)
            }

            Button(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                onClick = onPrimaryAction,
                enabled = actionEnabled
            ) { Text(primaryLabel) }
        }
    }
}

/** Satu-satunya kartu indigo di layar antrean. */
@Composable
fun WorkerQueueSummary(
    title: String,
    batches: List<BatchProduksi>,
    activeStatuses: Set<String>
) {
    val active = batches.filter { it.status in activeStatuses }
    val activePcs = active.sumOf { it.pcs_saat_ini ?: it.total_pcs }
    val totalPcs = batches.sumOf { it.pcs_saat_ini ?: it.total_pcs }
    val soft = Color.White.copy(alpha = 0.75f)

    Surface(color = zqIndigoCard(), contentColor = Color.White, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = soft)
            Text("$activePcs pcs dikerjakan", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "${active.size} batch diproses · ${batches.size - active.size} menunggu · total $totalPcs pcs",
                style = MaterialTheme.typography.bodySmall,
                color = soft
            )
        }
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
