@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.yoki.zarqaproduction.ui.worker.scan

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yoki.zarqaproduction.R
import com.yoki.zarqaproduction.data.scan.BarisScan
import com.yoki.zarqaproduction.data.scan.PembacaScanner
import com.yoki.zarqaproduction.data.scan.StatusScan
import com.yoki.zarqaproduction.ui.common.ZqCard
import com.yoki.zarqaproduction.ui.worker.WorkerActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAMPIL = 50

/** `aktif` = tab ini sedang terbuka; di tab lain ketikan scanner tidak boleh mengubah stok. */
@Composable
fun ScanTab(namaPetugas: String, aktif: Boolean, viewModel: ScanViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? WorkerActivity
    val view = LocalView.current
    val nama by rememberUpdatedState(namaPetugas)

    DisposableEffect(activity, aktif) {
        val pembaca = PembacaScanner { viewModel.scan(it, nama) }
        if (aktif) {
            activity?.penerimaTombol = pembaca::terima
            view.keepScreenOn = true
        }
        onDispose {
            if (aktif) {
                activity?.penerimaTombol = null
                view.keepScreenOn = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ModeScan.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { viewModel.pilihMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, ModeScan.entries.size)
                    ) { Text(mode.label) }
                }
            }
        }
        if (state.mode == ModeScan.KELUAR) item { PilihTujuan(state, viewModel::pilihTujuan, viewModel::ubahHijabSatuan) }
        item { HasilTerakhir(state) }
        item { KetikKode { viewModel.scan(it, nama) } }
        state.galatBatal?.let { galat ->
            item { Text(galat, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
        if (state.rows.isNotEmpty()) {
            item { Text("Scan hari ini di HP ini", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            items(state.rows.take(TAMPIL), key = { it.id }) { baris ->
                BarisRiwayat(baris, bisaBatal = state.menunggu == 0) { viewModel.batalkan(baris, nama) }
            }
        }
    }
}

@Composable
private fun PilihTujuan(state: ScanUiState, onPilih: (String) -> Unit, onHijabSatuan: (Boolean) -> Unit) {
    ZqCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tujuan pengiriman", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.kanal.forEach { kanal ->
                    FilterChip(
                        selected = state.tujuan == kanal,
                        onClick = { onPilih(kanal) },
                        label = { Text(kanal, Modifier.padding(vertical = 10.dp)) },
                        leadingIcon = logoKanal(kanal)?.let { logo ->
                            { Image(painterResource(logo), contentDescription = null, Modifier.size(24.dp).clip(RoundedCornerShape(5.dp))) }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
            if (state.tujuan != null) {
                Row(
                    Modifier.fillMaxWidth().toggleable(state.hijabSatuan, role = Role.Checkbox, onValueChange = onHijabSatuan).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(checked = state.hijabSatuan, onCheckedChange = null)
                    Text("Hijab satuan (dijual tanpa baju)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun HasilTerakhir(state: ScanUiState) {
    val warna = MaterialTheme.colorScheme
    val terakhir = state.rows.firstOrNull()
    val belumPilih = state.mode == ModeScan.KELUAR && state.tujuan == null
    val gagal = state.lambat || (state.menunggu == 0 && !belumPilih && terakhir?.status == StatusScan.GAGAL)
    val (judul, detail) = when {
        state.lambat -> "Koneksi lambat" to "Scan belum tersimpan. Berhenti scan dan tunggu sampai muncul hasilnya."
        state.menunggu > 0 -> "Menyimpan..." to if (state.menunggu > 1) "${state.menunggu} scan menunggu" else ""
        belumPilih -> "Pilih tujuan dulu" to "Scan baju, lalu hijabnya kalau dijual satu set."
        terakhir == null -> "Siap scan" to "Arahkan scanner ke label. Setiap scan mengubah stok 1 pcs."
        terakhir.status == StatusScan.BATAL -> terakhir.judul to "Dibatalkan"
        else -> terakhir.judul to terakhir.detail
    }
    ZqCard(color = if (gagal) warna.errorContainer else if (belumPilih) warna.tertiaryContainer else warna.surface) {
        val isi = if (gagal) warna.onErrorContainer else if (belumPilih) warna.onTertiaryContainer else warna.onSurface
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Assertive }) {
                Text(judul, color = isi, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (detail.isNotBlank()) Text(detail, color = isi, style = MaterialTheme.typography.bodyMedium)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${state.jumlah}", color = isi, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("pcs", color = isi, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Cadangan kalau labelnya rusak atau scanner tidak ada. */
@Composable
private fun KetikKode(onKirim: (String) -> Unit) {
    var teks by remember { mutableStateOf("") }
    val kirim = { onKirim(teks); teks = "" }
    OutlinedTextField(
        value = teks,
        onValueChange = { teks = it },
        label = { Text("Label rusak? Ketik kodenya") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { kirim() }),
        trailingIcon = { TextButton(onClick = kirim, enabled = teks.isNotBlank()) { Text("Catat") } },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun BarisRiwayat(baris: BarisScan, bisaBatal: Boolean, onBatal: () -> Unit) {
    val redup = MaterialTheme.colorScheme.onSurfaceVariant
    ZqCard {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val batal = baris.status == StatusScan.BATAL
                Text(
                    baris.judul,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (batal) redup else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (batal) TextDecoration.LineThrough else null
                )
                Text(
                    "${SimpleDateFormat("HH.mm.ss", Locale.US).format(Date(baris.waktu))} · ${if (batal) "Dibatalkan" else baris.detail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (baris.status == StatusScan.GAGAL) MaterialTheme.colorScheme.error else redup
                )
            }
            if (baris.status == StatusScan.OK) TextButton(onClick = onBatal, enabled = bisaBatal) { Text("Batalkan") }
        }
    }
}

private fun logoKanal(nama: String): Int? = with(nama.lowercase()) {
    when {
        "shopee" in this -> R.drawable.kanal_shopee
        "tiktok" in this -> R.drawable.kanal_tiktok
        "lazada" in this -> R.drawable.kanal_lazada
        "tokopedia" in this -> R.drawable.kanal_tokopedia
        else -> null
    }
}
