@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.yoki.zarqaproduction.ui.worker.steam

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yoki.zarqaproduction.data.model.PekerjaanSteam
import com.yoki.zarqaproduction.data.model.SteamProduct
import com.yoki.zarqaproduction.data.model.WarnaTersedia

@Stable
internal class SteamFormState(
    isHijab: Boolean = false,
    productId: String = "",
    warna: WarnaTersedia? = null,
    ukuran: String = "",
    pcs: String = "",
    catatan: String = ""
) {
    var isHijab by mutableStateOf(isHijab)
        private set
    var productId by mutableStateOf(productId)
        private set
    var warna by mutableStateOf(warna)
    var ukuran by mutableStateOf(ukuran)
    var pcs by mutableStateOf(pcs)
    var catatan by mutableStateOf(catatan)

    val jumlah: Int get() = pcs.toIntOrNull() ?: 0

    fun pilihJenis(hijab: Boolean) {
        if (hijab == isHijab) return
        isHijab = hijab
        productId = ""
        warna = null
        ukuran = ""
    }

    fun pilihProduk(product: SteamProduct) {
        if (product.id == productId) return
        productId = product.id
        warna = null
        ukuran = product.ukuran.singleOrNull().orEmpty()
    }

    fun reset() {
        productId = ""
        warna = null
        ukuran = ""
        pcs = ""
        catatan = ""
    }

    /** Apa yang masih kurang, atau null bila siap disimpan. */
    fun kekurangan(product: SteamProduct?): String? = when {
        product == null -> "Pilih model dulu"
        isHijab && product.warna.isNotEmpty() && warna == null -> "Pilih warna dulu"
        !isHijab && ukuran.isBlank() -> "Pilih ukuran dulu"
        jumlah <= 0 -> "Isi jumlah pcs"
        else -> null
    }

    fun toInput(product: SteamProduct) =
        SteamInput(product, warna, if (isHijab) "All Size" else ukuran, jumlah, catatan)

    companion object {
        val Saver = listSaver<SteamFormState, String>(
            save = {
                listOf(
                    it.isHijab.toString(), it.productId, it.warna?.warna_id.orEmpty(),
                    it.warna?.nama_warna.orEmpty(), it.warna?.kode_hex.orEmpty(),
                    it.ukuran, it.pcs, it.catatan
                )
            },
            restore = {
                val warna = if (it[2].isBlank() && it[3].isBlank()) null else WarnaTersedia(it[2], it[3], it[4])
                SteamFormState(it[0].toBoolean(), it[1], warna, it[5], it[6], it[7])
            }
        )

        fun from(job: PekerjaanSteam): SteamFormState {
            val warna = if (job.warna_id.isNullOrBlank() && job.nama_warna.isNullOrBlank()) null
            else WarnaTersedia(job.warna_id.orEmpty(), job.nama_warna.orEmpty(), job.kode_hex_warna.orEmpty())
            return SteamFormState(
                job.jenis_produk == "hijab", job.model_id, warna, job.ukuran,
                job.pcs.toString(), job.catatan.orEmpty()
            )
        }
    }
}

@Composable
internal fun rememberSteamFormState() = rememberSaveable(saver = SteamFormState.Saver) { SteamFormState() }

@Composable
internal fun SteamFormFields(
    state: SteamFormState,
    products: List<SteamProduct>,
    selected: SteamProduct?,
    enabled: Boolean
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showNote by rememberSaveable { mutableStateOf(false) }
    val pilihan = products.filter { it.isHijab == state.isHijab }
    val jenis = if (state.isHijab) "hijab" else "baju"

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false to "Baju", true to "Hijab").forEachIndexed { index, (hijab, label) ->
                SegmentedButton(
                    selected = state.isHijab == hijab,
                    onClick = { state.pilihJenis(hijab) },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(index, 2)
                ) { Text(label) }
            }
        }

        Field("Model $jenis") {
            OutlinedButton(
                onClick = { showPicker = true },
                enabled = enabled && pilihan.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(
                    selected?.nama ?: "Pilih model $jenis",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null)
            }
            if (pilihan.isEmpty()) {
                Text(
                    "Belum ada model $jenis aktif. Minta admin menambahkannya di web.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (selected != null && selected.warna.isNotEmpty()) {
            Field(if (state.isHijab) "Warna" else "Warna (boleh dikosongkan)") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    selected.warna.forEach { warna ->
                        val dipilih = state.warna?.warna_id == warna.warna_id
                        FilterChip(
                            selected = dipilih,
                            enabled = enabled,
                            onClick = { state.warna = if (dipilih) null else warna },
                            label = { Text(warna.nama_warna) },
                            leadingIcon = { WarnaDot(warna.kode_hex) }
                        )
                    }
                }
            }
        }

        if (selected != null && !state.isHijab) {
            Field("Ukuran") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    selected.ukuran.forEach { ukuran ->
                        FilterChip(
                            selected = state.ukuran == ukuran,
                            enabled = enabled,
                            onClick = { state.ukuran = ukuran },
                            label = { Text(ukuran) }
                        )
                    }
                }
            }
        }

        Field("Jumlah pcs") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(
                    onClick = { state.pcs = (state.jumlah - 1).coerceAtLeast(0).toString() },
                    enabled = enabled && state.jumlah > 0,
                    modifier = Modifier.size(56.dp)
                ) { Icon(Icons.Outlined.Remove, contentDescription = "Kurangi satu") }
                OutlinedTextField(
                    value = state.pcs,
                    onValueChange = { state.pcs = it.filter(Char::isDigit).take(5) },
                    enabled = enabled,
                    placeholder = { Text("0", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.Bold),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(
                    onClick = { state.pcs = (state.jumlah + 1).toString() },
                    enabled = enabled,
                    modifier = Modifier.size(56.dp)
                ) { Icon(Icons.Outlined.Add, contentDescription = "Tambah satu") }
            }
        }

        if (showNote || state.catatan.isNotBlank()) {
            OutlinedTextField(
                value = state.catatan,
                onValueChange = { state.catatan = it },
                enabled = enabled,
                label = { Text("Catatan") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            TextButton(onClick = { showNote = true }, enabled = enabled) { Text("Tambah catatan") }
        }
    }

    if (showPicker) {
        ProductSheet(
            title = "Pilih model $jenis",
            products = pilihan,
            onPick = { state.pilihProduk(it); showPicker = false },
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun ProductSheet(
    title: String,
    products: List<SteamProduct>,
    onPick: (SteamProduct) -> Unit,
    onDismiss: () -> Unit
) {
    var cari by rememberSaveable { mutableStateOf("") }
    val hasil = products.filter { it.nama.contains(cari.trim(), ignoreCase = true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
        if (products.size > 8) {
            OutlinedTextField(
                value = cari,
                onValueChange = { cari = it },
                placeholder = { Text("Cari nama model") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
            )
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(hasil, key = { it.id }) { product ->
                Text(
                    product.nama,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().clickable { onPick(product) }.padding(horizontal = 24.dp, vertical = 16.dp)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (hasil.isEmpty()) item { Text("Tidak ada model dengan nama itu.", Modifier.padding(24.dp)) }
        }
    }
}
