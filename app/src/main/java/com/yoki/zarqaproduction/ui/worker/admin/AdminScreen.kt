package com.yoki.zarqaproduction.ui.worker.admin

import com.yoki.zarqaproduction.data.model.kode
import com.yoki.zarqaproduction.data.model.namaDenganWarna
import com.yoki.zarqaproduction.ui.common.ZqCard
import com.yoki.zarqaproduction.ui.common.WorkerTopBar
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.data.model.BarangKeluar
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.KanalPenjualan
import com.yoki.zarqaproduction.data.model.DEFAULT_KANAL_PENJUALAN
import com.yoki.zarqaproduction.data.model.DetailKeluar
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.KainDigunakan
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.MasterKain
import com.yoki.zarqaproduction.data.model.PenugasanWorker
import com.yoki.zarqaproduction.data.model.RiwayatStokKain
import com.yoki.zarqaproduction.data.model.StokBarangJadi
import com.yoki.zarqaproduction.data.model.StokKain
import com.yoki.zarqaproduction.data.model.StokHijab
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.Warna
import com.yoki.zarqaproduction.data.model.getVarianPenjualan
import com.yoki.zarqaproduction.data.model.resolveStokHijabIdUntukWarna
import com.yoki.zarqaproduction.data.model.adminFeeForChannel
import com.yoki.zarqaproduction.data.model.netSalesValue
import com.yoki.zarqaproduction.data.model.canonicalUkuran
import com.yoki.zarqaproduction.data.model.ukuranOrderIndex
import com.yoki.zarqaproduction.ui.common.EmptyScreen
import com.yoki.zarqaproduction.ui.common.StatusChip
import com.yoki.zarqaproduction.ui.common.WarnaChip
import com.yoki.zarqaproduction.ui.worker.WorkerActivity
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    userProfile: UserProfile,
    unreadCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    viewModel: AdminViewModel = viewModel()
) {
    val stokList by viewModel.stokList.collectAsStateWithLifecycle()
    val modelList by viewModel.modelList.collectAsStateWithLifecycle()
    val modelHijabList by viewModel.modelHijabList.collectAsStateWithLifecycle()
    val warnaList by viewModel.warnaList.collectAsStateWithLifecycle()
    val masterKainList by viewModel.masterKainList.collectAsStateWithLifecycle()
    val karyawanCutting by viewModel.karyawanCutting.collectAsStateWithLifecycle()
    val karyawanJahit by viewModel.karyawanJahit.collectAsStateWithLifecycle()
    val karyawanSteam by viewModel.karyawanSteam.collectAsStateWithLifecycle()
    val stokKainList by viewModel.stokKainList.collectAsStateWithLifecycle()
    val stokHijabList by viewModel.stokHijabList.collectAsStateWithLifecycle()
    val kanalPenjualan by viewModel.kanalPenjualan.collectAsStateWithLifecycle()
    val riwayatStokKain by viewModel.riwayatStokKain.collectAsStateWithLifecycle()
    val batchSelesai by viewModel.batchSelesai.collectAsStateWithLifecycle()
    val rejectItems by viewModel.rejectItems.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val isBatchLoading by viewModel.isBatchLoading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(initialPage = selectedTab, pageCount = { 5 })

    // Pastikan listener batch-selesai aktif
    LaunchedEffect(Unit) { viewModel.loadBatchSelesai() }

    LaunchedEffect(error) {
        if (error != null) {
            snackbarHostState.showSnackbar(error!!)
            viewModel.clearError()
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            if (selectedTab != page) selectedTab = page
        }
    }

    LaunchedEffect(selectedTab) {
        if (pagerState.currentPage != selectedTab) {
            pagerState.animateScrollToPage(selectedTab)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            WorkerTopBar("Gudang", userProfile.name, unreadCount, onOpenNotifications)
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                edgePadding = 8.dp
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Stok Jadi") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Barang Keluar") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Stok Hijab") }
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("Stok Kain") }
                )
                Tab(
                    selected = selectedTab == 4,
                    onClick = { selectedTab = 4 },
                    text = { Text("Produksi") }
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    0 -> StokTab(
                        stokList = stokList,
                        isLoading = isLoading,
                        onRefresh = viewModel::loadStok
                    )
                    1 -> CatatKeluarTab(
                        stokList = stokList,
                        stokHijabList = stokHijabList,
                        modelList = modelList,
                        modelHijabList = modelHijabList,
                        kanalPenjualan = kanalPenjualan,
                        isSubmitting = isSubmitting,
                        currentUid = userProfile.uid,
                        onSubmit = { barangKeluar, stokIdPerUkuran ->
                            viewModel.catatBarangKeluar(barangKeluar, stokIdPerUkuran) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Barang keluar berhasil dicatat."
                                        else "Gagal mencatat barang keluar."
                                    )
                                }
                            }
                        }
                    )
                    2 -> StokHijabTab(
                        stokList = stokHijabList,
                        isLoading = false,
                        onRefresh = viewModel::loadStokHijab
                    )
                    3 -> StokKainTab(
                        stokKainList = stokKainList,
                        masterKainList = masterKainList,
                        warnaList = warnaList,
                        riwayatList = riwayatStokKain,
                        isSubmitting = isSubmitting,
                        onRefresh = viewModel::loadStokKain,
                        onTambah = { masterKain, warna, satuan, stokAwal, harga, catatan ->
                            viewModel.tambahStokKain(
                                masterKain.id,
                                masterKain.nama_kain,
                                warna,
                                satuan,
                                stokAwal,
                                harga,
                                catatan,
                                userProfile.uid,
                                userProfile.name.ifBlank { "Admin Gudang" }
                            ) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Kain berhasil ditambahkan."
                                        else "Gagal tambah kain."
                                    )
                                }
                            }
                        },
                        onRestock = { kain, jumlah, catatan, supplier, harga, catatPembelian ->
                            viewModel.restockKain(
                                kain.id,
                                jumlah,
                                catatan,
                                supplier,
                                harga,
                                catatPembelian,
                                userProfile.uid,
                                userProfile.name.ifBlank { "Admin Gudang" }
                            ) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Stok kain berhasil ditambah."
                                        else "Gagal restock kain."
                                    )
                                }
                            }
                        },
                        onKurangi = { kain, jumlah, catatan ->
                            viewModel.kurangiStokKain(kain.id, jumlah, catatan) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Stok kain berhasil dikurangi."
                                        else "Gagal mengurangi stok."
                                    )
                                }
                            }
                        },
                        onLoadRiwayat = viewModel::loadRiwayatStokKain
                    )
                    4 -> ProduksiHubTab(
                        modelList = modelList,
                        warnaList = warnaList,
                        stokKainList = stokKainList,
                        batchSelesai = batchSelesai,
                        rejectItems = rejectItems,
                        karyawanCutting = karyawanCutting,
                        karyawanJahit = karyawanJahit,
                        karyawanSteam = karyawanSteam,
                        isBatchLoading = isBatchLoading,
                        isSubmitting = isSubmitting,
                        onRefreshBatch = viewModel::loadBatchSelesai,
                        onRefreshReject = viewModel::loadPendingRejects,
                        onSubmitCutting = { model, warnaId, warnaNama, warnaHex, detailUkuran, kainDigunakan, penugasan, catatan ->
                            viewModel.buatOrderCutting(
                                model = model,
                                warnaId = warnaId,
                                warnaNama = warnaNama,
                                warnaHex = warnaHex,
                                detailUkuran = detailUkuran,
                                kainDigunakan = kainDigunakan,
                                penugasanCutting = penugasan,
                                catatan = catatan,
                                dibuatOlehUid = userProfile.uid
                            ) { success, _ ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Order cutting berhasil dibuat!"
                                        else "Gagal membuat order. Coba lagi."
                                    )
                                }
                            }
                        },
                        onLengkapiKain = { batch, detailUkuran, kainDigunakan, catatan ->
                            viewModel.lengkapiKainCutting(
                                batchId = batch.id,
                                detailUkuran = detailUkuran,
                                kainDigunakan = kainDigunakan,
                                updatedByUid = userProfile.uid,
                                updatedByNama = userProfile.name.ifBlank { "Admin Gudang" },
                                catatan = catatan
                            ) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Pembagian kain berhasil disimpan."
                                        else "Gagal menyimpan pembagian kain."
                                    )
                                }
                            }
                        },
                        onProsesKeJahit = { batch, pekerja ->
                            viewModel.prosesKeJahit(
                                batchId = batch.id,
                                pekerjaJahit = pekerja,
                                dibuatOlehUid = userProfile.uid
                            ) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Batch diproses ke jahit."
                                        else "Gagal proses ke jahit. Coba lagi."
                                    )
                                }
                            }
                        },
                        onBatalkanCutting = { batch ->
                            viewModel.batalkanCutting(
                                batchId = batch.id,
                                dibatalkanOlehUid = userProfile.uid,
                                dibatalkanOlehNama = userProfile.name.ifBlank { "Admin Gudang" }
                            ) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Order cutting dibatalkan."
                                        else "Gagal membatalkan order cutting."
                                    )
                                }
                            }
                        },
                        onProsesKeSteam = { batch, pekerja ->
                            viewModel.prosesKeSteam(
                                batchId = batch.id,
                                pekerjaSteam = pekerja
                            ) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Batch diproses ke steam."
                                        else "Gagal proses ke steam. Coba lagi."
                                    )
                                }
                            }
                        },
                        onResolveReject = { reject, aksi, jumlah, catatan ->
                            viewModel.resolveReject(
                                reject = reject,
                                aksi = aksi,
                                jumlah = jumlah,
                                catatan = catatan,
                                uid = userProfile.uid,
                                nama = userProfile.name.ifBlank { "Admin Gudang" }
                            ) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Reject berhasil diproses."
                                        else "Reject gagal diproses."
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

// ─── Tab 1: Stok Barang Jadi ────────────────────────────────────────────────


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProduksiHubTab(
    modelList: List<ModelBaju>,
    warnaList: List<Warna>,
    stokKainList: List<StokKain>,
    batchSelesai: List<BatchProduksi>,
    rejectItems: List<com.yoki.zarqaproduction.data.model.RejectItem>,
    karyawanCutting: List<UserProfile>,
    karyawanJahit: List<UserProfile>,
    karyawanSteam: List<UserProfile>,
    isBatchLoading: Boolean,
    isSubmitting: Boolean,
    onRefreshBatch: () -> Unit,
    onRefreshReject: () -> Unit,
    onSubmitCutting: (ModelBaju, String?, String?, String?, List<DetailUkuran>, List<KainDigunakan>, PenugasanWorker?, String?) -> Unit,
    onLengkapiKain: (BatchProduksi, List<DetailUkuran>, List<KainDigunakan>, String?) -> Unit,
    onProsesKeJahit: (BatchProduksi, PenugasanWorker) -> Unit,
    onBatalkanCutting: (BatchProduksi) -> Unit,
    onProsesKeSteam: (BatchProduksi, PenugasanWorker) -> Unit,
    onResolveReject: (com.yoki.zarqaproduction.data.model.RejectItem, String, Int, String?) -> Unit
) {
    var selectedMenu by rememberSaveable { mutableStateOf("order") }

    Column(modifier = Modifier.fillMaxSize()) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProductionMenuButton("Order Cutting", selectedMenu == "order") { selectedMenu = "order" }
            ProductionMenuButton("Pembagian Kain", selectedMenu == "kain") { selectedMenu = "kain" }
            ProductionMenuButton("Hasil Cutting", selectedMenu == "cutting") { selectedMenu = "cutting" }
            ProductionMenuButton("Jahit ke Steam", selectedMenu == "steam") { selectedMenu = "steam" }
            ProductionMenuButton(
                label = "Reject${if (rejectItems.isNotEmpty()) " (${rejectItems.size})" else ""}",
                selected = selectedMenu == "reject"
            ) { selectedMenu = "reject" }
            ProductionMenuButton("Rekap", selectedMenu == "rekap") { selectedMenu = "rekap" }
        }

        when (selectedMenu) {
            "order" -> OrderCuttingTab(
                modelList = modelList,
                warnaList = warnaList,
                stokKainList = stokKainList,
                karyawanCutting = karyawanCutting,
                isSubmitting = isSubmitting,
                onSubmit = onSubmitCutting
            )
            "cutting" -> HasilCuttingTab(
                batches = batchSelesai,
                karyawanJahit = karyawanJahit,
                isLoading = isBatchLoading,
                isSubmitting = isSubmitting,
                onRefresh = onRefreshBatch,
                onProsesKeJahit = onProsesKeJahit,
                onBatalkanCutting = onBatalkanCutting
            )
            "kain" -> PembagianKainCuttingTab(
                batches = batchSelesai,
                modelList = modelList,
                stokKainList = stokKainList,
                isLoading = isBatchLoading,
                isSubmitting = isSubmitting,
                onRefresh = onRefreshBatch,
                onSubmit = onLengkapiKain
            )
            "steam" -> SiapSteamTab(
                batches = batchSelesai,
                karyawanSteam = karyawanSteam,
                isLoading = isBatchLoading,
                isSubmitting = isSubmitting,
                onRefresh = onRefreshBatch,
                onProsesKeSteam = onProsesKeSteam
            )
            "reject" -> RejectTab(
                rejectItems = rejectItems,
                isLoading = false,
                isSubmitting = isSubmitting,
                onRefresh = onRefreshReject,
                onResolve = onResolveReject
            )
            "rekap" -> RekapCuttingTab(
                batches = batchSelesai,
                isLoading = isBatchLoading,
                onRefresh = onRefreshBatch
            )
            else -> SiapSteamTab(
                batches = batchSelesai,
                karyawanSteam = karyawanSteam,
                isLoading = isBatchLoading,
                isSubmitting = isSubmitting,
                onRefresh = onRefreshBatch,
                onProsesKeSteam = onProsesKeSteam
            )
        }
    }
}

