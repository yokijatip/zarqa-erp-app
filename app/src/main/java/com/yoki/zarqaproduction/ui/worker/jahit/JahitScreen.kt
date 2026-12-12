package com.yoki.zarqaproduction.ui.worker.jahit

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
import androidx.compose.ui.Alignment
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
fun JahitScreen(
    userProfile: UserProfile,
    unreadCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onOpenHasilKerja: () -> Unit = {},
    viewModel: JahitViewModel = viewModel()
) {
    val batches by viewModel.batches.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val processingBatchIds by viewModel.processingBatchIds.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var batchToStart by remember { mutableStateOf<BatchProduksi?>(null) }
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var batchToFinish by remember { mutableStateOf<BatchProduksi?>(null) }
    val berhasilPerUkuran = remember { mutableStateMapOf<String, String>() }
    val rejectPerUkuran = remember { mutableStateMapOf<String, String>() }
    var catatan by rememberSaveable { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userProfile.uid) {
        viewModel.initialize(userProfile.uid)
    }

    LaunchedEffect(batchToFinish) {
        berhasilPerUkuran.clear()
        rejectPerUkuran.clear()
        val batch = batchToFinish ?: return@LaunchedEffect
        if (batch.jenis_produk == "hijab") {
            berhasilPerUkuran["__total__"] = (batch.pcs_saat_ini ?: batch.total_pcs).toString()
            rejectPerUkuran["__total__"] = "0"
        } else {
            batch.detail_ukuran.forEach { detail ->
                berhasilPerUkuran[detail.ukuran] = detail.jumlah_pcs.toString()
                rejectPerUkuran[detail.ukuran] = "0"
            }
        }
    }

    LaunchedEffect(error) {
        if (error != null) {
            snackbarHostState.showSnackbar(error!!)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            WorkerTopBar("Jahit", userProfile.name, unreadCount, onOpenNotifications, onOpenHasilKerja)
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
                                text = "Tidak ada batch untuk dijahit",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    item {
                        WorkerQueueSummary(
                            title = "Ringkasan Jahit",
                            batches = batches,
                            activeStatuses = setOf("JAHIT_IN_PROGRESS")
                        )
                    }
                    items(batches, key = { it.id }) { batch ->
                        val isAntri = batch.status == "CUTTING_DONE"
                        val isProcessing = batch.id in processingBatchIds
                        BatchCard(
                            batch = batch,
                            primaryLabel = if (isAntri) "Mulai Jahit" else "Selesai & Input",
                            focusLabel = if (isAntri) "Siap dijahit" else "Sedang dijahit",
                            helperText = if (isAntri) {
                                "Periksa ukuran sebelum mulai jahit."
                            } else {
                                "Bisa setor sebagian atau selesaikan semua ukuran."
                            },
                            onPrimaryAction = {
                                if (isProcessing) return@BatchCard
                                if (isAntri) {
                                    batchToStart = batch
                                } else {
                                    catatan = ""; inputError = null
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

    batchToStart?.let { batch ->
        AlertDialog(
            onDismissRequest = { batchToStart = null },
            title = { Text("Mulai Jahit") },
            text = { Text("Mulai proses jahit untuk ${batch.nama_model} (${batch.kode()})?") },
            confirmButton = {
                TextButton(enabled = batch.id !in processingBatchIds, onClick = {
                    batchToStart = null
                    viewModel.startJahit(batch.id, userProfile.uid, userProfile.name) { success ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (success) "Jahit dimulai!" else "Gagal memulai. Coba lagi."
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

            val totalBerhasil = if (isHijab) {
                berhasilPerUkuran["__total__"]?.toIntOrNull() ?: 0
            } else batch.detail_ukuran.sumOf {
                berhasilPerUkuran[it.ukuran]?.toIntOrNull() ?: it.jumlah_pcs
            }
            val totalReject = if (isHijab) {
                rejectPerUkuran["__total__"]?.toIntOrNull() ?: 0
            } else batch.detail_ukuran.sumOf {
                rejectPerUkuran[it.ukuran]?.toIntOrNull() ?: 0
            }
            val totalSetor = totalBerhasil + totalReject
            val totalSisaBatch = if (isHijab) pcsBatas else batch.detail_ukuran.sumOf { it.jumlah_pcs }
            val isPartial = totalSetor in 1 until totalSisaBatch
            val isFinal = totalSetor == totalSisaBatch
            val isOverflow = totalSetor > totalSisaBatch

            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text("Laporan Hasil Jahit", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${batch.kode()} · Sisa $pcsBatas pcs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (needsSync) {
                    Text(
                        "Data belum sinkron. Tarik refresh dulu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))

                if (batch.detail_ukuran.isNotEmpty()) {
                    Text(
                        text = "Hasil per Ukuran (berhasil · reject):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    batch.detail_ukuran.forEach { detail ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = detail.ukuran,
                                modifier = Modifier.width(40.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                            )
                            OutlinedTextField(
                                value = berhasilPerUkuran[detail.ukuran] ?: detail.jumlah_pcs.toString(),
                                onValueChange = { berhasilPerUkuran[detail.ukuran] = it },
                                label = { Text("Berhasil") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = rejectPerUkuran[detail.ukuran] ?: "0",
                                onValueChange = { rejectPerUkuran[detail.ukuran] = it },
                                label = { Text("Reject") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                } else if (isHijab) {
                    Text(
                        text = "Hasil Hijab (berhasil · reject):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = berhasilPerUkuran["__total__"] ?: pcsBatas.toString(),
                            onValueChange = { berhasilPerUkuran["__total__"] = it },
                            label = { Text("Berhasil") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rejectPerUkuran["__total__"] ?: "0",
                            onValueChange = { rejectPerUkuran["__total__"] = it },
                            label = { Text("Reject") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "Berhasil: $totalBerhasil  ·  Reject: $totalReject  ·  Total: $totalSetor dari $totalSisaBatch",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOverflow) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                if (isPartial) {
                    Text(
                        text = "Setoran parsial: sisa pekerjaan tetap di batch utama untuk dilanjutkan nanti.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                if (inputError != null) {
                    Text(
                        inputError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = catatan, onValueChange = { catatan = it },
                    label = { Text("Catatan (opsional)") }, maxLines = 3, modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        scope.launch { bottomSheetState.hide() }; batchToFinish = null
                    }) { Text("Batal") }
                    Spacer(modifier = Modifier.width(8.dp))

                    if (isPartial && !isHijab) {
                        OutlinedButton(
                            enabled = !needsSync && batch.id !in processingBatchIds,
                            onClick = {
                                if (isOverflow) {
                                    inputError = "Total setoran melebihi sisa batch"
                                    return@OutlinedButton
                                }
                                val detailBerhasil = if (isHijab) emptyList() else batch.detail_ukuran.mapNotNull { d ->
                                    val qty = berhasilPerUkuran[d.ukuran]?.toIntOrNull() ?: 0
                                    if (qty > 0) DetailUkuran(d.ukuran, qty) else null
                                }
                                val detailReject = if (isHijab) emptyList() else batch.detail_ukuran.mapNotNull { d ->
                                    val qty = rejectPerUkuran[d.ukuran]?.toIntOrNull() ?: 0
                                    if (qty > 0) DetailUkuran(d.ukuran, qty) else null
                                }
                                val batchId = batch.id
                                scope.launch { bottomSheetState.hide() }
                                batchToFinish = null
                                viewModel.submitJahitPartial(
                                    batchId        = batchId,
                                    uid            = userProfile.uid,
                                    nama           = userProfile.name,
                                    detailBerhasil = detailBerhasil,
                                    detailReject   = detailReject,
                                    catatan        = catatan.ifBlank { null }
                                ) { success ->
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (success) "Setor parsial tersimpan!" else "Gagal menyimpan. Coba lagi."
                                        )
                                    }
                                }
                            }
                        ) { Text("Setor Parsial") }
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    androidx.compose.material3.Button(
                        enabled = !needsSync && batch.id !in processingBatchIds && (isFinal || totalSetor == 0),
                        onClick = {
                            val detailBerhasil = batch.detail_ukuran.mapNotNull { d ->
                                val qty = berhasilPerUkuran[d.ukuran]?.toIntOrNull() ?: 0
                                if (qty > 0) DetailUkuran(d.ukuran, qty) else null
                            }
                            val detailReject = batch.detail_ukuran.mapNotNull { d ->
                                val qty = rejectPerUkuran[d.ukuran]?.toIntOrNull() ?: 0
                                if (qty > 0) DetailUkuran(d.ukuran, qty) else null
                            }
                            when {
                                isOverflow -> inputError = "Total setoran melebihi sisa batch"
                                totalSetor == 0 -> inputError = "Isi minimal 1 pcs berhasil atau reject"
                                !isFinal -> inputError = "Gunakan Setor Parsial untuk setoran sebagian"
                                else -> {
                                    val batchId = batch.id
                                    scope.launch { bottomSheetState.hide() }
                                    batchToFinish = null
                                    viewModel.submitJahitFinal(
                                        batchId        = batchId,
                                        uid            = userProfile.uid,
                                        nama           = userProfile.name,
                                        detailBerhasil = detailBerhasil,
                                        detailReject   = detailReject,
                                        catatan        = catatan.ifBlank { null },
                                        pcsBerhasil    = totalBerhasil.takeIf { isHijab },
                                        pcsReject      = totalReject.takeIf { isHijab }
                                    ) { success ->
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                if (success) "Jahit selesai!" else "Gagal menyimpan. Coba lagi."
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) { Text("Selesaikan Jahit") }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
