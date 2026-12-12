package com.yoki.zarqaproduction.ui.worker.cutting

import com.yoki.zarqaproduction.data.model.kode
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.yoki.zarqaproduction.ui.common.WorkerTopBar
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.ui.common.BatchCard
import com.yoki.zarqaproduction.ui.common.WorkerQueueSummary
import com.yoki.zarqaproduction.ui.worker.WorkerActivity
import kotlinx.coroutines.launch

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
    val processingBatchIds by viewModel.processingBatchIds.collectAsStateWithLifecycle()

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

    // Inisialisasi ViewModel dengan uid user
    LaunchedEffect(userProfile.uid) {
        viewModel.initialize(userProfile.uid)
    }

    // Inisialisasi hasil cutting per ukuran saat batch baru dipilih
    LaunchedEffect(batchToFinish) {
        keJahitPerUkuran.clear()
        val batch = batchToFinish ?: return@LaunchedEffect
        if (batch.jenis_produk == "hijab") {
            keJahitPerUkuran["__total__"] = (batch.pcs_saat_ini ?: batch.total_pcs).toString()
        } else {
            batch.detail_ukuran.forEach { detail ->
                keJahitPerUkuran[detail.ukuran] = detail.jumlah_pcs.toString()
            }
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
            WorkerTopBar("Cutting", userProfile.name, unreadCount, onOpenNotifications, onOpenHasilKerja)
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
                    item {
                        WorkerQueueSummary(
                            title = "Ringkasan Cutting",
                            batches = batches,
                            activeStatuses = setOf("CUTTING_IN_PROGRESS")
                        )
                    }
                    items(batches, key = { it.id }) { batch ->
                        val isPending = batch.status == "PENDING_CUTTING"
                        val isProcessing = batch.id in processingBatchIds
                        BatchCard(
                            batch = batch,
                            primaryLabel = if (isPending) "Mulai Cutting" else "Selesai & Input",
                            focusLabel = if (isPending) "Rencana cutting" else "Sedang dicutting",
                            helperText = if (isPending) {
                                "Stok kain akan dipakai saat mulai cutting."
                            } else {
                                "Input hasil aktual per ukuran saat cutting selesai."
                            },
                            onPrimaryAction = {
                                if (isProcessing) return@BatchCard
                                if (isPending) {
                                    batchToStart = batch
                                } else {
                                    catatan = ""
                                    inputError = null
                                    batchToFinish = batch
                                    scope.launch { bottomSheetState.show() }
                                }
                            },
                            actionEnabled = !isProcessing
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
            text = { Text("Mulai proses cutting untuk ${batch.nama_model} (${batch.kode()})?") },
            confirmButton = {
                TextButton(enabled = batch.id !in processingBatchIds, onClick = {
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
            val isHijab = batch.jenis_produk == "hijab"
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    text = "Laporan Hasil Cutting",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${batch.kode()} · $pcsBatas pcs",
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
                } else if (isHijab) {
                    Text(
                        text = "Hasil Cutting Hijab",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keJahitPerUkuran["__total__"] ?: pcsBatas.toString(),
                        onValueChange = { keJahitPerUkuran["__total__"] = it },
                        label = { Text("Berhasil (pcs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val totalHasil = if (isHijab) {
                    keJahitPerUkuran["__total__"]?.toIntOrNull() ?: 0
                } else {
                    batch.detail_ukuran.sumOf { keJahitPerUkuran[it.ukuran]?.toIntOrNull() ?: it.jumlah_pcs }
                }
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

                    androidx.compose.material3.Button(enabled = !needsSync && batch.id !in processingBatchIds, onClick = {
                        val hasilCutting = if (isHijab) {
                            keJahitPerUkuran["__total__"]?.toIntOrNull() ?: 0
                        } else {
                            batch.detail_ukuran.sumOf { keJahitPerUkuran[it.ukuran]?.toIntOrNull() ?: it.jumlah_pcs }
                        }
                        val detailKeJahit = if (isHijab) emptyList() else batch.detail_ukuran.mapNotNull { d ->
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
                                    kainDipakai        = null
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

