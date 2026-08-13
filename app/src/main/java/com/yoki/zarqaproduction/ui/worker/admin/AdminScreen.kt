package com.yoki.zarqaproduction.ui.worker.admin

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.data.model.BarangKeluar
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailKeluar
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.PenugasanWorker
import com.yoki.zarqaproduction.data.model.StokBarangJadi
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.Warna
import com.yoki.zarqaproduction.ui.common.EmptyScreen
import com.yoki.zarqaproduction.ui.common.StatusChip
import com.yoki.zarqaproduction.ui.common.WarnaChip
import com.yoki.zarqaproduction.ui.worker.WorkerActivity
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
    val warnaList by viewModel.warnaList.collectAsStateWithLifecycle()
    val karyawanCutting by viewModel.karyawanCutting.collectAsStateWithLifecycle()
    val batchSelesai by viewModel.batchSelesai.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(initialPage = selectedTab, pageCount = { 4 })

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
            TopAppBar(
                title = {
                    Column {
                        Text("Admin Gudang")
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
        Column(modifier = Modifier.padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Stok Jadi") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Catat Keluar") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Order Cutting") }
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = { Text("Hasil Cutting") }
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
                        isSubmitting = isSubmitting,
                        currentUid = userProfile.uid,
                        onSubmit = { barangKeluar, stokIdPerUkuran ->
                            viewModel.catatKeluar(barangKeluar, stokIdPerUkuran) { success ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (success) "Barang keluar berhasil dicatat!"
                                        else "Gagal menyimpan. Coba lagi."
                                    )
                                }
                            }
                        }
                    )
                    2 -> OrderCuttingTab(
                        modelList = modelList,
                        warnaList = warnaList,
                        karyawanCutting = karyawanCutting,
                        isSubmitting = isSubmitting,
                        currentUid = userProfile.uid,
                        onSubmit = { model, warnaId, warnaNama, warnaHex, detailUkuran, penugasan, catatan ->
                            viewModel.buatOrderCutting(
                                model = model,
                                warnaId = warnaId,
                                warnaNama = warnaNama,
                                warnaHex = warnaHex,
                                detailUkuran = detailUkuran,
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
                        }
                    )
                    3 -> HasilCuttingTab(
                        batches = batchSelesai,
                        isLoading = isLoading,
                        onRefresh = viewModel::loadBatchSelesai
                    )
                }
            }
        }
    }
}

// ─── Tab 1: Stok Barang Jadi ────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StokTab(
    stokList: List<StokBarangJadi>,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    // Group by model_id
    val grouped = stokList.groupBy { it.model_id }

    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        if (!isLoading && stokList.isEmpty()) {
            EmptyScreen("Stok barang jadi kosong")
        } else {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                grouped.forEach { (_, items) ->
                    val first = items.first()
                    val totalTersedia = items.sumOf { it.stok_tersedia }

                    item(key = first.model_id) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(1.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = first.nama_model,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    WarnaChip(first.nama_warna, first.kode_hex_warna)
                                }
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Total tersedia",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "$totalTersedia pcs",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "${items.size} ukuran",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Rincian ukuran",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items.sortedBy { it.ukuran }.forEach { stok ->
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
            }
        }
    }
}

// ─── Tab 2: Catat Barang Keluar ─────────────────────────────────────────────

// ─── Tab 2: Catat Barang Keluar ─────────────────────────────────────────────

