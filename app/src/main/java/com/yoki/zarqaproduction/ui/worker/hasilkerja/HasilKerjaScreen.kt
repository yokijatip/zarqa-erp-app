package com.yoki.zarqaproduction.ui.worker.hasilkerja

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yoki.zarqaproduction.data.repository.HasilKerjaEntry
import com.yoki.zarqaproduction.util.toFormattedDate
import com.yoki.zarqaproduction.util.toFormattedDateTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HasilKerjaScreen(
    uid: String,
    onBack: () -> Unit,
    viewModel: HasilKerjaViewModel = viewModel()
) {
    val entries    by viewModel.entries.collectAsStateWithLifecycle()
    val isLoading  by viewModel.isLoading.collectAsStateWithLifecycle()
    val error      by viewModel.error.collectAsStateWithLifecycle()
    val period     by viewModel.period.collectAsStateWithLifecycle()
    val customDari by viewModel.customDari.collectAsStateWithLifecycle()
    val customSampai by viewModel.customSampai.collectAsStateWithLifecycle()

    LaunchedEffect(uid) { viewModel.initialize(uid) }

    // Date range picker state
    var showDatePicker by remember { mutableStateOf(false) }
    val dateRangeState = rememberDateRangePickerState()

    val totalBerhasil = entries.sumOf { it.pcsBerhasil }
    val totalReject   = entries.sumOf { it.pcsReject }
    val totalBatch    = entries.map { it.batchId }.distinct().size
    val stageSummaries = remember(entries) {
        listOf("CUTTING_DONE", "JAHIT_DONE", "STEAM_DONE").map { status ->
            val stageEntries = entries.filter { it.statusKe == status }
            WorkStageSummary(
                label = statusLabel("", status),
                batch = stageEntries.map { it.batchId }.distinct().size,
                berhasil = stageEntries.sumOf { it.pcsBerhasil },
                reject = stageEntries.sumOf { it.pcsReject }
            )
        }.filter { it.berhasil > 0 || it.reject > 0 }
    }

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val startMs = dateRangeState.selectedStartDateMillis
                    val endMs   = dateRangeState.selectedEndDateMillis
                    if (startMs != null && endMs != null) {
                        val zone = ZoneId.systemDefault()
                        val dari   = Instant.ofEpochMilli(startMs).atZone(zone).toLocalDate()
                        val sampai = Instant.ofEpochMilli(endMs).atZone(zone).toLocalDate()
                        viewModel.setCustomRange(dari, sampai)
                    }
                    showDatePicker = false
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DateRangePicker(
                state = dateRangeState,
                modifier = Modifier.fillMaxWidth(),
                title = { Text("Pilih Rentang Tanggal", modifier = Modifier.padding(start = 16.dp, top = 16.dp)) }
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Hasil Kerja Saya") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Period chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PeriodChip("Hari Ini",   period == PeriodFilter.HARI_INI)   { viewModel.setPeriod(PeriodFilter.HARI_INI) }
                        PeriodChip("Minggu Ini", period == PeriodFilter.MINGGU_INI) { viewModel.setPeriod(PeriodFilter.MINGGU_INI) }
                        PeriodChip("Bulan Ini",  period == PeriodFilter.BULAN_INI)  { viewModel.setPeriod(PeriodFilter.BULAN_INI) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PeriodChip(
                            label = if (period == PeriodFilter.CUSTOM && customDari != null && customSampai != null)
                                "${formatDate(customDari!!)} – ${formatDate(customSampai!!)}"
                            else "Pilih Tanggal",
                            selected = period == PeriodFilter.CUSTOM
                        ) { showDatePicker = true }
                    }
                }
            }

            // Stats cards
            item {
                if (isLoading) {
                    Box(Modifier.fillMaxWidth().height(90.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (error != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Gagal memuat data", fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer)
                            TextButton(onClick = { viewModel.load() }) { Text("Coba lagi") }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatCard("Batch",        totalBatch.toString(),    "batch",   Modifier.weight(1f))
                        StatCard("PCS Berhasil", totalBerhasil.toString(), "pcs",     Modifier.weight(1f))
                        StatCard("PCS Reject",   totalReject.toString(),   "pcs",
                            modifier = Modifier.weight(1f),
                            highlight = totalReject > 0
                        )
                    }
                    if (stageSummaries.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        WorkStageSummaryTable(stageSummaries)
                    }
                }
            }

            // Entry list
            if (!isLoading && error == null) {
                if (entries.isEmpty()) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Belum ada pekerjaan selesai\npada periode ini",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                } else {
                    item {
                        Text(
                            "Riwayat (${entries.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(entries) { entry ->
                        HasilKerjaEntryCard(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick  = onClick,
        label    = { Text(label, fontSize = 12.sp) }
    )
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) MaterialTheme.colorScheme.errorContainer
                             else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                color = if (highlight) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface)
            Text(unit, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class WorkStageSummary(
    val label: String,
    val batch: Int,
    val berhasil: Int,
    val reject: Int
)

@Composable
private fun WorkStageSummaryTable(items: List<WorkStageSummary>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Ringkasan hasil kerja",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Proses", modifier = Modifier.weight(1.2f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Batch", modifier = Modifier.weight(0.7f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Berhasil", modifier = Modifier.weight(0.9f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Reject", modifier = Modifier.weight(0.7f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(item.label, modifier = Modifier.weight(1.2f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text(item.batch.toString(), modifier = Modifier.weight(0.7f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${item.berhasil} pcs", modifier = Modifier.weight(0.9f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${item.reject} pcs",
                        modifier = Modifier.weight(0.7f),
                        fontSize = 12.sp,
                        color = if (item.reject > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HasilKerjaEntryCard(entry: HasilKerjaEntry) {
    val hexCodes: List<String> = when {
        !entry.kodeHexList.isNullOrBlank() ->
            entry.kodeHexList.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        !entry.kodeHexWarna.isNullOrBlank() -> listOf(entry.kodeHexWarna)
        else -> emptyList()
    }
    val colors = hexCodes.map { hex ->
        try { Color(android.graphics.Color.parseColor(hex)) } catch (e: Exception) { Color.Gray }
    }
    val statusLabel = statusLabel(entry.statusDari, entry.statusKe)
    val ukuranBerhasil = entry.detailUkuran.filter { it.jumlah_pcs > 0 }
    val ukuranReject = entry.detailReject.filter { it.jumlah_pcs > 0 }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    colors.forEach { color ->
                        Box(
                            Modifier.size(10.dp).clip(CircleShape)
                                .background(color)
                                .border(0.5.dp, Color.Black.copy(alpha = 0.15f), CircleShape)
                        )
                    }
                    Text(entry.namaModel, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        statusLabel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            if (!entry.namaWarna.isNullOrBlank()) {
                Text(
                    entry.namaWarna,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            if (entry.rejectAttribusi != null && entry.pcsReject > 0 && entry.pcsBerhasil == 0) {
                Text(
                    "Cacat ${entry.rejectAttribusi.divisi} (Temuan Steam)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            if (ukuranBerhasil.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                SizeBreakdown(
                    label = "Ukuran dikerjakan",
                    items = ukuranBerhasil,
                    isError = false
                )
            }

            if (entry.pcsReject > 0 && ukuranReject.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SizeBreakdown(
                    label = "Ukuran reject",
                    items = ukuranReject,
                    isError = true
                )
            }

            WorkerBadges(entry)

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column {
                    Text("PCS Berhasil", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${entry.pcsBerhasil} pcs", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                if (entry.pcsReject > 0) {
                    Column {
                        Text("Reject", fontSize = 11.sp, color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f))
                        Text("${entry.pcsReject} pcs", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                if (entry.timestamp != null) {
                    Text(
                        entry.timestamp.toFormattedDateTime(),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SizeBreakdown(
    label: String,
    items: List<com.yoki.zarqaproduction.data.model.DetailUkuran>,
    isError: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            fontSize = 11.sp,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items.sortedBy { it.ukuran }.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isError) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        "${item.ukuran} x ${item.jumlah_pcs}",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkerBadges(entry: HasilKerjaEntry) {
    val workers = listOfNotNull(
        entry.namaCutting?.takeIf { it.isNotBlank() }?.let { "Cutting: $it" },
        entry.namaJahit?.takeIf { it.isNotBlank() }?.let { "Jahit: $it" },
        entry.namaSteam?.takeIf { it.isNotBlank() }?.let { "Steam: $it" }
    )
    if (workers.isEmpty()) return

    Spacer(Modifier.height(10.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        workers.forEach { worker ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            ) {
                Text(
                    worker,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

private fun statusLabel(dari: String, ke: String): String = when {
    ke == "CUTTING_DONE"      -> "Cutting Selesai"
    ke == "JAHIT_DONE"        -> "Jahit Selesai"
    ke == "STEAM_DONE"        -> "Steam Selesai"
    ke == "CUTTING_IN_PROGRESS" -> "Mulai Cutting"
    ke == "JAHIT_IN_PROGRESS"   -> "Mulai Jahit"
    ke == "STEAM_IN_PROGRESS"   -> "Mulai Steam"
    ke == "COMPLETED"           -> "Selesai"
    else -> ke.replace("_", " ")
}

private fun formatDate(date: LocalDate): String {
    val months = listOf("Jan","Feb","Mar","Apr","Mei","Jun","Jul","Agu","Sep","Okt","Nov","Des")
    return "${date.dayOfMonth} ${months[date.monthValue - 1]}"
}
