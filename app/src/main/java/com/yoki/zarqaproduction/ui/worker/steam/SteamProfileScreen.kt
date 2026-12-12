@file:OptIn(ExperimentalMaterial3Api::class)

package com.yoki.zarqaproduction.ui.worker.steam

import com.yoki.zarqaproduction.ui.common.ZqCard
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.data.model.SteamDashboard
import com.yoki.zarqaproduction.data.model.SteamDay
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.ui.theme.zqIndigoCard
import com.yoki.zarqaproduction.ui.worker.WorkerActivity
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import com.yoki.zarqaproduction.data.repository.AuthRepository
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material.icons.outlined.DateRange

private enum class Kelompok(val label: String) { HARIAN("Harian"), MINGGUAN("Mingguan"), BULANAN("Bulanan") }

private data class Periode(val label: String, val pcs: Int, val earnings: Double)

/** Gabungkan per hari, minggu (mulai Minggu, sama dengan web), atau bulan. */
private fun kelompokkan(days: List<SteamDay>, kelompok: Kelompok): List<Periode> =
    days.groupBy {
        when (kelompok) {
            Kelompok.HARIAN -> it.date
            Kelompok.MINGGUAN -> it.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
            Kelompok.BULANAN -> it.date.withDayOfMonth(1)
        }
    }.toSortedMap(reverseOrder()).map { (awal, list) ->
        val label = when (kelompok) {
            Kelompok.HARIAN -> formatHari(awal)
            Kelompok.MINGGUAN -> "${formatTanggal(awal)} - ${formatTanggal(awal.plusDays(6))}"
            Kelompok.BULANAN -> formatBulan(awal)
        }
        Periode(label, list.sumOf { it.pcs }, list.sumOf { it.earnings })
    }

@Composable
internal fun SteamProfileScreen(
    userProfile: UserProfile,
    dashboard: SteamDashboard,
    onBack: () -> Unit,
    onOpenHasilKerja: () -> Unit
) {
    val context = LocalContext.current
    var kelompok by rememberSaveable { mutableStateOf(Kelompok.HARIAN) }
    // Rentang disimpan sebagai epoch day; awal = bulan berjalan.
    var dari by rememberSaveable { mutableLongStateOf(LocalDate.now().withDayOfMonth(1).toEpochDay()) }
    var sampai by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var pilihTanggal by rememberSaveable { mutableStateOf(false) }
    // Dari intent hanya ada nama dan role; data diri diambil dari dokumen user.
    val profil by produceState(userProfile, userProfile.uid) {
        val lengkap = AuthRepository().getUserProfile(userProfile.uid)
        if (lengkap.name.isNotBlank()) value = lengkap
    }
    val terfilter = dashboard.days.filter { it.date.toEpochDay() in dari..sampai }
    val periode = kelompokkan(terfilter, kelompok)
    var konfirmasiKeluar by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Profil", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(profil.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        listOfNotNull("Tukang steam", profil.kode_karyawan?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item { TotalCard(dashboard) }
            if (dashboard.unpricedPcs > 0) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "${dashboard.unpricedPcs} pcs belum punya tarif, jadi rupiahnya belum ikut dihitung. Hubungi owner.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            item { Judul("Performa") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pilihTanggal = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("${formatTanggal(LocalDate.ofEpochDay(dari))} - ${formatTanggal(LocalDate.ofEpochDay(sampai))}")
                    }
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        Kelompok.entries.forEachIndexed { index, pilihan ->
                            SegmentedButton(
                                selected = kelompok == pilihan,
                                onClick = { kelompok = pilihan },
                                shape = SegmentedButtonDefaults.itemShape(index, Kelompok.entries.size)
                            ) { Text(pilihan.label) }
                        }
                    }
                }
            }
            item {
                ZqCard {
                    AmountRow("Total periode ini", terfilter.sumOf { it.pcs }, terfilter.sumOf { it.earnings })
                }
            }
            item {
                if (periode.isEmpty()) {
                    Text("Tidak ada pekerjaan di rentang tanggal ini.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    ZqCard {
                        periode.forEachIndexed { index, item ->
                            if (index > 0) Garis()
                            AmountRow(item.label, item.pcs, item.earnings)
                        }
                    }
                }
            }

            val dataDiri = listOf(
                "Email" to profil.email,
                "No. HP" to profil.no_hp,
                "Alamat" to profil.alamat,
                "Divisi" to profil.divisi,
                "Tanggal masuk" to profil.tanggal_masuk,
                "Status kerja" to profil.status_kerja,
                "Kontak darurat" to profil.kontak_darurat
            ).filter { !it.second.isNullOrBlank() }
            if (dataDiri.isNotEmpty()) {
                item { Judul("Data diri") }
                item {
                    ZqCard {
                        dataDiri.forEachIndexed { index, (label, value) ->
                            if (index > 0) Garis()
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(value.orEmpty())
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenHasilKerja, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("Riwayat kerja lengkap")
                    }
                    TextButton(onClick = { konfirmasiKeluar = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("Keluar akun")
                    }
                }
            }
        }
    }

    if (pilihTanggal) {
        DialogRentang(
            dari = dari,
            sampai = sampai,
            onDismiss = { pilihTanggal = false },
            onPilih = { awal, akhir -> dari = awal; sampai = akhir; pilihTanggal = false }
        )
    }

    if (konfirmasiKeluar) {
        AlertDialog(
            onDismissRequest = { konfirmasiKeluar = false },
            title = { Text("Keluar akun?") },
            text = { Text("Anda perlu login lagi untuk mencatat pekerjaan.") },
            dismissButton = { TextButton(onClick = { konfirmasiKeluar = false }) { Text("Batal") } },
            confirmButton = {
                TextButton(onClick = {
                    Firebase.auth.signOut()
                    (context as? WorkerActivity)?.finish()
                }) { Text("Keluar") }
            }
        )
    }
}

@Composable
private fun TotalCard(dashboard: SteamDashboard) {
    val soft = Color.White.copy(alpha = 0.75f)
    Surface(color = zqIndigoCard(), contentColor = Color.White, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text("Total semua pendapatan", style = MaterialTheme.typography.labelLarge, color = soft)
            Text(formatRupiah(dashboard.totalEarnings), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("${dashboard.totalPcs} pcs sejak pertama dicatat", style = MaterialTheme.typography.bodySmall, color = soft)
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = 0.2f))
            Text("Belum dibayar: ${formatRupiah(dashboard.unpaidEarnings)} (${dashboard.unpaidPcs} pcs)", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** DateRangePicker memakai milidetik UTC tengah malam. */
@Composable
private fun DialogRentang(dari: Long, sampai: Long, onDismiss: () -> Unit, onPilih: (Long, Long) -> Unit) {
    val sehari = 86_400_000L
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = dari * sehari,
        initialSelectedEndDateMillis = sampai * sehari
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val awal = state.selectedStartDateMillis ?: return@TextButton
                    val akhir = state.selectedEndDateMillis ?: awal
                    onPilih(awal / sehari, akhir / sehari)
                }
            ) { Text("Tampilkan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    ) {
        DateRangePicker(
            state = state,
            title = { Text("Pilih rentang tanggal", Modifier.padding(start = 24.dp, top = 16.dp)) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AmountRow(label: String, pcs: Int, amount: Double) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.Medium)
            Text("$pcs pcs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(formatRupiah(amount), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Judul(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Garis() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