private val TUJUAN_PENGIRIMAN_OPTIONS = listOf(
    "Gudang Central",
    "Shopee",
    "Tiktok",
    "Lazada",
    "Tokopedia",
    "Web E-Commerce"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CatatKeluarTab(
    stokList: List<StokBarangJadi>,
    isSubmitting: Boolean,
    currentUid: String,
    onSubmit: (BarangKeluar, Map<String, Int>) -> Unit
) {
    // Hanya model yang masih ada stok
    val modelOptions = stokList
        .filter { it.stok_tersedia > 0 }
        .groupBy { it.model_id }
        .keys
        .toList()

    var selectedModelId by rememberSaveable { mutableStateOf("") }
    var dropdownModelExpanded by remember { mutableStateOf(false) }

    var selectedWarnaKey by rememberSaveable { mutableStateOf("") }
    var dropdownWarnaExpanded by remember { mutableStateOf(false) }

    var tujuan by rememberSaveable { mutableStateOf("") }
    var dropdownTujuanExpanded by remember { mutableStateOf(false) }
    var keterangan by rememberSaveable { mutableStateOf("") }
    // Map ukuran → jumlah yang diinput
    var inputPerUkuran by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var formError by remember { mutableStateOf<String?>(null) }

    // Opsi warna untuk model yang dipilih
    val modelItemsWithStok = stokList.filter { it.model_id == selectedModelId && it.stok_tersedia > 0 }
    val warnaOptionsForModel = modelItemsWithStok
        .map { UIWarnaOption(it.nama_warna ?: "Standar", it.nama_warna ?: "Standar", it.kode_hex_warna ?: "") }
        .distinctBy { it.nama }

    // Auto-select warna pertama jika belum dipilih atau pilihan tidak valid
    LaunchedEffect(selectedModelId, warnaOptionsForModel) {
        if (warnaOptionsForModel.isNotEmpty() && warnaOptionsForModel.none { it.nama == selectedWarnaKey }) {
            selectedWarnaKey = warnaOptionsForModel.first().nama
        }
    }

    val selectedModelItems = modelItemsWithStok
        .filter { (it.nama_warna ?: "Standar") == selectedWarnaKey }
        .sortedBy { it.ukuran }

    val selectedModelName = modelItemsWithStok.firstOrNull()?.nama_model ?: ""
    val selectedWarnaObj = warnaOptionsForModel.find { it.nama == selectedWarnaKey }
    val totalInput = inputPerUkuran.values.sumOf { it.toIntOrNull() ?: 0 }
    val totalAvailable = selectedModelItems.sumOf { it.stok_tersedia }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card: Pilih Model & Warna
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(1.dp)
        ) {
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
                        modelOptions.forEach { modelId ->
                            val namaModel = stokList.first { it.model_id == modelId }.nama_model
                            DropdownMenuItem(
                                text = { Text(namaModel) },
                                onClick = {
                                    selectedModelId = modelId
                                    selectedWarnaKey = ""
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

        // Card: Jumlah per Ukuran
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(1.dp)
        ) {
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

        // Card: Tujuan & Keterangan
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(1.dp)
        ) {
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
                        TUJUAN_PENGIRIMAN_OPTIONS.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt) },
                                onClick = {
                                    tujuan = opt
                                    formError = null
                                    dropdownTujuanExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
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
                text = "Total keluar: $totalInput pcs",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (selectedModelItems.isNotEmpty()) {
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
                if (selectedModelId.isEmpty()) { formError = "Pilih model terlebih dahulu"; return@Button }
                if (tujuan.isBlank()) { formError = "Tujuan tidak boleh kosong"; return@Button }

                val detailList = selectedModelItems.mapNotNull { stok ->
                    val jumlah = inputPerUkuran[stok.ukuran]?.toIntOrNull() ?: 0
                    if (jumlah > 0) DetailKeluar(stok.ukuran, jumlah) else null
                }
                if (detailList.isEmpty()) { formError = "Masukkan jumlah minimal untuk satu ukuran"; return@Button }

                val melebihi = detailList.find { detail ->
                    val stok = selectedModelItems.find { it.ukuran == detail.ukuran }
                    (stok?.stok_tersedia ?: 0) < detail.jumlah_pcs
                }
                if (melebihi != null) {
                    formError = "Jumlah ukuran ${melebihi.ukuran} melebihi stok tersedia"
                    return@Button
                }

                val stokIdPerUkuran = detailList.associate { detail ->
                    val stok = selectedModelItems.first { it.ukuran == detail.ukuran }
                    stok.id to detail.jumlah_pcs
                }

                val firstItem = selectedModelItems.firstOrNull()
                val barangKeluar = BarangKeluar(
                    model_id        = selectedModelId,
                    nama_model      = selectedModelName,
                    nama_warna      = firstItem?.nama_warna,
                    kode_hex_warna  = firstItem?.kode_hex_warna,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderCuttingTab(
    modelList: List<ModelBaju>,
    warnaList: List<Warna>,
    karyawanCutting: List<UserProfile>,
    isSubmitting: Boolean,
    currentUid: String,
    onSubmit: (
        model: ModelBaju,
        warnaId: String?,
        warnaNama: String?,
        warnaHex: String?,
        detailUkuran: List<DetailUkuran>,
        penugasan: PenugasanWorker?,
        catatan: String?
    ) -> Unit
) {
    var selectedModel by remember { mutableStateOf<ModelBaju?>(null) }
    var dropdownModelExpanded by remember { mutableStateOf(false) }

    var selectedWarnaId by rememberSaveable { mutableStateOf("") }
    var dropdownWarnaExpanded by remember { mutableStateOf(false) }

    var selectedKaryawanId by rememberSaveable { mutableStateOf("") }
    var dropdownKaryawanExpanded by remember { mutableStateOf(false) }

    val jumlahPerUkuran = remember { mutableStateMapOf<String, String>() }
    var catatan by rememberSaveable { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedModel) {
        // Reset jumlah & pilihan warna saat model diganti
        selectedWarnaId = ""
        jumlahPerUkuran.clear()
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

    val totalPcs = ukuranTersedia.sumOf { (jumlahPerUkuran[it] ?: "0").toIntOrNull() ?: 0 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card: Pilih Model
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(1.dp)
        ) {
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(1.dp)
            ) {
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

        // Card: Jumlah per Ukuran
        if (selectedModel != null && ukuranTersedia.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(1.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Jumlah per Ukuran", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(8.dp))
                    ukuranTersedia.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { ukuran ->
                                OutlinedTextField(
                                    value = jumlahPerUkuran[ukuran] ?: "",
                                    onValueChange = { v ->
                                        jumlahPerUkuran[ukuran] = v
                                        formError = null
                                    },
                                    label = { Text(ukuran) },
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
            }
        }

        // Card: Penugasan Cutting
        if (selectedModel != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(1.dp)
            ) {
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(1.dp)
            ) {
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
            "Total: $totalPcs pcs",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(
            onClick = {
                val model = selectedModel
                if (model == null) { formError = "Pilih model terlebih dahulu"; return@Button }
                if (selectedKaryawanId.isEmpty()) { formError = "Pilih kepala cutting"; return@Button }
                val detail = ukuranTersedia.mapNotNull { u ->
                    val qty = (jumlahPerUkuran[u] ?: "0").toIntOrNull() ?: 0
                    if (qty > 0) DetailUkuran(u, qty) else null
                }
                if (detail.isEmpty()) { formError = "Isi jumlah minimal satu ukuran"; return@Button }
                val penugasan = selectedKaryawan?.let { PenugasanWorker(uid = it.uid, nama = it.name) }
                onSubmit(
                    model,
                    selectedWarnaOption?.id,
                    selectedWarnaOption?.nama,
                    selectedWarnaOption?.hex,
                    detail,
                    penugasan,
                    catatan.ifBlank { null }
                )
                selectedModel = null
                selectedWarnaId = ""
                selectedKaryawanId = ""
                jumlahPerUkuran.clear()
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
private fun HasilCuttingTab(
    batches: List<BatchProduksi>,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        if (!isLoading && batches.isEmpty()) {
            EmptyScreen("Belum ada batch yang selesai")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(batches, key = { it.id }) { batch ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(1.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    batch.nama_model,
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

private data class UIWarnaOption(
    val id: String,
    val nama: String,
    val hex: String
)