@Composable
private fun ProductionMenuButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val container = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = container,
        tonalElevation = if (selected) 0.dp else 1.dp,
        onClick = onClick
    ) {
        Text(
            text = label,
            color = content,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SiapSteamTab(
    batches: List<BatchProduksi>,
    karyawanSteam: List<UserProfile>,
    isLoading: Boolean,
    isSubmitting: Boolean,
    onRefresh: () -> Unit,
    onProsesKeSteam: (BatchProduksi, PenugasanWorker) -> Unit
) {
    val selectedSteamByBatch = remember { mutableStateMapOf<String, String>() }
    val expandedSteamByBatch = remember { mutableStateMapOf<String, Boolean>() }
    val visibleBatches = remember(batches) { batches.distinctBy { it.id }.filter { it.status == "JAHIT_DONE" } }

    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isLoading && visibleBatches.isEmpty()) {
                item { EmptyScreen("Belum ada jahit selesai yang siap steam") }
            } else {
                items(visibleBatches, key = { it.id }) { batch ->
                    ZqCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${batch.nama_model}\n${batch.kode()}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusChip(batch.status)
                            }
                            if (!batch.nama_warna.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                WarnaChip(batch.nama_warna, batch.kode_hex_warna)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                batch.detail_ukuran.sortedBy { it.ukuran }.forEach { detail ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "${detail.ukuran} ${detail.jumlah_pcs} pcs",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            val selectedUid = selectedSteamByBatch[batch.id].orEmpty()
                            val selectedSteam = karyawanSteam.find { it.uid == selectedUid }
                            val expanded = expandedSteamByBatch[batch.id] ?: false
                            Spacer(modifier = Modifier.height(12.dp))
                            ExposedDropdownMenuBox(
                                expanded = expanded,
                                onExpandedChange = { expandedSteamByBatch[batch.id] = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedSteam?.name.orEmpty(),
                                    onValueChange = {},
                                    readOnly = true,
                                    singleLine = true,
                                    label = { Text("Kepala Steam") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expandedSteamByBatch[batch.id] = false }
                                ) {
                                    if (karyawanSteam.isEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Belum ada kepala steam") },
                                            onClick = { expandedSteamByBatch[batch.id] = false }
                                        )
                                    }
                                    karyawanSteam.forEach { pekerja ->
                                        DropdownMenuItem(
                                            text = { Text(pekerja.name) },
                                            onClick = {
                                                selectedSteamByBatch[batch.id] = pekerja.uid
                                                expandedSteamByBatch[batch.id] = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val pekerja = selectedSteam ?: return@Button
                                    onProsesKeSteam(batch, PenugasanWorker(uid = pekerja.uid, nama = pekerja.name))
                                },
                                enabled = !isSubmitting && selectedSteam != null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text("Proses ke Steam")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StokTab(
    stokList: List<StokBarangJadi>,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val expandedModels = remember { mutableStateMapOf<String, Boolean>() }
    val filtered = remember(stokList, searchQuery) {
        val query = searchQuery.trim()
        if (query.isBlank()) stokList
        else stokList.filter {
            it.nama_model.contains(query, ignoreCase = true) ||
                (it.nama_warna?.contains(query, ignoreCase = true) == true)
        }
    }
    val grouped = filtered.groupBy { it.model_id.ifBlank { it.nama_model } }

    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Cari model atau warna") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!isLoading && stokList.isEmpty()) {
                item { EmptyScreen("Stok barang jadi kosong") }
            } else if (!isLoading && filtered.isEmpty()) {
                item { EmptyScreen("Model tidak ditemukan") }
            } else {
                grouped.forEach { (modelKey, items) ->
                    val first = items.first()
                    val totalTersedia = items.sumOf { it.stok_tersedia }
                    val warnaGroups = items.groupBy { (it.nama_warna ?: "-") to (it.kode_hex_warna ?: "") }
                    val isExpanded = expandedModels[modelKey] ?: false

                    item(key = modelKey) {
                        ZqCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            expandedModels[modelKey] = !isExpanded
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Filled.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = if (isExpanded) "Tutup" else "Buka"
                                        )
                                    }
                                    Text(
                                        text = first.nama_model,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "$totalTersedia pcs",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${warnaGroups.size} warna",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (isExpanded) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    warnaGroups.forEach { (warnaKey, warnaItems) ->
                                        val warnaTotal = warnaItems.sumOf { it.stok_tersedia }
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    WarnaChip(warnaKey.first, warnaKey.second.ifBlank { null })
                                                    Text(
                                                        "$warnaTotal pcs",
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(8.dp))
                                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    warnaItems.sortedBy { it.ukuran }.forEach { stok ->
                                                        Surface(
                                                            color = MaterialTheme.colorScheme.surface,
                                                            shape = RoundedCornerShape(999.dp)
                                                        ) {
                                                            Text(
                                                                text = "${stok.ukuran} ${stok.stok_tersedia} pcs",
                                                                fontSize = 11.sp,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─── Tab 2: Catat Barang Keluar ─────────────────────────────────────────────

// ─── Tab 2: Catat Barang Keluar ─────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StokKainTab(
    stokKainList: List<StokKain>,
    masterKainList: List<MasterKain>,
    warnaList: List<Warna>,
    riwayatList: List<RiwayatStokKain>,
    isSubmitting: Boolean,
    onRefresh: () -> Unit,
    onTambah: (MasterKain, Warna?, String, Double, Double?, String?) -> Unit,
    onRestock: (StokKain, Double, String?, String?, Double?, Boolean) -> Unit,
    onKurangi: (StokKain, Double, String?) -> Unit,
    onLoadRiwayat: (String) -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val expandedKinds = remember { mutableStateMapOf<String, Boolean>() }
    var showTambah by remember { mutableStateOf(false) }
    var restockKain by remember { mutableStateOf<StokKain?>(null) }
    var kurangiKain by remember { mutableStateOf<StokKain?>(null) }
    var riwayatKain by remember { mutableStateOf<StokKain?>(null) }

    val filtered = remember(stokKainList, searchQuery) {
        val query = searchQuery.trim()
        if (query.isBlank()) stokKainList
        else stokKainList.filter {
            it.nama_kain.contains(query, ignoreCase = true) ||
                (it.nama_warna?.contains(query, ignoreCase = true) == true)
        }
    }
    val grouped = filtered.groupBy { it.nama_kain.ifBlank { "Tanpa Nama" } }
    val totalYard = stokKainList.filter { it.satuan.equals("yard", true) }.sumOf { it.stok_tersedia }
    val totalKg = stokKainList.filter { it.satuan.equals("kg", true) || it.satuan.equals("kilogram", true) }.sumOf { it.stok_tersedia }
    val kritis = stokKainList.count { it.stok_tersedia <= 10.0 }

    PullToRefreshBox(
        isRefreshing = false,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stok Kain", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${stokKainList.groupBy { it.nama_kain }.size} jenis kain terdaftar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(onClick = { showTambah = true }) { Text("+ Tambah") }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StokKainSummary("Yard", formatDouble(totalYard), Modifier.weight(1f))
                    StokKainSummary("Kg", formatDouble(totalKg), Modifier.weight(1f))
                    StokKainSummary("Kritis", kritis.toString(), Modifier.weight(1f))
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Cari kain atau warna") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filtered.isEmpty()) {
                item { EmptyScreen(if (stokKainList.isEmpty()) "Stok kain kosong" else "Kain tidak ditemukan") }
            } else {
                grouped.forEach { (jenis, items) ->
                    val isExpanded = expandedKinds[jenis] ?: false
                    val total = items.sumOf { it.stok_tersedia }
                    item(key = "kain-$jenis") {
                        ZqCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { expandedKinds[jenis] = !isExpanded }) {
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Filled.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = if (isExpanded) "Tutup" else "Buka"
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(jenis, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text("${items.size} warna", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("${formatDouble(total)} ${items.firstOrNull()?.satuan ?: ""}", fontWeight = FontWeight.SemiBold)
                                }
                                if (isExpanded) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    items.sortedBy { it.nama_warna.orEmpty() }.forEach { kain ->
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    WarnaChip(kain.nama_warna ?: "-", kain.kode_hex_warna)
                                                    Column(horizontalAlignment = Alignment.End) {
                                                        Text("${formatDouble(kain.stok_tersedia)} ${kain.satuan}", fontWeight = FontWeight.SemiBold)
                                                        kain.harga_per_unit?.takeIf { it > 0.0 }?.let {
                                                            Text("Rp ${formatDouble(it)} / ${kain.satuan}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                    }
                                                }
                                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    TextButton(onClick = { restockKain = kain }) { Text("Restock") }
                                                    TextButton(onClick = { kurangiKain = kain }) { Text("Kurangi") }
                                                    TextButton(onClick = {
                                                        riwayatKain = kain
                                                        onLoadRiwayat(kain.id)
                                                    }) { Text("Riwayat") }
                                                }
                                                if (!kain.catatan.isNullOrBlank()) {
                                                    Text(kain.catatan, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTambah) {
        TambahKainDialog(
            masterKainList = masterKainList,
            warnaList = warnaList,
            isSubmitting = isSubmitting,
            onDismiss = { showTambah = false },
            onSubmit = { masterKain, warna, satuan, stokAwal, harga, catatan ->
                onTambah(masterKain, warna, satuan, stokAwal, harga, catatan)
                showTambah = false
            }
        )
    }
    restockKain?.let { kain ->
        MutasiKainDialog(
            title = "Restock ${kain.nama_kain}",
            kain = kain,
            isSubmitting = isSubmitting,
            showSupplier = true,
            onDismiss = { restockKain = null },
            onSubmit = { jumlah, catatan, supplier, harga, catatPembelian ->
                onRestock(kain, jumlah, catatan, supplier, harga, catatPembelian)
                restockKain = null
            }
        )
    }
    kurangiKain?.let { kain ->
        MutasiKainDialog(
            title = "Kurangi ${kain.nama_kain}",
            kain = kain,
            isSubmitting = isSubmitting,
            showSupplier = false,
            onDismiss = { kurangiKain = null },
            onSubmit = { jumlah, catatan, _, _, _ ->
                onKurangi(kain, jumlah, catatan)
                kurangiKain = null
            }
        )
    }
    riwayatKain?.let { kain ->
        AlertDialog(
            onDismissRequest = { riwayatKain = null },
            title = { Text("Riwayat ${kain.nama_kain}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (riwayatList.isEmpty()) {
                        Text("Belum ada riwayat", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        riwayatList.take(12).forEach { item ->
                            Text(
                                "${item.tipe}: ${formatDouble(item.jumlah)} ${kain.satuan} (${formatDouble(item.stok_sebelum)} -> ${formatDouble(item.stok_sesudah)})",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (!item.catatan.isNullOrBlank()) {
                                Text(item.catatan, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { riwayatKain = null }) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun StokKainSummary(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TambahKainDialog(
    masterKainList: List<MasterKain>,
    warnaList: List<Warna>,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (MasterKain, Warna?, String, Double, Double?, String?) -> Unit
) {
    var masterKainId by rememberSaveable { mutableStateOf("") }
    var satuan by rememberSaveable { mutableStateOf("yard") }
    var stokAwal by rememberSaveable { mutableStateOf("") }
    var harga by rememberSaveable { mutableStateOf("") }
    var catatan by rememberSaveable { mutableStateOf("") }
    var warnaId by rememberSaveable { mutableStateOf("") }
    var masterExpanded by remember { mutableStateOf(false) }
    var warnaExpanded by remember { mutableStateOf(false) }
    var satuanExpanded by remember { mutableStateOf(false) }
    val selectedMasterKain = masterKainList.find { it.id == masterKainId }
    val selectedWarna = warnaList.find { it.id == warnaId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Kain Baru") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = masterExpanded, onExpandedChange = { masterExpanded = it }) {
                    OutlinedTextField(
                        value = selectedMasterKain?.nama_kain.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Jenis kain") },
                        placeholder = { Text("Pilih dari master kain") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(masterExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = masterExpanded, onDismissRequest = { masterExpanded = false }) {
                        if (masterKainList.isEmpty()) {
                            DropdownMenuItem(text = { Text("Belum ada master kain") }, onClick = { masterExpanded = false })
                        } else {
                            masterKainList.forEach { kain ->
                                DropdownMenuItem(
                                    text = { Text(kain.nama_kain) },
                                    onClick = {
                                        masterKainId = kain.id
                                        masterExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = warnaExpanded, onExpandedChange = { warnaExpanded = it }) {
                    OutlinedTextField(
                        value = selectedWarna?.nama_warna.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Warna") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(warnaExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = warnaExpanded, onDismissRequest = { warnaExpanded = false }) {
                        DropdownMenuItem(text = { Text("Tanpa warna") }, onClick = { warnaId = ""; warnaExpanded = false })
                        warnaList.forEach { warna ->
                            DropdownMenuItem(text = { Text(warna.nama_warna) }, onClick = { warnaId = warna.id; warnaExpanded = false })
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = satuanExpanded, onExpandedChange = { satuanExpanded = it }) {
                    OutlinedTextField(
                        value = satuan,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Satuan") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(satuanExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = satuanExpanded, onDismissRequest = { satuanExpanded = false }) {
                        listOf("yard", "kg").forEach { opt ->
                            DropdownMenuItem(text = { Text(opt) }, onClick = { satuan = opt; satuanExpanded = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = stokAwal, onValueChange = { stokAwal = it }, label = { Text("Stok awal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = harga, onValueChange = { harga = it }, label = { Text("Harga/unit") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = catatan, onValueChange = { catatan = it }, label = { Text("Catatan") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    selectedMasterKain?.let { kain ->
                        onSubmit(kain, selectedWarna, satuan, stokAwal.toDoubleOrNull() ?: 0.0, harga.toDoubleOrNull(), catatan.ifBlank { null })
                    }
                },
                enabled = !isSubmitting && selectedMasterKain != null
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun MutasiKainDialog(
    title: String,
    kain: StokKain,
    isSubmitting: Boolean,
    showSupplier: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Double, String?, String?, Double?, Boolean) -> Unit
) {
    var catatPembelian by rememberSaveable { mutableStateOf(true) }
    var jumlah by rememberSaveable { mutableStateOf("") }
    var catatan by rememberSaveable { mutableStateOf("") }
    var supplier by rememberSaveable { mutableStateOf("") }
    var harga by rememberSaveable { mutableStateOf("") }
    val jumlahDouble = jumlah.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Stok sekarang: ${formatDouble(kain.stok_tersedia)} ${kain.satuan}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = jumlah, onValueChange = { jumlah = it }, label = { Text("Jumlah (${kain.satuan})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                if (showSupplier) {
                    OutlinedTextField(value = supplier, onValueChange = { supplier = it }, label = { Text("Supplier") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = harga, onValueChange = { harga = it }, label = { Text("Harga/unit") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().toggleable(value = catatPembelian, role = Role.Checkbox, onValueChange = { catatPembelian = it })
                    ) {
                        Checkbox(checked = catatPembelian, onCheckedChange = null)
                        Text("Catat sebagai pembelian (kas berkurang)", modifier = Modifier.padding(start = 8.dp))
                    }
                }
                OutlinedTextField(value = catatan, onValueChange = { catatan = it }, label = { Text("Catatan") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(jumlahDouble, catatan.ifBlank { null }, supplier.ifBlank { null }, harga.toDoubleOrNull(), catatPembelian) },
                enabled = !isSubmitting && jumlahDouble > 0.0
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

private val TUJUAN_PENGIRIMAN_OPTIONS = listOf(
    "Gudang Central",
    "Shopee",
    "Tiktok",
    "Lazada",
    "Tokopedia",
    "Web E-Commerce"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StokHijabTab(
    stokList: List<StokHijab>,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val filtered = remember(stokList, searchQuery) {
        val query = searchQuery.trim()
        if (query.isBlank()) stokList else stokList.filter {
            it.nama_hijab.contains(query, ignoreCase = true) ||
                it.nama_warna.orEmpty().contains(query, ignoreCase = true)
        }
    }
    val grouped = filtered.groupBy { it.model_hijab_id ?: it.nama_hijab }

    PullToRefreshBox(isRefreshing = isLoading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Cari model atau warna hijab") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!isLoading && filtered.isEmpty()) {
                item { EmptyScreen(if (stokList.isEmpty()) "Stok hijab kosong" else "Hijab tidak ditemukan") }
            } else {
                grouped.forEach { (_, rows) ->
                    item(key = "hijab-${rows.firstOrNull()?.model_hijab_id ?: rows.firstOrNull()?.nama_hijab}") {
                        ZqCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rows.first().nama_hijab, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text("${rows.size} warna", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("${rows.sumOf { it.stok_tersedia }} pcs", fontWeight = FontWeight.SemiBold)
                                }
                                rows.sortedBy { it.nama_warna.orEmpty() }.forEach { stock ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(stock.nama_warna ?: "Tanpa warna")
                                        Text("${stock.stok_tersedia} pcs", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CatatKeluarTab(
    stokList: List<StokBarangJadi>,
    stokHijabList: List<StokHijab>,
    modelList: List<ModelBaju>,
    modelHijabList: List<com.yoki.zarqaproduction.data.model.ModelHijab>,
    kanalPenjualan: List<KanalPenjualan>,
    isSubmitting: Boolean,
    currentUid: String,
    onSubmit: (BarangKeluar, Map<String, String>) -> Unit
) {
    var selectedProductType by rememberSaveable { mutableStateOf("baju") }
    // Satu pool stok dapat dipakai model reguler dan model add-on.
    val modelOptions = remember(stokList, modelList) {
        val stockSourceIds = stokList
            .map { it.model_id }
            .toSet()
        val configuredModels = modelList
        val stockOnlyModels = stokList
            .filter { it.model_id in stockSourceIds }
            .groupBy { it.model_id }
            .mapNotNull { (id, rows) ->
                if (configuredModels.any { it.id == id }) null
                else ModelBaju(id = id, nama_model = rows.firstOrNull()?.nama_model.orEmpty())
            }
        (configuredModels + stockOnlyModels).distinctBy { it.id }.sortedBy { it.nama_model }
    }

    var selectedModelId by rememberSaveable { mutableStateOf("") }
    var dropdownModelExpanded by remember { mutableStateOf(false) }

    var selectedWarnaKey by rememberSaveable { mutableStateOf("") }
    var dropdownWarnaExpanded by remember { mutableStateOf(false) }
    var dropdownVariantExpanded by remember { mutableStateOf(false) }

    var tujuan by rememberSaveable { mutableStateOf("") }
    var dropdownTujuanExpanded by remember { mutableStateOf(false) }
    var keterangan by rememberSaveable { mutableStateOf("") }
    // Map ukuran → jumlah yang diinput
    var inputPerUkuran by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var formError by remember { mutableStateOf<String?>(null) }

    val hijabModelOptions = remember(stokHijabList, modelHijabList) {
        val activeMasters = modelHijabList.associateBy { it.id }
        val fromStock = stokHijabList
            .groupBy { it.model_hijab_id ?: it.nama_hijab }
            .map { (id, rows) ->
                activeMasters[id] ?: com.yoki.zarqaproduction.data.model.ModelHijab(
                    id = id,
                    nama_hijab = rows.firstOrNull()?.nama_hijab.orEmpty()
                )
            }
            .filter { it.nama_hijab.isNotBlank() }
        (modelHijabList + fromStock).distinctBy { it.id }.sortedBy { it.nama_hijab }
    }

    val selectedModel = modelOptions.firstOrNull { it.id == selectedModelId }
    val selectedStockModelId = selectedModel?.stok_model_id ?: selectedModelId

    var selectedHijabModelId by rememberSaveable { mutableStateOf("") }
    var selectedHijabStockId by rememberSaveable { mutableStateOf("") }
    var dropdownHijabModelExpanded by remember { mutableStateOf(false) }
    var dropdownHijabWarnaExpanded by remember { mutableStateOf(false) }
    val selectedHijabModel = hijabModelOptions.firstOrNull { it.id == selectedHijabModelId }
    val hijabStockOptions = stokHijabList.filter {
        it.model_hijab_id == selectedHijabModelId ||
            (selectedHijabModelId.isNotBlank() && it.nama_hijab == selectedHijabModel?.nama_hijab)
    }
    val selectedHijabStock = hijabStockOptions.firstOrNull { it.id == selectedHijabStockId }

    var selectedVariantId by rememberSaveable { mutableStateOf("") }
    val variants = selectedModel?.let(::getVarianPenjualan).orEmpty()
    val selectedVariant = variants.firstOrNull { it.id == selectedVariantId } ?: variants.firstOrNull()
    val selectedModelColorId = selectedModel?.warna_tersedia
        ?.firstOrNull { it.nama_warna.equals(selectedWarnaKey, ignoreCase = true) }
        ?.warna_id
    val selectedVariantComponents = selectedVariant?.komponen.orEmpty().map { component ->
        component.copy(
            stok_hijab_id = resolveStokHijabIdUntukWarna(
                component,
                selectedModelColorId,
                selectedWarnaKey,
                stokHijabList
            )
        )
    }
    val missingAddOnStock = selectedVariantComponents.any { component ->
        component.tipe == "aksesori" && component.kelola_stok &&
            (component.stok_hijab_id.isNullOrBlank() || stokHijabList.none { it.id == component.stok_hijab_id })
    }

    // Opsi warna berasal dari pool stok induk, bukan dari model add-on.
    val modelItemsWithStok = stokList.filter {
        it.model_id == selectedStockModelId
    }
    val warnaOptionsForModel = (selectedModel?.warna_tersedia.orEmpty().map {
        UIWarnaOption(it.warna_id, it.nama_warna.ifBlank { "Standar" }, it.kode_hex)
    } + modelItemsWithStok.map {
        UIWarnaOption(it.nama_warna ?: "Standar", it.nama_warna ?: "Standar", it.kode_hex_warna ?: "")
    })
        .distinctBy { it.nama }

    val selectedChannel = kanalPenjualan.firstOrNull { it.nama == tujuan }
    val channelFee = adminFeeForChannel(kanalPenjualan.ifEmpty { DEFAULT_KANAL_PENJUALAN }, tujuan)
    val tujuanOptions = (kanalPenjualan.ifEmpty { DEFAULT_KANAL_PENJUALAN })
        .filter { it.aktif }

    fun hargaHijabKanal(model: com.yoki.zarqaproduction.data.model.ModelHijab?): Double {
        val channelPrice = selectedChannel?.id?.let { model?.harga_jual_per_kanal?.get(it) }
        return if (channelPrice != null && channelPrice > 0.0) channelPrice else model?.harga_jual ?: 0.0
    }

    fun hargaBajuKanal(ukuran: String): Double {
        val sourceModel = modelList.firstOrNull { it.id == selectedStockModelId } ?: selectedModel
        val variant = selectedVariant
        val custom = if (variant?.harga_jual_mode == "custom") {
            selectedChannel?.id?.let { variant.harga_jual_per_kanal[it] }.orEmpty()[ukuran]
                ?: variant.harga_jual_per_ukuran[ukuran]
                ?: variant.harga_jual
        } else null
        val base = custom ?: selectedChannel?.id?.let { sourceModel?.harga_jual_per_kanal?.get(it) }.orEmpty()[ukuran]
            ?: sourceModel?.harga_jual_per_ukuran?.get(ukuran)
            ?: sourceModel?.harga_jual
            ?: 0.0
        if (variant?.harga_jual_mode != "induk_plus_addon") return base
        val addOn = selectedVariantComponents.filter { it.tipe == "aksesori" && it.jumlah > 0 }
            .sumOf { component ->
                val model = modelHijabList.firstOrNull { it.id == component.model_hijab_id }
                hargaHijabKanal(model) * component.jumlah
            }
        return base + addOn
    }

    // Auto-select warna pertama jika belum dipilih atau pilihan tidak valid
    LaunchedEffect(selectedModelId, warnaOptionsForModel) {
        if (warnaOptionsForModel.isNotEmpty() && warnaOptionsForModel.none { it.nama == selectedWarnaKey }) {
            selectedWarnaKey = warnaOptionsForModel.first().nama
        }
    }

    val selectedModelItems = remember(selectedModel, modelItemsWithStok, selectedWarnaKey) {
        val rows = modelItemsWithStok.filter { (it.nama_warna ?: "Standar") == selectedWarnaKey }
        val sizes = (selectedModel?.ukuran_tersedia.orEmpty() + rows.map { it.ukuran })
            .map(::canonicalUkuran)
            .distinct()
            .sortedBy(::ukuranOrderIndex)
        sizes.map { size ->
            val matching = rows.filter { canonicalUkuran(it.ukuran) == size }
            val first = matching.firstOrNull()
            (first ?: StokBarangJadi(
                model_id = selectedStockModelId,
                nama_model = selectedModel?.nama_model.orEmpty(),
                nama_warna = selectedWarnaKey.takeIf { it.isNotBlank() && it != "Standar" },
                ukuran = size
            )).copy(
                ukuran = size,
                stok_tersedia = matching.sumOf { it.stok_tersedia },
                source_ids = matching.flatMap { it.source_ids.ifEmpty { listOf(it.id) } }
            )
        }
    }

    val selectedModelName = selectedModel?.nama_model
        ?: modelItemsWithStok.firstOrNull()?.nama_model
        ?: ""
    val selectedWarnaObj = warnaOptionsForModel.find { it.nama == selectedWarnaKey }
    val totalInput = inputPerUkuran.values.sumOf { it.toIntOrNull() ?: 0 }
    val totalAvailable = selectedModelItems.sumOf { it.stok_tersedia }
    var hijabTotalInput by rememberSaveable { mutableStateOf("") }
    val hijabTotal = hijabTotalInput.toIntOrNull() ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("baju" to "Baju", "hijab" to "Hijab").forEach { (type, label) ->
                Button(
                    onClick = {
                        selectedProductType = type
                        selectedModelId = ""
                        selectedHijabModelId = ""
                        selectedHijabStockId = ""
                        selectedWarnaKey = ""
                        selectedVariantId = ""
                        inputPerUkuran = emptyMap()
                        hijabTotalInput = ""
                        formError = null
                    },
                    modifier = Modifier.weight(1f),
                    colors = if (selectedProductType == type) ButtonDefaults.buttonColors()
                    else ButtonDefaults.outlinedButtonColors()
                ) { Text(label) }
            }
        }

        if (selectedProductType == "baju") {
        // Card: Pilih Model & Warna
        ZqCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Pilih Model & Warna Baju",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Dropdown 1: Model Baju
                ExposedDropdownMenuBox(
                    expanded = dropdownModelExpanded,
                    onExpandedChange = { dropdownModelExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedModelName.ifEmpty { "" },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Model Baju") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownModelExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        isError = formError != null && selectedModelId.isEmpty()
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownModelExpanded,
                        onDismissRequest = { dropdownModelExpanded = false }
                    ) {
                        if (modelOptions.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Stok barang jadi kosong") },
                                onClick = { dropdownModelExpanded = false }
                            )
                        }
                        modelOptions.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model.nama_model) },
                                onClick = {
                                    selectedModelId = model.id
                                    selectedWarnaKey = ""
                                    selectedVariantId = ""
                                    inputPerUkuran = emptyMap()
                                    formError = null
                                    dropdownModelExpanded = false
                                }
                            )
                        }
                    }
                }

                // Dropdown 2: Warna Baju (Tampil di bawah Model Baju)
                if (selectedModelId.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = dropdownWarnaExpanded,
                        onExpandedChange = { dropdownWarnaExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedWarnaKey.ifEmpty { "Pilih Warna" },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Warna Baju") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownWarnaExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownWarnaExpanded,
                            onDismissRequest = { dropdownWarnaExpanded = false }
                        ) {
                            if (warnaOptionsForModel.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Belum ada warna untuk model ini") },
                                    onClick = { dropdownWarnaExpanded = false }
                                )
                            }
                            warnaOptionsForModel.forEach { warna ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            val hexColor = runCatching {
                                                androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(warna.hex))
                                            }.getOrDefault(androidx.compose.ui.graphics.Color.Gray)
                                            Surface(
                                                color = hexColor,
                                                modifier = Modifier
                                                    .padding(end = 8.dp)
                                                    .height(12.dp).width(12.dp),
                                                shape = RoundedCornerShape(999.dp)
                                            ) {}
                                            Text(warna.nama)
                                        }
                                    },
                                    onClick = {
                                        selectedWarnaKey = warna.nama
                                        inputPerUkuran = emptyMap()
                                        formError = null
                                        dropdownWarnaExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (variants.size > 1) {
                    Spacer(modifier = Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = dropdownVariantExpanded,
                        onExpandedChange = { dropdownVariantExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedVariant?.nama_varian.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Add-on penjualan") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownVariantExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownVariantExpanded,
                            onDismissRequest = { dropdownVariantExpanded = false }
                        ) {
                            variants.forEach { variant ->
                                DropdownMenuItem(
                                    text = { Text(variant.nama_varian.ifBlank { "Reguler" }) },
                                    onClick = {
                                        selectedVariantId = variant.id
                                        dropdownVariantExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    if (selectedVariantComponents.any { it.tipe == "aksesori" && it.kelola_stok }) {
                        Text(
                            text = if (missingAddOnStock) "Stok add-on belum terhubung untuk warna ini"
                            else "Stok add-on akan ikut berkurang saat dicatat",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (missingAddOnStock) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (selectedModelItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WarnaChip(
                            namaWarna = selectedWarnaObj?.nama,
                            kodeHexWarna = selectedWarnaObj?.hex,
                        )
                        Text(
                            text = "Stok total: $totalAvailable pcs",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        selectedModelItems.forEach { stok ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    text = "${stok.ukuran} ${stok.stok_tersedia} pcs",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        if (selectedProductType == "hijab") {
            ZqCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Pilih Hijab", style = MaterialTheme.typography.labelLarge)
                    ExposedDropdownMenuBox(
                        expanded = dropdownHijabModelExpanded,
                        onExpandedChange = { dropdownHijabModelExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedHijabModel?.nama_hijab.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Model hijab") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownHijabModelExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                            isError = formError != null && selectedHijabModel == null
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownHijabModelExpanded,
                            onDismissRequest = { dropdownHijabModelExpanded = false }
                        ) {
                            hijabModelOptions.forEach { model ->
                                DropdownMenuItem(
                                    text = { Text(model.nama_hijab) },
                                    onClick = {
                                        selectedHijabModelId = model.id
                                        selectedHijabStockId = ""
                                        dropdownHijabModelExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    if (selectedHijabModel != null) {
                        ExposedDropdownMenuBox(
                            expanded = dropdownHijabWarnaExpanded,
                            onExpandedChange = { dropdownHijabWarnaExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedHijabStock?.nama_warna ?: "Pilih warna",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Warna") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownHijabWarnaExpanded) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                                isError = formError != null && selectedHijabStock == null
                            )
                            ExposedDropdownMenu(
                                expanded = dropdownHijabWarnaExpanded,
                                onDismissRequest = { dropdownHijabWarnaExpanded = false }
                            ) {
                                hijabStockOptions.forEach { stock ->
                                    DropdownMenuItem(
                                        text = { Text(stock.nama_warna ?: "Tanpa warna") },
                                        onClick = {
                                            selectedHijabStockId = stock.id
                                            dropdownHijabWarnaExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = hijabTotalInput,
                        onValueChange = { hijabTotalInput = it; formError = null },
                        label = { Text("Jumlah pcs") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    selectedHijabStock?.let { stock ->
                        Text("Stok tersedia: ${stock.stok_tersedia} pcs", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Card: Jumlah per Ukuran
        if (selectedProductType == "baju") {
        ZqCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Jumlah per Ukuran",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (selectedModelItems.isEmpty()) {
                    Text(
                        text = "Pilih model dan warna terlebih dahulu",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    selectedModelItems.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { stok ->
                                OutlinedTextField(
                                    value = inputPerUkuran[stok.ukuran] ?: "",
                                    onValueChange = { value ->
                                        inputPerUkuran = inputPerUkuran + (stok.ukuran to value)
                                        formError = null
                                    },
                                    label = { Text("${stok.ukuran} (stok: ${stok.stok_tersedia})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    isError = formError != null
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
        }

        // Card: Tujuan & Keterangan
        ZqCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Tujuan & Keterangan",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Dropdown Tujuan Pengiriman (Baku seperti Web ERP)
                ExposedDropdownMenuBox(
                    expanded = dropdownTujuanExpanded,
                    onExpandedChange = { dropdownTujuanExpanded = it }
                ) {
                    OutlinedTextField(
                        value = tujuan.ifEmpty { "" },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tujuan Pengiriman") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownTujuanExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        isError = formError != null && tujuan.isBlank()
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownTujuanExpanded,
                        onDismissRequest = { dropdownTujuanExpanded = false }
                    ) {
                        tujuanOptions.forEach { channel ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(channel.nama)
                                        if (channel.biaya_admin_persen > 0.0) {
                                            Text(
                                                "Admin ${formatDouble(channel.biaya_admin_persen)}%",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    tujuan = channel.nama
                                    formError = null
                                    dropdownTujuanExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (tujuan.isNotBlank()) {
                    Text(
                        "Kanal: ${selectedChannel?.nama ?: tujuan} - Admin ${formatDouble(channelFee)}%",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                OutlinedTextField(
                    value = keterangan,
                    onValueChange = { keterangan = it },
                    label = { Text("Keterangan (opsional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (formError != null) {
            Text(
                text = formError!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        // Ringkasan singkat
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Total keluar: ${if (selectedProductType == "hijab") hijabTotal else totalInput} pcs",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selectedProductType == "baju" && selectedModelItems.isNotEmpty()) {
                Text(
                    text = "Sisa: ${(totalAvailable - totalInput).coerceAtLeast(0)} pcs",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = {
                // Validasi
                if (tujuan.isBlank()) { formError = "Tujuan tidak boleh kosong"; return@Button }

                if (selectedProductType == "hijab") {
                    if (selectedHijabModel == null) { formError = "Pilih model hijab terlebih dahulu"; return@Button }
                    if (hijabTotal <= 0) { formError = "Masukkan jumlah hijab"; return@Button }
                    onSubmit(
                        BarangKeluar(
                            model_id = selectedHijabModel.id,
                            jenis_produk = "hijab",
                            model_hijab_id = selectedHijabModel.id,
                            stok_hijab_id = selectedHijabStock?.id,
                            nama_model = selectedHijabModel.nama_hijab,
                            nama_warna = selectedHijabStock?.nama_warna,
                            warna_id = selectedHijabStock?.warna_id,
                            kode_hex_warna = selectedHijabStock?.kode_hex_warna,
                            harga_jual_per_pcs = hargaHijabKanal(selectedHijabModel),
                            harga_jual_bersih_per_pcs = netSalesValue(hargaHijabKanal(selectedHijabModel), channelFee),
                            harga_produksi_per_pcs = selectedHijabModel.harga_produksi,
                            kanal_penjualan_id = selectedChannel?.id,
                            biaya_admin_persen = channelFee,
                            total_pcs = hijabTotal,
                            tujuan = tujuan.trim(),
                            keterangan = keterangan.ifBlank { null },
                            dicatat_oleh = currentUid
                        ),
                        emptyMap()
                    )
                    selectedHijabModelId = ""
                    selectedHijabStockId = ""
                    hijabTotalInput = ""
                    tujuan = ""
                    keterangan = ""
                    formError = null
                    return@Button
                }

                if (selectedModelId.isEmpty()) { formError = "Pilih model terlebih dahulu"; return@Button }

                val detailList = selectedModelItems.mapNotNull { stok ->
                    val jumlah = inputPerUkuran[stok.ukuran]?.toIntOrNull() ?: 0
                    if (jumlah > 0) {
                        DetailKeluar(
                            ukuran = stok.ukuran,
                            jumlah_pcs = jumlah,
                            harga_jual = hargaBajuKanal(stok.ukuran),
                            harga_jual_bersih = netSalesValue(hargaBajuKanal(stok.ukuran), channelFee),
                            biaya_admin_persen = channelFee,
                            harga_produksi = selectedVariant?.harga_produksi_per_ukuran?.get(stok.ukuran)
                                ?: selectedVariant?.harga_produksi
                                ?: selectedModel?.harga_produksi_per_ukuran?.get(stok.ukuran)
                                ?: selectedModel?.harga_produksi
                        )
                    } else null
                }
                if (detailList.isEmpty()) { formError = "Masukkan jumlah minimal untuk satu ukuran"; return@Button }

                val stokIdPerUkuran = detailList.associate { detail ->
                    val stok = selectedModelItems.first { it.ukuran == detail.ukuran }
                    detail.ukuran to (stok.source_ids.ifEmpty { listOf(stok.id) }).joinToString("|")
                }

                val firstItem = selectedModelItems.firstOrNull()
                val barangKeluar = BarangKeluar(
                    model_id        = selectedModelId,
                    jenis_produk    = "baju",
                    stok_model_id   = selectedStockModelId,
                    nama_model      = selectedModelName,
                    nama_varian     = selectedVariant?.nama_varian,
                    varian_id       = selectedVariant?.id,
                    nama_warna      = firstItem?.nama_warna,
                    warna_id        = selectedModelColorId,
                    kode_hex_warna  = firstItem?.kode_hex_warna,
                    komponen_varian = selectedVariantComponents,
                    kanal_penjualan_id = selectedChannel?.id,
                    biaya_admin_persen = channelFee,
                    detail_keluar   = detailList,
                    total_pcs       = detailList.sumOf { it.jumlah_pcs },
                    tujuan          = tujuan.trim(),
                    keterangan      = keterangan.ifBlank { null },
                    dicatat_oleh    = currentUid
                )

                onSubmit(barangKeluar, stokIdPerUkuran)

                // Reset form
                selectedModelId = ""
                selectedWarnaKey = ""
                selectedVariantId = ""
                inputPerUkuran = emptyMap()
                tujuan = ""
                keterangan = ""
                formError = null
            },
            enabled = !isSubmitting,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(4.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("Catat Keluar")
            }
        }
    }
}

// ─── Tab 3: Buat Order Cutting ──────────────────────────────────────────────

private data class AdminKainInput(
    val kainId: String = "",
    val jumlahStr: String = "",
    val yardPerPcsStr: String = ""
)

private data class AdminKainEstimasi(
    val nama: String,
    val warna: String?,
    val pcs: Int,
    val sisa: Double
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderCuttingTab(
    modelList: List<ModelBaju>,
    warnaList: List<Warna>,
    stokKainList: List<StokKain>,
    karyawanCutting: List<UserProfile>,
    isSubmitting: Boolean,
    onSubmit: (
        model: ModelBaju,
        warnaId: String?,
        warnaNama: String?,
        warnaHex: String?,
        detailUkuran: List<DetailUkuran>,
        kainDigunakan: List<KainDigunakan>,
        penugasan: PenugasanWorker?,
        catatan: String?
    ) -> Unit
) {
    var selectedModel by remember { mutableStateOf<ModelBaju?>(null) }
    var dropdownModelExpanded by remember { mutableStateOf(false) }

    var selectedWarnaId by rememberSaveable { mutableStateOf("") }
    var dropdownWarnaExpanded by remember { mutableStateOf(false) }

    var selectedUkuran by rememberSaveable { mutableStateOf("") }
    var dropdownUkuranExpanded by remember { mutableStateOf(false) }

    var selectedKaryawanId by rememberSaveable { mutableStateOf("") }
    var dropdownKaryawanExpanded by remember { mutableStateOf(false) }

    val kainInputs = remember { mutableStateMapOf<Int, AdminKainInput>() }
    var catatan by rememberSaveable { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedModel) {
        // Reset jumlah & pilihan warna saat model diganti
        selectedWarnaId = ""
        selectedUkuran = ""
        kainInputs.clear()
    }

    val ukuranTersedia = selectedModel?.ukuran_tersedia.orEmpty()
    val warnaTersedia = selectedModel?.warna_tersedia.orEmpty()

    val warnaOptions: List<UIWarnaOption> = if (warnaTersedia.isNotEmpty()) {
        warnaTersedia.map { UIWarnaOption(it.warna_id, it.nama_warna, it.kode_hex) }
    } else {
        warnaList.map { UIWarnaOption(it.id, it.nama_warna, it.kode_hex) }
    }
    val selectedWarnaOption = warnaOptions.find { it.id == selectedWarnaId }

    val selectedKaryawan = karyawanCutting.find { it.uid == selectedKaryawanId }
    val defaultYardPerPcs = selectedModel?.kebutuhan_yard_per_pcs?.get(selectedUkuran)?.takeIf { it > 0.0 }
    val defaultYardPerPcsText = defaultYardPerPcs?.let { formatDouble(it) }.orEmpty()

    val orderedKainKeys = kainInputs.keys.sorted()
    val estimasiPerKain = orderedKainKeys.mapNotNull { key ->
        val input = kainInputs[key] ?: return@mapNotNull null
        val kain = stokKainList.find { it.id == input.kainId } ?: return@mapNotNull null
        val yard = parseDecimal(input.jumlahStr)
        val yardPerPcs = parseDecimal(input.yardPerPcsStr)
        if (yard <= 0.0 || yardPerPcs <= 0.0) return@mapNotNull null
        val pcs = kotlin.math.floor(yard / yardPerPcs).toInt()
        AdminKainEstimasi(
            nama = kain.nama_kain,
            warna = kain.nama_warna,
            pcs = pcs,
            sisa = yard - pcs * yardPerPcs
        )
    }
    val estimasiJadi = estimasiPerKain.minOfOrNull { it.pcs } ?: 0
    val totalPcs = estimasiJadi

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card: Pilih Model
        ZqCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Pilih Model", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(8.dp))
                ExposedDropdownMenuBox(
                    expanded = dropdownModelExpanded,
                    onExpandedChange = { dropdownModelExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedModel?.nama_model ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Model baju") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownModelExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        isError = formError != null && selectedModel == null
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownModelExpanded,
                        onDismissRequest = { dropdownModelExpanded = false }
                    ) {
                        if (modelList.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Belum ada model baju") },
                                onClick = { dropdownModelExpanded = false }
                            )
                        }
                        modelList.forEach { model ->
                            DropdownMenuItem(
                                text = { Text(model.nama_model) },
                                onClick = {
                                    selectedModel = model
                                    formError = null
                                    dropdownModelExpanded = false
                                }
                            )
                        }
                    }
                }
                if (!selectedModel?.deskripsi.isNullOrBlank()) {
                    Text(
                        text = selectedModel!!.deskripsi!!,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }

        // Card: Pilih Warna
        if (selectedModel != null) {
            ZqCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Warna Produksi", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = dropdownWarnaExpanded,
                        onExpandedChange = { dropdownWarnaExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedWarnaOption?.nama ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Warna") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownWarnaExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownWarnaExpanded,
                            onDismissRequest = { dropdownWarnaExpanded = false }
                        ) {
                            if (warnaOptions.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Belum ada pilihan warna") },
                                    onClick = { dropdownWarnaExpanded = false }
                                )
                            }
                            warnaOptions.forEach { warna ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            val hexColor = runCatching {
                                                androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(warna.hex))
                                            }.getOrDefault(androidx.compose.ui.graphics.Color.Gray)
                                            Surface(
                                                color = hexColor,
                                                modifier = Modifier
                                                    .padding(end = 8.dp)
                                                    .height(12.dp).width(12.dp),
                                                shape = RoundedCornerShape(999.dp)
                                            ) {}
                                            Text(warna.nama)
                                        }
                                    },
                                    onClick = {
                                        selectedWarnaId = warna.id
                                        dropdownWarnaExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card: Ukuran Produksi
        if (selectedModel != null && ukuranTersedia.isNotEmpty()) {
            ZqCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Ukuran Produksi", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = dropdownUkuranExpanded,
                        onExpandedChange = { dropdownUkuranExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedUkuran,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            label = { Text("Pilih ukuran") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownUkuranExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth(),
                            isError = formError != null && selectedUkuran.isBlank()
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownUkuranExpanded,
                            onDismissRequest = { dropdownUkuranExpanded = false }
                        ) {
                            ukuranTersedia.forEach { ukuran ->
                                DropdownMenuItem(
                                    text = { Text(ukuran) },
                                    onClick = {
                                        selectedUkuran = ukuran
                                        val defaultText = selectedModel?.kebutuhan_yard_per_pcs?.get(ukuran)?.takeIf { it > 0.0 }?.let { formatDouble(it) }.orEmpty()
                                        kainInputs.keys.toList().forEach { key ->
                                            kainInputs[key] = (kainInputs[key] ?: AdminKainInput()).copy(yardPerPcsStr = defaultText)
                                        }
                                        formError = null
                                        dropdownUkuranExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Jumlah pcs akan otomatis mengikuti estimasi kain.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (selectedModel != null) {
            val totalKain = orderedKainKeys.sumOf { key ->
                parseDecimal(kainInputs[key]?.jumlahStr.orEmpty())
            }

            ZqCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Kain yang digunakan", style = MaterialTheme.typography.labelLarge)
                            Text(
                                text = if (orderedKainKeys.isEmpty()) "Pilih kain untuk order cutting ini" else "${orderedKainKeys.size} kain dipilih",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                val nextKey = ((kainInputs.keys.maxOrNull() ?: -1) + 1)
                                kainInputs[nextKey] = AdminKainInput(yardPerPcsStr = defaultYardPerPcsText)
                                formError = null
                            }
                        ) {
                            Text("+ Tambah")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (orderedKainKeys.isEmpty()) {
                        Text(
                            text = "Belum ada kain dipilih.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        orderedKainKeys.forEachIndexed { index, key ->
                            AdminKainInputRow(
                                nomor = index + 1,
                                entry = kainInputs[key] ?: AdminKainInput(),
                                stokKainList = stokKainList,
                                onPick = { kain ->
                                    kainInputs[key] = (kainInputs[key] ?: AdminKainInput()).copy(kainId = kain.id)
                                    formError = null
                                },
                                onChangeJumlah = { jumlah ->
                                    kainInputs[key] = (kainInputs[key] ?: AdminKainInput()).copy(jumlahStr = normalizeDecimalInput(jumlah))
                                    formError = null
                                },
                                defaultYardPerPcsText = defaultYardPerPcsText,
                                onChangeYardPerPcs = { yardPerPcs ->
                                    kainInputs[key] = (kainInputs[key] ?: AdminKainInput()).copy(yardPerPcsStr = normalizeDecimalInput(yardPerPcs))
                                    formError = null
                                },
                                onRemove = { kainInputs.remove(key) }
                            )
                            if (index < orderedKainKeys.lastIndex) Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    if (totalKain > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Total rencana kain: ${formatDouble(totalKain)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (estimasiPerKain.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Estimasi jadi: $estimasiJadi pcs",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Pembatas dihitung dari kain yang estimasinya paling kecil.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                estimasiPerKain.forEach { est ->
                                    Text(
                                        text = "${est.nama}${est.warna?.let { " - $it" } ?: ""}: ${est.pcs} pcs, sisa ${formatDouble(est.sisa)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card: Penugasan Cutting
        if (selectedModel != null) {
            ZqCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Penugasan Cutting", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = dropdownKaryawanExpanded,
                        onExpandedChange = { dropdownKaryawanExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedKaryawan?.name ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Kepala Cutting") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownKaryawanExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth(),
                            isError = formError != null && selectedKaryawanId.isEmpty()
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownKaryawanExpanded,
                            onDismissRequest = { dropdownKaryawanExpanded = false }
                        ) {
                            if (karyawanCutting.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Belum ada kepala cutting") },
                                    onClick = { dropdownKaryawanExpanded = false }
                                )
                            }
                            karyawanCutting.forEach { k ->
                                DropdownMenuItem(
                                    text = { Text(k.name) },
                                    onClick = {
                                        selectedKaryawanId = k.uid
                                        dropdownKaryawanExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card: Catatan
        if (selectedModel != null) {
            ZqCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Catatan (opsional)", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = catatan,
                        onValueChange = { catatan = it },
                        placeholder = { Text("Misal: priority urgent, info khusus...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (formError != null) {
            Text(
                formError!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Text(
            if (orderedKainKeys.isEmpty()) {
                "Order akan masuk Menunggu Kain. Estimasi diisi saat pembagian kain."
            } else {
                "Estimasi otomatis: $totalPcs pcs${if (selectedUkuran.isNotBlank()) " ukuran $selectedUkuran" else ""}"
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = {
                val model = selectedModel
                if (model == null) { formError = "Pilih model terlebih dahulu"; return@Button }
                if (selectedUkuran.isBlank()) { formError = "Pilih ukuran produksi"; return@Button }
                if (selectedKaryawanId.isEmpty()) { formError = "Pilih kepala cutting"; return@Button }
                if (orderedKainKeys.isNotEmpty() && estimasiJadi <= 0) {
                    formError = "Isi jumlah kain dan yard per pcs sampai estimasi jadi muncul"
                    return@Button
                }
                val detail = listOf(DetailUkuran(selectedUkuran, if (orderedKainKeys.isEmpty()) 0 else estimasiJadi))
                val kainDigunakan = orderedKainKeys.map { key ->
                    val input = kainInputs[key] ?: AdminKainInput()
                    val kain = stokKainList.find { it.id == input.kainId }
                    val jumlah = parseDecimal(input.jumlahStr)
                    if (kain == null) {
                        formError = "Pilih kain pada baris kain #${orderedKainKeys.indexOf(key) + 1}"
                        return@Button
                    }
                    if (jumlah <= 0.0) {
                        formError = "Isi jumlah kain pada ${kain.nama_kain}"
                        return@Button
                    }
                    val yardPerPcs = parseDecimal(input.yardPerPcsStr)
                    if (yardPerPcs <= 0.0) {
                        formError = "Isi kebutuhan yard per pcs pada ${kain.nama_kain}"
                        return@Button
                    }
                    if (jumlah > kain.stok_tersedia) {
                        formError = "Stok ${kain.nama_kain} ${kain.nama_warna.orEmpty()} tidak cukup"
                        return@Button
                    }
                    KainDigunakan(
                        kain_id = kain.id,
                        nama_kain = kain.namaDenganWarna(),
                        satuan = kain.satuan,
                    jumlah_dipakai = jumlah
                    )
                }
                val penugasan = selectedKaryawan?.let { PenugasanWorker(uid = it.uid, nama = it.name) }
                onSubmit(
                    model,
                    selectedWarnaOption?.id,
                    selectedWarnaOption?.nama,
                    selectedWarnaOption?.hex,
                    detail,
                    kainDigunakan,
                    penugasan,
                    catatan.ifBlank { null }
                )
                selectedModel = null
                selectedWarnaId = ""
                selectedUkuran = ""
                selectedKaryawanId = ""
                kainInputs.clear()
                catatan = ""
                formError = null
            },
            enabled = !isSubmitting,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (isSubmitting) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(4.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("Buat Order Cutting")
            }
        }
    }
}

// ─── Tab 4: Hasil Cutting ──────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminKainInputRow(
    nomor: Int,
    entry: AdminKainInput,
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
    val warnaOptions = stokKainList
        .filter { it.nama_kain == selectedJenis }
        .sortedWith(compareBy<StokKain> { it.nama_warna.orEmpty() }.thenBy { it.id })
    val jumlah = parseDecimal(entry.jumlahStr)
    val yardPerPcs = parseDecimal(entry.yardPerPcsStr)
    val estimasiPcs = if (jumlah > 0.0 && yardPerPcs > 0.0) kotlin.math.floor(jumlah / yardPerPcs).toInt() else null
    val estimasiSisa = if (estimasiPcs != null) jumlah - estimasiPcs * yardPerPcs else 0.0
    val stokKurang = selectedKain != null && jumlah > selectedKain.stok_tersedia

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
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
                Text("Kain #$nomor", style = MaterialTheme.typography.labelMedium)
                TextButton(onClick = onRemove) { Text("Hapus") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(
                    expanded = jenisExpanded,
                    onExpandedChange = { jenisExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedJenis,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text("Jenis kain") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(jenisExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = jenisExpanded,
                        onDismissRequest = { jenisExpanded = false }
                    ) {
                        if (jenisOptions.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Belum ada stok kain") },
                                onClick = { jenisExpanded = false }
                            )
                        }
                        jenisOptions.forEach { jenis ->
                            val firstStock = stokKainList
                                .filter { it.nama_kain == jenis }
                                .maxByOrNull { it.stok_tersedia }
                            DropdownMenuItem(
                                text = { Text(jenis) },
                                onClick = {
                                    firstStock?.let(onPick)
                                    jenisExpanded = false
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(
                    expanded = warnaExpanded,
                    onExpandedChange = { warnaExpanded = it && selectedJenis.isNotBlank() },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedKain?.nama_warna.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        enabled = selectedJenis.isNotBlank(),
                        label = { Text("Warna / stok") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(warnaExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = warnaExpanded,
                        onDismissRequest = { warnaExpanded = false }
                    ) {
                        warnaOptions.forEach { kain ->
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
                                                    .background(parseAdminHexColor(hex), CircleShape)
                                            )
                                        }
                                        Text(kain.nama_warna ?: "-")
                                        Spacer(modifier = Modifier.weight(1f))
                                        Text(
                                            "${formatDouble(kain.stok_tersedia)} ${kain.satuan}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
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
                    label = { Text("Dipakai (${selectedKain?.satuan ?: "unit"})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = stokKurang,
                    supportingText = {
                        selectedKain?.let { kain ->
                            val sisa = kain.stok_tersedia - jumlah
                            Text(
                                if (stokKurang) "Stok ${formatDouble(kain.stok_tersedia)}"
                                else "Sisa ${formatDouble(sisa.coerceAtLeast(0.0))}"
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = entry.yardPerPcsStr,
                    onValueChange = onChangeYardPerPcs,
                    label = { Text("Yard / pcs") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    supportingText = {
                        if (defaultYardPerPcsText.isNotBlank()) Text("Master: $defaultYardPerPcsText yard/pcs")
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            if (estimasiPcs != null) {
                Text(
                    text = "~ $estimasiPcs pcs dari kain ini, sisa ${formatDouble(estimasiSisa)} ${selectedKain?.satuan ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun parseAdminHexColor(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        Color.Gray
    }
}

private fun formatDouble(value: Double): String {
    val rounded = java.math.BigDecimal.valueOf(value)
        .setScale(1, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros()
    return java.text.DecimalFormat("#,##0.#", java.text.DecimalFormatSymbols(java.util.Locale.forLanguageTag("id-ID")))
        .format(rounded)
}

private fun parseDecimal(value: String): Double {
    return value.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
}

private fun normalizeDecimalInput(value: String): String {
    return value.replace(',', '.')
}

private fun cuttingAssignmentRows(batches: List<BatchProduksi>): List<BatchProduksi> {
    return batches
        .distinctBy { it.id }
        .filter { it.status in listOf("PENDING_CUTTING", "CUTTING_IN_PROGRESS", "CUTTING_DONE") }
        .filter { !it.dari_potongan }
        .sortedByDescending { it.createdAt?.seconds ?: 0L }
}

private data class CuttingRekapGroup(
    val nama: String,
    val rows: List<BatchProduksi>,
    val totalPcs: Int,
    val totalKain: String
)

private fun cuttingAssignmentGroups(rows: List<BatchProduksi>): List<CuttingRekapGroup> {
    return rows
        .groupBy { it.penugasan?.cutting?.nama?.takeIf { nama -> nama.isNotBlank() } ?: "Belum ditugaskan" }
        .map { (nama, groupRows) ->
            CuttingRekapGroup(
                nama = nama,
                rows = groupRows.sortedByDescending { it.createdAt?.seconds ?: 0L },
                totalPcs = groupRows.sumOf { it.total_pcs },
                totalKain = batchTotalKainGroupText(groupRows)
            )
        }
        .sortedBy { it.nama }
}

private fun batchJenisKainText(batch: BatchProduksi): String {
    return batch.kain_digunakan
        .joinToString(", ") { it.nama_kain }
        .ifBlank { "-" }
}

private fun batchTotalKainText(batch: BatchProduksi): String {
    return batch.kain_digunakan
        .joinToString(", ") { "${formatDouble(it.jumlah_dipakai)} ${it.satuan}" }
        .ifBlank { "-" }
}

private fun batchTotalKainGroupText(rows: List<BatchProduksi>): String {
    return rows
        .flatMap { it.kain_digunakan }
        .groupBy { "${it.nama_kain}__${it.satuan}" }
        .map { (key, items) ->
            val parts = key.split("__")
            "${parts.first()} ${formatDouble(items.sumOf { it.jumlah_dipakai })} ${parts.getOrElse(1) { "" }}".trim()
        }
        .joinToString(", ")
        .ifBlank { "-" }
}

private fun batchUkuranText(batch: BatchProduksi): String {
    return batch.detail_ukuran
        .filter { it.jumlah_pcs > 0 }
        .sortedBy { it.ukuran }
        .joinToString(", ") { "${it.ukuran}: ${it.jumlah_pcs}" }
        .ifBlank { "-" }
}

private fun batchYardPerPcsText(batch: BatchProduksi): String {
    val totalYard = batch.kain_digunakan
        .filter { it.satuan.equals("yard", ignoreCase = true) }
        .sumOf { it.jumlah_dipakai }
    val totalPcs = batch.total_pcs.takeIf { it > 0 } ?: (batch.pcs_saat_ini ?: 0)
    if (totalYard <= 0.0 || totalPcs <= 0) return "-"
    return "${formatDouble(totalYard / totalPcs)} yd/pcs"
}

private fun exportCuttingRekapPdf(context: Context, rows: List<BatchProduksi>): Result<Unit> = runCatching {
    val document = PdfDocument()
    val pageWidth = 842
    val pageHeight = 595
    val margin = 28f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10f
        color = android.graphics.Color.rgb(17, 24, 39)
    }
    val headerPaint = Paint(paint).apply {
        textSize = 16f
        isFakeBoldText = true
    }
    val tableHeaderPaint = Paint(paint).apply {
        textSize = 9f
        isFakeBoldText = true
        color = android.graphics.Color.WHITE
    }
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(229, 231, 235)
        strokeWidth = 1f
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun text(value: String, max: Int): String {
        return if (value.length <= max) value else value.take(max - 1) + "..."
    }

    var pageNumber = 1
    var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
    var canvas = page.canvas
    var y = margin

    fun drawPageHeader() {
        y = margin
        canvas.drawText("Rekap Penugasan Cutting", margin, y, headerPaint)
        y += 16f
        paint.textSize = 9f
        canvas.drawText("Dipisahkan per kepala cutting.", margin, y, paint)
        y += 14f
    }

    fun drawTableHeader() {
        fillPaint.color = android.graphics.Color.rgb(17, 24, 39)
        canvas.drawRect(margin, y, pageWidth - margin, y + 22f, fillPaint)
        canvas.drawText("Model", margin + 6f, y + 15f, tableHeaderPaint)
        canvas.drawText("Warna", margin + 150f, y + 15f, tableHeaderPaint)
        canvas.drawText("Jenis Kain", margin + 245f, y + 15f, tableHeaderPaint)
        canvas.drawText("Total Kain", margin + 375f, y + 15f, tableHeaderPaint)
        canvas.drawText("PCS", margin + 485f, y + 15f, tableHeaderPaint)
        canvas.drawText("Yard/Pcs", margin + 535f, y + 15f, tableHeaderPaint)
        canvas.drawText("Ukuran", margin + 605f, y + 15f, tableHeaderPaint)
        y += 26f
    }

    fun newPage() {
        document.finishPage(page)
        pageNumber += 1
        page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        canvas = page.canvas
        drawPageHeader()
    }

    drawPageHeader()
    paint.textSize = 8.5f

    cuttingAssignmentGroups(rows).forEach { group ->
        if (y > pageHeight - 58f) newPage()
        paint.textSize = 10f
        paint.isFakeBoldText = true
        canvas.drawText("${group.nama} - ${group.totalPcs} pcs", margin, y, paint)
        paint.isFakeBoldText = false
        paint.textSize = 8f
        y += 12f
        canvas.drawText(text("Total kain: ${group.totalKain}", 120), margin, y, paint)
        y += 8f
        drawTableHeader()
        paint.textSize = 8.5f
        group.rows.forEach { batch ->
            if (y > pageHeight - 38f) {
                newPage()
                paint.textSize = 10f
                paint.isFakeBoldText = true
                canvas.drawText("${group.nama} - lanjutan", margin, y, paint)
                paint.isFakeBoldText = false
                y += 12f
                drawTableHeader()
                paint.textSize = 8.5f
            }
            canvas.drawText(text(batch.nama_model, 26), margin + 6f, y + 12f, paint)
            canvas.drawText(text(batch.nama_warna ?: "-", 16), margin + 150f, y + 12f, paint)
            canvas.drawText(text(batchJenisKainText(batch), 22), margin + 245f, y + 12f, paint)
            canvas.drawText(text(batchTotalKainText(batch), 18), margin + 375f, y + 12f, paint)
            canvas.drawText("${batch.total_pcs}", margin + 485f, y + 12f, paint)
            canvas.drawText(batchYardPerPcsText(batch), margin + 535f, y + 12f, paint)
            canvas.drawText(text(batchUkuranText(batch), 34), margin + 605f, y + 12f, paint)
            canvas.drawLine(margin, y + 20f, pageWidth - margin, y + 20f, linePaint)
            y += 22f
        }
        y += 10f
    }

    document.finishPage(page)
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, "rekap-penugasan-cutting.pdf")
    FileOutputStream(file).use { output -> document.writeTo(output) }
    document.close()

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Export Rekap Cutting"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RekapCuttingTab(
    batches: List<BatchProduksi>,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val rows = remember(batches) { cuttingAssignmentRows(batches) }
    val groups = remember(rows) { cuttingAssignmentGroups(rows) }
    var exportError by remember { mutableStateOf<String?>(null) }

    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ZqCard(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Rekap Penugasan Cutting", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Menampilkan batch cutting pertama kali ditugaskan, sebelum diproses ke jahit.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                        Button(
                            onClick = {
                                exportError = exportCuttingRekapPdf(context, rows).exceptionOrNull()?.message
                            },
                            enabled = rows.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Export PDF")
                        }
                        exportError?.let {
                            Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            if (!isLoading && rows.isEmpty()) {
                item { EmptyScreen("Belum ada penugasan cutting") }
            } else {
                groups.forEach { group ->
                    item(key = "head-${group.nama}") {
                        ZqCard(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(group.nama, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${group.rows.size} batch · ${group.totalPcs} pcs",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                                )
                                Text(
                                    "Total kain: ${group.totalKain}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }

                    item(key = "table-${group.nama}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Model", Modifier.weight(1.1f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("Jenis Kain", Modifier.weight(1f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("Total Kain", Modifier.weight(0.8f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("Est.", Modifier.weight(0.6f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    items(group.rows, key = { it.id }) { batch ->
                        ZqCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Column(Modifier.weight(1.1f)) {
                                        Text(batch.nama_model, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(batch.kode(), fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                                        Text(batch.nama_warna ?: "-", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(batchJenisKainText(batch), Modifier.weight(1f), fontSize = 11.sp)
                                    Text(batchTotalKainText(batch), Modifier.weight(0.8f), fontSize = 11.sp)
                                    Text("${batch.total_pcs}", Modifier.weight(0.6f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                        Text(
                                            batchYardPerPcsText(batch),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                        Text(
                                            batch.status,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(batchUkuranText(batch), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HasilCuttingTab(
    batches: List<BatchProduksi>,
    karyawanJahit: List<UserProfile>,
    isLoading: Boolean,
    isSubmitting: Boolean,
    onRefresh: () -> Unit,
    onProsesKeJahit: (BatchProduksi, PenugasanWorker) -> Unit,
    onBatalkanCutting: (BatchProduksi) -> Unit
) {
    val selectedJahitByBatch = remember { mutableStateMapOf<String, String>() }
    val expandedJahitByBatch = remember { mutableStateMapOf<String, Boolean>() }
    var selectedStatusMenu by rememberSaveable { mutableStateOf("pending") }
    var cancelTarget by remember { mutableStateOf<BatchProduksi?>(null) }
    val uniqueBatches = remember(batches) { batches.distinctBy { it.id } }
    val pendingBatches = remember(uniqueBatches) {
        uniqueBatches.filter { it.status in listOf("PENDING_KAIN", "PENDING_CUTTING") }
    }
    val prosesBatches = remember(uniqueBatches) {
        uniqueBatches.filter {
            it.status in listOf("CUTTING_IN_PROGRESS", "JAHIT_IN_PROGRESS", "STEAM_IN_PROGRESS")
        }
    }
    val selesaiBatches = remember(uniqueBatches) {
        val assignedSourceIds = uniqueBatches
            .filter { it.status == "CUTTING_DONE" && it.dari_potongan && !it.sumber_batch_id.isNullOrBlank() }
            .mapNotNull { it.sumber_batch_id }
            .toSet()
        uniqueBatches.filter { batch ->
            batch.status in listOf("CUTTING_DONE", "JAHIT_DONE", "STEAM_DONE") &&
                (batch.dari_potongan || batch.id !in assignedSourceIds)
        }
    }
    val visibleBatches = when (selectedStatusMenu) {
        "pending" -> pendingBatches
        "proses" -> prosesBatches
        else -> selesaiBatches
    }
    val emptyMessage = when (selectedStatusMenu) {
        "pending" -> "Belum ada cutting pending"
        "proses" -> "Belum ada cutting yang sedang diproses"
        else -> "Belum ada cutting selesai"
    }

    cancelTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) cancelTarget = null },
            title = { Text("Batalkan order cutting?") },
            text = {
                Text("Stok kain yang sudah dipakai untuk ${target.nama_model} akan dikembalikan.")
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        onBatalkanCutting(target)
                        cancelTarget = null
                    }
                ) { Text("Batalkan") }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSubmitting,
                    onClick = { cancelTarget = null }
                ) { Text("Tutup") }
            }
        )
    }

    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusMenuButton(
                        label = "Pending",
                        count = pendingBatches.size,
                        selected = selectedStatusMenu == "pending",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedStatusMenu = "pending" }
                    )
                    StatusMenuButton(
                        label = "Proses",
                        count = prosesBatches.size,
                        selected = selectedStatusMenu == "proses",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedStatusMenu = "proses" }
                    )
                    StatusMenuButton(
                        label = "Selesai",
                        count = selesaiBatches.size,
                        selected = selectedStatusMenu == "selesai",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedStatusMenu = "selesai" }
                    )
                }
            }

            if (!isLoading && visibleBatches.isEmpty()) {
                item { EmptyScreen(emptyMessage) }
            } else {
                items(visibleBatches, key = { it.id }) { batch ->
                    val sudahDitugaskanJahit = batch.status == "CUTTING_DONE" && batch.dari_potongan
                    val siapDitugaskanJahit = batch.status == "CUTTING_DONE" && !batch.dari_potongan
                    val cardColor = when {
                        sudahDitugaskanJahit -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        siapDitugaskanJahit -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        batch.status == "CUTTING_IN_PROGRESS" -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.surface
                    }
                    ZqCard(modifier = Modifier.fillMaxWidth(), color = cardColor) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${batch.nama_model}\n${batch.kode()}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusChip(batch.status)
                            }
                            if (!batch.nama_warna.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                WarnaChip(batch.nama_warna, batch.kode_hex_warna)
                            }
                            if (sudahDitugaskanJahit || siapDitugaskanJahit) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (sudahDitugaskanJahit) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = if (sudahDitugaskanJahit)
                                            "Sudah ditugaskan ke Jahit${batch.penugasan?.jahit?.nama?.let { ": $it" } ?: ""}"
                                        else "Siap ditugaskan ke Jahit",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (sudahDitugaskanJahit) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Total: ${batch.total_pcs} pcs",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Saat ini: ${batch.pcs_saat_ini ?: batch.total_pcs} pcs",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (batch.detail_ukuran.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Hasil cutting per ukuran",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    batch.detail_ukuran.sortedBy { it.ukuran }.forEach { detail ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text(
                                                text = "${detail.ukuran} ${detail.jumlah_pcs} pcs",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (batch.kain_digunakan.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Kain dipakai",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                batch.kain_digunakan.forEach { kain ->
                                    Text(
                                        text = "${kain.nama_kain}: ${formatDouble(kain.jumlah_dipakai)} ${kain.satuan}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (batch.status != "COMPLETED") {
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    onClick = { cancelTarget = batch },
                                    enabled = !isSubmitting,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Batalkan Order")
                                }
                            }
                            if (siapDitugaskanJahit) {
                                val selectedUid = selectedJahitByBatch[batch.id].orEmpty()
                                val selectedJahit = karyawanJahit.find { it.uid == selectedUid }
                                val expanded = expandedJahitByBatch[batch.id] ?: false

                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Proses ke Jahit",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        ExposedDropdownMenuBox(
                                            expanded = expanded,
                                            onExpandedChange = { expandedJahitByBatch[batch.id] = it }
                                        ) {
                                            OutlinedTextField(
                                                value = selectedJahit?.name.orEmpty(),
                                                onValueChange = {},
                                                readOnly = true,
                                                singleLine = true,
                                                label = { Text("Kepala Jahit") },
                                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                                modifier = Modifier
                                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                                    .fillMaxWidth()
                                            )
                                            ExposedDropdownMenu(
                                                expanded = expanded,
                                                onDismissRequest = { expandedJahitByBatch[batch.id] = false }
                                            ) {
                                                if (karyawanJahit.isEmpty()) {
                                                    DropdownMenuItem(
                                                        text = { Text("Belum ada kepala jahit") },
                                                        onClick = { expandedJahitByBatch[batch.id] = false }
                                                    )
                                                }
                                                karyawanJahit.forEach { pekerja ->
                                                    DropdownMenuItem(
                                                        text = { Text(pekerja.name) },
                                                        onClick = {
                                                            selectedJahitByBatch[batch.id] = pekerja.uid
                                                            expandedJahitByBatch[batch.id] = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                val pekerja = selectedJahit ?: return@Button
                                                onProsesKeJahit(
                                                    batch,
                                                    PenugasanWorker(uid = pekerja.uid, nama = pekerja.name)
                                                )
                                            },
                                            enabled = !isSubmitting && selectedJahit != null,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            if (isSubmitting) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary
                                                )
                                            } else {
                                                Text("Proses ke Jahit")
                                            }
                                        }
                                    }
                                }
                            }
                            val penugasan = batch.penugasan
                            if (penugasan != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = listOfNotNull(
                                        penugasan.cutting?.let { "Cutting: ${it.nama}" },
                                        penugasan.jahit?.let { "Jahit: ${it.nama}" },
                                        penugasan.steam?.let { "Steam: ${it.nama}" }
                                    ).joinToString("  ·  "),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusMenuButton(
    label: String,
    count: Int,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        tonalElevation = if (selected) 0.dp else 1.dp,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = contentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("$count", color = contentColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private data class UIWarnaOption(
    val id: String,
    val nama: String,
    val hex: String
)

