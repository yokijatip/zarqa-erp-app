package com.yoki.zarqaproduction.ui.worker.admin

import com.yoki.zarqaproduction.data.model.kode
import com.yoki.zarqaproduction.data.model.namaDenganWarna
import com.yoki.zarqaproduction.ui.common.ZqCard
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.KainDigunakan
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.StokKain

private data class PembagianKainInput(
    val kainId: String = "",
    val jumlahStr: String = "",
    val yardPerPcsStr: String = ""
)

private data class PembagianKainEstimasi(
    val nama: String,
    val warna: String?,
    val pcs: Int,
    val sisa: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PembagianKainCuttingTab(
    batches: List<BatchProduksi>,
    modelList: List<ModelBaju>,
    stokKainList: List<StokKain>,
    isLoading: Boolean,
    isSubmitting: Boolean,
    onRefresh: () -> Unit,
    onSubmit: (BatchProduksi, List<DetailUkuran>, List<KainDigunakan>, String?) -> Unit
) {
    val pendingBatches = remember(batches) {
        batches.distinctBy { it.id }
            .filter { it.status == "PENDING_KAIN" }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
    }
    var selectedBatchId by rememberSaveable { mutableStateOf("") }
    var batchExpanded by remember { mutableStateOf(false) }
    val selectedBatch = pendingBatches.find { it.id == selectedBatchId }
    val selectedModel = modelList.find { it.id == selectedBatch?.model_id }
    var selectedUkuran by rememberSaveable { mutableStateOf("") }
    var catatan by rememberSaveable { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    val kainInputs = remember { mutableStateMapOf<Int, PembagianKainInput>() }

    LaunchedEffect(selectedBatchId) {
        selectedUkuran = selectedBatch?.detail_ukuran?.firstOrNull()?.ukuran.orEmpty()
        kainInputs.clear()
        if (selectedBatchId.isNotBlank()) {
            kainInputs[0] = PembagianKainInput(
                yardPerPcsStr = defaultYardText(selectedModel, selectedUkuran)
            )
        }
    }

    val defaultYardPerPcsText = defaultYardText(selectedModel, selectedUkuran)
    val orderedKeys = kainInputs.keys.sorted()
    val estimasiPerKain = orderedKeys.mapNotNull { key ->
        val input = kainInputs[key] ?: return@mapNotNull null
        val kain = stokKainList.find { it.id == input.kainId } ?: return@mapNotNull null
        val jumlah = parsePembagianDecimal(input.jumlahStr)
        val ratio = parsePembagianDecimal(input.yardPerPcsStr.ifBlank { defaultYardPerPcsText })
        if (jumlah <= 0.0 || ratio <= 0.0) return@mapNotNull null
        val pcs = kotlin.math.floor(jumlah / ratio).toInt()
        PembagianKainEstimasi(kain.nama_kain, kain.nama_warna, pcs, jumlah - pcs * ratio)
    }
    val estimasiJadi = estimasiPerKain.minOfOrNull { it.pcs } ?: 0

    PullToRefreshBox(isRefreshing = isLoading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Pembagian Kain", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Isi data kain saat bahan sudah benar-benar dibagikan. Setelah disimpan, batch masuk antrean cutting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExposedDropdownMenuBox(expanded = batchExpanded, onExpandedChange = { batchExpanded = it }) {
                        OutlinedTextField(
                            value = selectedBatch?.let { batch ->
                                val cuttingName = batch.penugasan?.cutting?.nama?.takeIf { it.isNotBlank() } ?: "Belum ditugaskan"
                                "${batch.kode()} - ${batch.nama_model} - ${batch.nama_warna.orEmpty()} - $cuttingName"
                            }.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Batch menunggu kain") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(batchExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = batchExpanded, onDismissRequest = { batchExpanded = false }) {
                            if (pendingBatches.isEmpty()) {
                                DropdownMenuItem(text = { Text("Tidak ada batch menunggu kain") }, onClick = { batchExpanded = false })
                            }
                            pendingBatches.forEach { batch ->
                                DropdownMenuItem(
                                    text = {                                        Column {
                                            val cuttingName = batch.penugasan?.cutting?.nama?.takeIf { it.isNotBlank() } ?: "Belum ditugaskan"
                                            Text(batch.nama_model, fontWeight = FontWeight.SemiBold)
                                            Text(batch.kode(), fontSize = 12.sp)
                                            Text("${batch.nama_warna.orEmpty()} - ${batch.detail_ukuran.firstOrNull()?.ukuran.orEmpty()}", fontSize = 12.sp)
                                            Text("Cutting: $cuttingName", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                        }
                                    },
                                    onClick = {
                                        selectedBatchId = batch.id
                                        formError = null
                                        batchExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (selectedBatch != null) {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Kain Dibagikan", style = MaterialTheme.typography.labelLarge)
                            TextButton(onClick = {
                                val nextKey = ((kainInputs.keys.maxOrNull() ?: -1) + 1)
                                kainInputs[nextKey] = PembagianKainInput(yardPerPcsStr = defaultYardPerPcsText)
                            }) { Text("+ Tambah") }
                        }
                        orderedKeys.forEachIndexed { index, key ->
                            PembagianKainInputRow(
                                nomor = index + 1,
                                entry = kainInputs[key] ?: PembagianKainInput(),
                                stokKainList = stokKainList,
                                defaultYardPerPcsText = defaultYardPerPcsText,
                                onPick = { kain -> kainInputs[key] = (kainInputs[key] ?: PembagianKainInput()).copy(kainId = kain.id) },
                                onChangeJumlah = { jumlah -> kainInputs[key] = (kainInputs[key] ?: PembagianKainInput()).copy(jumlahStr = normalizePembagianDecimal(jumlah)) },
                                onChangeYardPerPcs = { yard -> kainInputs[key] = (kainInputs[key] ?: PembagianKainInput()).copy(yardPerPcsStr = normalizePembagianDecimal(yard)) },
                                onRemove = { if (kainInputs.size > 1) kainInputs.remove(key) }
                            )
                        }
                    }
                }

                ZqCard(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Estimasi Jadi", style = MaterialTheme.typography.labelLarge)
                        Text("$estimasiJadi pcs", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        estimasiPerKain.forEach { est ->
                            Text(
                                "${est.nama}${est.warna?.let { " - $it" } ?: ""}: ${est.pcs} pcs, sisa ${formatPembagianDouble(est.sisa)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = catatan,
                            onValueChange = { catatan = it },
                            label = { Text("Catatan") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (formError != null) {
                    Text(formError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Button(
                    enabled = !isSubmitting,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    onClick = {
                        if (selectedUkuran.isBlank()) { formError = "Ukuran batch tidak valid"; return@Button }
                        if (estimasiJadi <= 0 || estimasiPerKain.size != orderedKeys.size) {
                            formError = "Lengkapi kain, jumlah dipakai, dan yard per pcs"
                            return@Button
                        }
                        val kainDigunakan = orderedKeys.map { key ->
                            val input = kainInputs[key] ?: PembagianKainInput()
                            val kain = stokKainList.find { it.id == input.kainId }
                            val jumlah = parsePembagianDecimal(input.jumlahStr)
                            if (kain == null || jumlah <= 0.0) {
                                formError = "Lengkapi semua baris kain"
                                return@Button
                            }
                            if (jumlah > kain.stok_tersedia) {
                                formError = "Stok ${kain.nama_kain} ${kain.nama_warna.orEmpty()} tidak cukup"
                                return@Button
                            }
                            KainDigunakan(kain.id, kain.namaDenganWarna(), kain.satuan, jumlah)
                        }
                        onSubmit(
                            selectedBatch,
                            listOf(DetailUkuran(selectedUkuran, estimasiJadi)),
                            kainDigunakan,
                            catatan.ifBlank { null }
                        )
                        selectedBatchId = ""
                        kainInputs.clear()
                        catatan = ""
                        formError = null
                    }
                ) {
                    if (isSubmitting) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("Simpan Pembagian Kain")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PembagianKainInputRow(
    nomor: Int,
    entry: PembagianKainInput,
    stokKainList: List<StokKain>,
    defaultYardPerPcsText: String,
    onPick: (StokKain) -> Unit,
    onChangeJumlah: (String) -> Unit,
    onChangeYardPerPcs: (String) -> Unit,
    onRemove: () -> Unit
) {
    var jenisExpanded by remember { mutableStateOf(false) }
    var warnaExpanded by remember { mutableStateOf(false) }
    val selectedKain = stokKainList.find { it.id == entry.kainId }
    val selectedJenis = selectedKain?.nama_kain.orEmpty()
    val jenisOptions = stokKainList.map { it.nama_kain }.filter { it.isNotBlank() }.distinct().sorted()
    val warnaOptions = stokKainList.filter { it.nama_kain == selectedJenis }.sortedBy { it.nama_warna.orEmpty() }
    val jumlah = parsePembagianDecimal(entry.jumlahStr)
    val yardPerPcs = parsePembagianDecimal(entry.yardPerPcsStr)
    val pcs = if (jumlah > 0.0 && yardPerPcs > 0.0) kotlin.math.floor(jumlah / yardPerPcs).toInt() else null

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Kain #$nomor", style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = onRemove) { Text("Hapus") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = jenisExpanded, onExpandedChange = { jenisExpanded = it }, modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = selectedJenis,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text("Jenis") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(jenisExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = jenisExpanded, onDismissRequest = { jenisExpanded = false }) {
                        jenisOptions.forEach { jenis ->
                            DropdownMenuItem(
                                text = { Text(jenis) },
                                onClick = {
                                    stokKainList.filter { it.nama_kain == jenis }.maxByOrNull { it.stok_tersedia }?.let(onPick)
                                    jenisExpanded = false
                                }
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = warnaExpanded, onExpandedChange = { warnaExpanded = it && selectedJenis.isNotBlank() }, modifier = Modifier.weight(1f)) {
                    OutlinedTextField(
                        value = selectedKain?.nama_warna.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        enabled = selectedJenis.isNotBlank(),
                        label = { Text("Warna") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(warnaExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = warnaExpanded, onDismissRequest = { warnaExpanded = false }) {
                        warnaOptions.forEach { kain ->
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        kain.kode_hex_warna?.takeIf { it.isNotBlank() }?.let {
                                            Box(modifier = Modifier.size(10.dp).background(parsePembagianHex(it), CircleShape))
                                        }
                                        Text(kain.nama_warna ?: "-")
                                        Spacer(modifier = Modifier.weight(1f))
                                        Text("${formatPembagianDouble(kain.stok_tersedia)} ${kain.satuan}", fontSize = 12.sp)
                                    }
                                },
                                onClick = {
                                    onPick(kain)
                                    warnaExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = entry.jumlahStr,
                    onValueChange = onChangeJumlah,
                    label = { Text("Dipakai") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = entry.yardPerPcsStr,
                    onValueChange = onChangeYardPerPcs,
                    label = { Text("Yard/pcs") },
                    placeholder = { Text(defaultYardPerPcsText.ifBlank { "2.4" }) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            pcs?.let {
                Text("Estimasi $it pcs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun defaultYardText(model: ModelBaju?, ukuran: String): String {
    return model?.kebutuhan_yard_per_pcs?.get(ukuran)
        ?.takeIf { it > 0.0 }
        ?.let { formatPembagianDouble(it) }
        .orEmpty()
}

private fun formatPembagianDouble(value: Double): String =
    java.text.DecimalFormat("#,##0.#", java.text.DecimalFormatSymbols(java.util.Locale.forLanguageTag("id-ID")))
        .format(
            java.math.BigDecimal.valueOf(value)
                .setScale(1, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros()
        )

private fun parsePembagianDecimal(value: String): Double =
    value.trim().replace(',', '.').toDoubleOrNull() ?: 0.0

private fun normalizePembagianDecimal(value: String): String =
    value.replace(',', '.')

private fun parsePembagianHex(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)
