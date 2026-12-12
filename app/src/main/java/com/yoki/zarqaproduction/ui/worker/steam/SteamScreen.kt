@file:OptIn(ExperimentalMaterial3Api::class)

package com.yoki.zarqaproduction.ui.worker.steam

import com.yoki.zarqaproduction.ui.common.ZqCard
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yoki.zarqaproduction.data.model.PekerjaanSteam
import com.yoki.zarqaproduction.data.model.SteamDashboard
import com.yoki.zarqaproduction.data.model.SteamProduct
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.ui.theme.zqIndigoCard
import kotlinx.coroutines.launch
import java.time.ZoneId

@Composable
fun SteamScreen(
    userProfile: UserProfile,
    unreadCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onOpenHasilKerja: () -> Unit = {},
    viewModel: SteamViewModel = viewModel()
) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val dashboard by viewModel.dashboard.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PekerjaanSteam?>(null) }
    val form = rememberSteamFormState()

    LaunchedEffect(userProfile.uid) { viewModel.initialize(userProfile.uid) }
    LaunchedEffect(error) {
        error?.let {
            viewModel.clearError()
            scope.launch { snackbar.showSnackbar(it) }
        }
    }

    if (showProfile) {
        SteamProfileScreen(
            userProfile = userProfile,
            dashboard = dashboard,
            onBack = { showProfile = false },
            onOpenHasilKerja = onOpenHasilKerja
        )
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text("Steam", fontWeight = FontWeight.Bold)
                            Text(
                                userProfile.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    actions = {
                        IconButton(onClick = onOpenNotifications) {
                            BadgedBox(badge = { if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else "$unreadCount") } }) {
                                Icon(Icons.Outlined.Notifications, contentDescription = "Notifikasi")
                            }
                        }
                        IconButton(onClick = { showProfile = true }) {
                            Icon(Icons.Outlined.AccountCircle, contentDescription = "Profil")
                        }
                    }
                )
                PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Catat") })
                    Tab(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        text = { Text(if (jobs.isEmpty()) "Belum dibayar" else "Belum dibayar (${jobs.size})") }
                    )
                }
            }
        }
    ) { innerPadding ->
        val content = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)
        if (tab == 0) {
            val selected = products.firstOrNull { it.isHijab == form.isHijab && it.id == form.productId }
            Column(
                content.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                EarningsCard(dashboard)
                ZqCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Catat hasil steam", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        SteamFormFields(form, products, selected, enabled = !isSaving)
                        SaveButton(form, selected, isSaving) { product ->
                            viewModel.save(form.toInput(product), userProfile.name) { success ->
                                if (success) {
                                    form.reset()
                                    scope.launch { snackbar.showSnackbar("Pekerjaan steam tersimpan.") }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            UnpaidList(content, jobs, dashboard, isLoading, onRefresh = viewModel::load) { editing = it }
        }
    }

    editing?.let { job ->
        EditSheet(
            job = job,
            products = products,
            isSaving = isSaving,
            onDismiss = { editing = null }
        ) { input ->
            viewModel.save(input, userProfile.name, editing = job) { success ->
                if (success) {
                    editing = null
                    scope.launch { snackbar.showSnackbar("Perubahan tersimpan.") }
                }
            }
        }
    }
}

/** Satu-satunya kartu indigo di layar: pendapatan hari, minggu, bulan. */
@Composable
private fun EarningsCard(dashboard: SteamDashboard) {
    val soft = Color.White.copy(alpha = 0.75f)
    Surface(color = zqIndigoCard(), contentColor = Color.White, shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text("Pendapatan hari ini", style = MaterialTheme.typography.labelLarge, color = soft)
                Text(formatRupiah(dashboard.todayEarnings), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("${dashboard.todayPcs} pcs disteam", style = MaterialTheme.typography.bodySmall, color = soft)
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.2f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(
                    Triple("Minggu ini", dashboard.weekEarnings, dashboard.weekPcs),
                    Triple("Bulan ini", dashboard.monthEarnings, dashboard.monthPcs)
                ).forEach { (label, amount, pcs) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = soft)
                        Text(formatRupiah(amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("$pcs pcs", style = MaterialTheme.typography.bodySmall, color = soft)
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveButton(
    form: SteamFormState,
    selected: SteamProduct?,
    isSaving: Boolean,
    onSave: (SteamProduct) -> Unit
) {
    val kurang = form.kekurangan(selected)
    Button(
        onClick = { selected?.let(onSave) },
        enabled = !isSaving && kurang == null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        if (isSaving) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Text(kurang ?: "Simpan ${form.jumlah} pcs", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun UnpaidList(
    modifier: Modifier,
    jobs: List<PekerjaanSteam>,
    dashboard: SteamDashboard,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onEdit: (PekerjaanSteam) -> Unit
) {
    val perHari = jobs.groupBy { it.timestamp?.toDate()?.toInstant()?.atZone(ZoneId.systemDefault())?.toLocalDate() }
        .toList()

    LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(formatRupiah(dashboard.unpaidEarnings), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${dashboard.unpaidPcs} pcs menunggu dibayar. Hilang dari daftar setelah gaji dicatat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefresh, enabled = !isLoading) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Muat ulang")
                }
            }
        }
        if (isLoading && jobs.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() } }
        } else if (jobs.isEmpty()) {
            item {
                Text(
                    "Tidak ada pekerjaan yang menunggu pembayaran. Catat hasil steam di tab Catat.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }
        perHari.forEach { (date, list) ->
            item(key = "hari-$date") {
                Text(
                    date?.let(::formatHari) ?: "Tanpa tanggal",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
            items(list, key = { it.id }) { job -> JobRow(job) { onEdit(job) } }
        }
    }
}

@Composable
private fun JobRow(job: PekerjaanSteam, onEdit: () -> Unit) {
    val rincian = listOfNotNull(
        job.nama_warna?.takeIf { it.isNotBlank() },
        if (job.jenis_produk == "hijab") "Hijab" else "Ukuran ${job.ukuran}"
    ).joinToString(" · ")
    val tarif = job.tarif_steam_snapshot ?: 0.0

    ZqCard {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Ubah", onClick = onEdit).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WarnaDot(job.kode_hex_warna, size = 20)
            Column(Modifier.weight(1f)) {
                Text(job.nama_model, fontWeight = FontWeight.SemiBold)
                Text(rincian, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${job.pcs} pcs", fontWeight = FontWeight.Bold)
                Text(
                    if (tarif > 0) formatRupiah(job.pcs * tarif) else "Tarif belum ada",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Outlined.Edit,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EditSheet(
    job: PekerjaanSteam,
    products: List<SteamProduct>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (SteamInput) -> Unit
) {
    val form = remember(job.id) { SteamFormState.from(job) }
    // Model yang sudah nonaktif tetap bisa diubah jumlahnya.
    val semua = if (products.any { it.id == job.model_id }) products else products + SteamProduct(
        id = job.model_id,
        nama = job.nama_model,
        isHijab = job.jenis_produk == "hijab",
        warna = listOfNotNull(form.warna),
        ukuran = if (job.jenis_produk == "hijab") emptyList() else listOf(job.ukuran),
        tarifSteam = job.tarif_steam_snapshot
    )
    val selected = semua.firstOrNull { it.isHijab == form.isHijab && it.id == form.productId }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Ubah pekerjaan", style = MaterialTheme.typography.titleLarge)
            SteamFormFields(form, semua, selected, enabled = !isSaving)
            SaveButton(form, selected, isSaving) { onSave(form.toInput(it)) }
        }
    }
}
