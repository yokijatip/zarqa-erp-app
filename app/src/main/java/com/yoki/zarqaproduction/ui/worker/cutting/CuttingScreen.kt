package com.yoki.zarqaproduction.ui.worker.cutting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.KainDigunakan
import com.yoki.zarqaproduction.data.model.StokKain
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.ui.common.BatchCard
import com.yoki.zarqaproduction.ui.worker.WorkerActivity
import kotlinx.coroutines.launch

/** Input satu baris kain di bottom sheet: pilih dari stok + jumlah (yard/kg). */
data class KainTerpilih(
    val kain_id: String = "",
    val nama_kain: String = "",
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val satuan: String = "yard",
    val jumlahStr: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuttingScreen(
    userProfile: UserProfile,
    unreadCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onOpenHasilKerja: () -> Unit = {},
    viewModel: CuttingViewModel = viewModel()
) {
    val batches by viewModel.batches.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Dialog konfirmasi "Mulai Cutting"
    var batchToStart by remember { mutableStateOf<BatchProduksi?>(null) }

    // BottomSheet "Selesai & Input"
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var batchToFinish by remember { mutableStateOf<BatchProduksi?>(null) }
    val keJahitPerUkuran = remember { mutableStateMapOf<String, String>() }
    var catatan by rememberSaveable { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    // Stok kain / pemilihan kain dipakai (multi-row)
    val stokKainList by viewModel.stokKain.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadStokKain() }
    val kainTerpilih = remember { mutableStateMapOf<Int, KainTerpilih>() }

    // Inisialisasi ViewModel dengan uid user
    LaunchedEffect(userProfile.uid) {
        viewModel.initialize(userProfile.uid)
    }

    // Inisialisasi hasil cutting per ukuran + kain dari batch saat batch baru dipilih
    LaunchedEffect(batchToFinish) {
        keJahitPerUkuran.clear()
        kainTerpilih.clear()
        val batch = batchToFinish ?: return@LaunchedEffect
        batch.detail_ukuran.forEach { detail ->
            keJahitPerUkuran[detail.ukuran] = detail.jumlah_pcs.toString()
        }
        // Pre-fill kain dari batch.kain_digunakan (kalau sudah pernah di-set)
        batch.kain_digunakan.forEachIndexed { i, k ->
            kainTerpilih[i] = KainTerpilih(
                kain_id = k.kain_id,
                nama_kain = k.nama_kain,
                satuan = k.satuan,
                jumlahStr = if (k.jumlah_dipakai > 0.0) k.jumlah_dipakai.toString() else ""
            )
        }
    }

    // Tampilkan error dari ViewModel sebagai Snackbar
    LaunchedEffect(error) {
        if (error != null) {
            snackbarHostState.showSnackbar(error!!)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Cutting")
                        Text(
                            text = userProfile.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                actions = {
                    IconButton(onClick = onOpenHasilKerja) {
                        Icon(Icons.Outlined.History, contentDescription = "Hasil Kerja")
                    }
                    IconButton(onClick = onOpenNotifications) {
                        BadgedBox(badge = {
                            if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) }
                        }) {
                            Icon(Icons.Outlined.Notifications, contentDescription = "Notifikasi")
                        }
                    }
                    IconButton(onClick = {
                        Firebase.auth.signOut()
                        (context as? WorkerActivity)?.finish()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout")
                    }
                }
            )
        }
    ) { innerPadding ->

        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = viewModel::loadBatches,
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!isLoading && batches.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier.fillParentMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tidak ada batch untuk diproses",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(batches, key = { it.id }) { batch ->
                        val isPending = batch.status == "PENDING_CUTTING"
                        BatchCard(
                            batch = batch,
                            primaryLabel = if (isPending) "Mulai Cutting" else "Selesai & Input",
                            onPrimaryAction = {
                                if (isPending) {
                                    batchToStart = batch
                                } else {
                                    catatan = ""
                                    inputError = null
                                    batchToFinish = batch
                                    scope.launch { bottomSheetState.show() }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // Dialog: konfirmasi Mulai Cutting
    batchToStart?.let { batch ->
        AlertDialog(
            onDismissRequest = { batchToStart = null },
            title = { Text("Mulai Cutting") },
            text = { Text("Mulai proses cutting untuk ${batch.nama_model}?") },
            confirmButton = {
                TextButton(onClick = {
                    batchToStart = null
                    viewModel.startCutting(
                        batchId  = batch.id,
                        uid      = userProfile.uid,
                        nama     = userProfile.name,
                        totalPcs = batch.total_pcs
                    ) { success ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (success) "Cutting dimulai!" else "Gagal memulai. Coba lagi."
                            )
                        }
                    }
                }) { Text("Mulai") }
            },
            dismissButton = {
                TextButton(onClick = { batchToStart = null }) { Text("Batal") }
            }
        )
    }

    // BottomSheet: input hasil Selesai Cutting
    if (batchToFinish != null) {
        ModalBottomSheet(
            onDismissRequest = { batchToFinish = null },
            sheetState = bottomSheetState,
            modifier = Modifier.imePadding()
        ) {
            val batch = batchToFinish!!
            val pcsBatas = batch.pcs_saat_ini ?: batch.total_pcs
            val needsSync = batch.pcs_saat_ini == null
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    text = "Laporan Hasil Cutting",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${batch.nama_model} · $pcsBatas pcs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (needsSync) {
                    Text(
                        text = "Data belum sinkron. Tarik refresh dulu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (batch.detail_ukuran.isNotEmpty()) {
                    Text(
                        text = "Hasil Cutting per Ukuran:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    batch.detail_ukuran.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { detail ->
                                OutlinedTextField(
                                    value = keJahitPerUkuran[detail.ukuran] ?: detail.jumlah_pcs.toString(),
                                    onValueChange = { keJahitPerUkuran[detail.ukuran] = it },
                                    label = { Text("Hasil ${detail.ukuran}") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                val totalHasil = batch.detail_ukuran.sumOf { keJahitPerUkuran[it.ukuran]?.toIntOrNull() ?: it.jumlah_pcs }
                val isOverflow = totalHasil < 0 || totalHasil > pcsBatas
                Text(
                    text = "Hasil Cutting: $totalHasil dari $pcsBatas pcs",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOverflow) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                if (inputError != null) {
                    Text(
                        text = inputError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Kain yang Dipakai",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (kainTerpilih.isEmpty()) {
                    Text(
                        text = "Belum ada kain dipilih. Klik tombol di bawah untuk menambah.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                kainTerpilih.keys.sorted().forEach { idx ->
                    val entry = kainTerpilih[idx]!!
                    val availableKain = stokKainList.filter { kain ->
                        kainTerpilih.entries.none { (i, e) -> i != idx && e.kain_id == kain.id }
                    }
                    KainInputRow(
                        entry = entry,
                        availableKain = availableKain,
                        onPick = { picked ->
                            kainTerpilih[idx] = entry.copy(
                                kain_id = picked.id,
                                nama_kain = picked.nama_kain,
                                nama_warna = picked.nama_warna,
                                kode_hex_warna = picked.kode_hex_warna,
                                satuan = picked.satuan
                            )
                        },
                        onChangeJumlah = { v -> kainTerpilih[idx] = entry.copy(jumlahStr = v) },
                        onRemove = { kainTerpilih.remove(idx) }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                OutlinedButton(
                    onClick = {
                        val nextIdx = (kainTerpilih.keys.maxOrNull() ?: -1) + 1
                        kainTerpilih[nextIdx] = KainTerpilih()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("+ Tambah Kain")
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan (opsional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = {
                        scope.launch { bottomSheetState.hide() }
                        batchToFinish = null
                    }) { Text("Batal") }

                    Spacer(modifier = Modifier.width(8.dp))

                    androidx.compose.material3.Button(enabled = !needsSync, onClick = {
                        val hasilCutting = batch.detail_ukuran.sumOf { keJahitPerUkuran[it.ukuran]?.toIntOrNull() ?: it.jumlah_pcs }
                        val detailKeJahit = batch.detail_ukuran.mapNotNull { d ->
                            val qty = keJahitPerUkuran[d.ukuran]?.toIntOrNull() ?: d.jumlah_pcs
                            if (qty > 0) DetailUkuran(d.ukuran, qty) else null
                        }
                        val detailReject = emptyList<DetailUkuran>()
                        val detailDisimpan = emptyList<DetailUkuran>()

                        when {
                            hasilCutting < 0 ->
                                inputError = "Nilai hasil cutting tidak boleh negatif"
                            hasilCutting > pcsBatas ->
                                inputError = "Hasil cutting ($hasilCutting) melebihi jumlah batch ($pcsBatas)"
                            else -> {
                                val batchId = batch.id
                                val kainDipakai = kainTerpilih.values
                                    .filter { it.kain_id.isNotBlank() && (it.jumlahStr.toDoubleOrNull() ?: 0.0) > 0.0 }
                                    .map {
                                        KainDigunakan(
                                            kain_id = it.kain_id,
                                            nama_kain = it.nama_kain,
                                            satuan = it.satuan,
                                            jumlah_dipakai = it.jumlahStr.toDoubleOrNull() ?: 0.0
                                        )
                                    }
                                scope.launch { bottomSheetState.hide() }
                                batchToFinish = null
                                viewModel.finishCutting(
                                    batchId            = batchId,
                                    uid                = userProfile.uid,
                                    nama               = userProfile.name,
                                    pcsKeJahit         = hasilCutting,
                                    pcsReject          = 0,
                                    detailRejectUkuran = detailReject,
                                    detailKeJahit      = detailKeJahit,
                                    detailDisimpan     = detailDisimpan,
                                    catatan            = catatan.ifBlank { null },
                                    kainDipakai        = kainDipakai.ifEmpty { null }
                                ) { success ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (success) "Cutting selesai!" else "Gagal menyimpan. Coba lagi."
                                        )
                                    }
                                }
                            }
                        }
                    }) { Text("Simpan & Selesai") }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KainInputRow(
    entry: KainTerpilih,
    availableKain: List<StokKain>,
    onPick: (StokKain) -> Unit,
    onChangeJumlah: (String) -> Unit,
    onRemove: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = availableKain.find { it.id == entry.kain_id }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = selected?.nama_kain ?: "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Pilih kain") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    if (availableKain.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Tidak ada kain tersedia") },
                            onClick = { expanded = false }
                        )
                    }
                    availableKain.forEach { kain ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val hex = kain.kode_hex_warna
                                    if (!hex.isNullOrBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .background(parseHexColor(hex), CircleShape)
                                        )
                                    }
                                    Text(kain.nama_kain)
                                    Text(
                                        text = "(${kain.satuan})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = "${kain.stok_tersedia}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                onPick(kain)
                                expanded = false
                            }
                        )
                    }
                }
            }
            TextButton(onClick = onRemove) {
                Text("✕", color = MaterialTheme.colorScheme.error)
            }
        }
        if (selected != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val hex = selected.kode_hex_warna
                if (!hex.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(parseHexColor(hex), CircleShape)
                    )
                }
                if (!selected.nama_warna.isNullOrBlank()) {
                    Text(
                        text = selected.nama_warna,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${selected.stok_tersedia} ${selected.satuan}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = entry.jumlahStr,
            onValueChange = onChangeJumlah,
            label = { Text("Jumlah (${entry.satuan})") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun parseHexColor(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        Color.Gray
    }
}
