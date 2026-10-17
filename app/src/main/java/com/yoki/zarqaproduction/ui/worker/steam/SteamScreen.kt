package com.yoki.zarqaproduction.ui.worker.steam

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.PekerjaanSteam
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.WarnaTersedia
import com.yoki.zarqaproduction.ui.worker.WorkerActivity
import com.yoki.zarqaproduction.util.toFormattedDateTime
import kotlinx.coroutines.launch

private enum class SteamPicker { NONE, MODEL, COLOR, SIZE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SteamScreen(
    userProfile: UserProfile,
    unreadCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    onOpenHasilKerja: () -> Unit = {},
    viewModel: SteamViewModel = viewModel()
) {
    val models by viewModel.models.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var selectedModel by remember { mutableStateOf<ModelBaju?>(null) }
    var selectedColor by remember { mutableStateOf<WarnaTersedia?>(null) }
    var selectedSize by rememberSaveable { mutableStateOf("") }
    var pcsText by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var picker by remember { mutableStateOf(SteamPicker.NONE) }

    val sizes = selectedModel?.ukuran_tersedia?.ifEmpty { listOf("All Size") } ?: emptyList()
    val totalPcs = jobs.sumOf { it.pcs }

    LaunchedEffect(userProfile.uid) { viewModel.initialize(userProfile.uid) }
    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Pekerjaan Steam")
                        Text(userProfile.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                actions = {
                    IconButton(onClick = onOpenHasilKerja) { Icon(Icons.Outlined.History, contentDescription = "Hasil kerja") }
                    IconButton(onClick = onOpenNotifications) {
                        BadgedBox(badge = { if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) } }) {
                            Icon(Icons.Outlined.Notifications, contentDescription = "Notifikasi")
                        }
                    }
                    IconButton(onClick = viewModel::load) { Icon(Icons.Outlined.Refresh, contentDescription = "Muat ulang") }
                    IconButton(onClick = {
                        Firebase.auth.signOut()
                        (context as? WorkerActivity)?.finish()
                    }) { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout") }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Steam dicatat mandiri", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text("Pilih model yang benar-benar disteam. Catatan ini tidak menunggu batch cutting/jahit dan tidak mengurangi stok.", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(12.dp))
                        Text("Total pekerjaan tercatat: $totalPcs pcs", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Catat pekerjaan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        PickerButton("Model baju", selectedModel?.nama_model ?: "Pilih model", enabled = models.isNotEmpty()) { picker = SteamPicker.MODEL }
                        PickerButton("Warna", selectedColor?.nama_warna ?: "Pilih warna (opsional)", enabled = selectedModel?.warna_tersedia?.isNotEmpty() == true) { picker = SteamPicker.COLOR }
                        PickerButton("Ukuran", selectedSize.ifBlank { "Pilih ukuran" }, enabled = selectedModel != null) { picker = SteamPicker.SIZE }
                        OutlinedTextField(
                            value = pcsText,
                            onValueChange = { pcsText = it.filter(Char::isDigit) },
                            label = { Text("Jumlah pcs") },
                            placeholder = { Text("Contoh: 10") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Catatan (opsional)") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            enabled = !isSaving && selectedModel != null && selectedSize.isNotBlank() && (pcsText.toIntOrNull() ?: 0) > 0,
                            onClick = {
                                val model = selectedModel ?: return@Button
                                viewModel.save(model, selectedColor?.warna_id, selectedColor?.nama_warna, selectedColor?.kode_hex, selectedSize, pcsText, note, userProfile.name) { success ->
                                    scope.launch { snackbarHostState.showSnackbar(if (success) "Pekerjaan Steam tersimpan." else "Pekerjaan Steam gagal disimpan.") }
                                    if (success) {
                                        selectedModel = null
                                        selectedColor = null
                                        selectedSize = ""
                                        pcsText = ""
                                        note = ""
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { if (isSaving) CircularProgressIndicator(modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp) else Text("Simpan pekerjaan") }
                    }
                }
            }

            item { Text("Riwayat pekerjaan saya", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
            if (isLoading && jobs.isEmpty()) {
                item { CircularProgressIndicator() }
            } else if (!isLoading && jobs.isEmpty()) {
                item { Text("Belum ada pekerjaan Steam.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(jobs, key = { it.id }) { job -> SteamJobCard(job) }
            }
        }
    }

    when (picker) {
        SteamPicker.MODEL -> ModelPicker(models, { model -> selectedModel = model; selectedColor = null; selectedSize = ""; picker = SteamPicker.NONE }, { picker = SteamPicker.NONE })
        SteamPicker.COLOR -> ColorPicker(selectedModel?.warna_tersedia.orEmpty(), { color -> selectedColor = color; picker = SteamPicker.NONE }, { picker = SteamPicker.NONE })
        SteamPicker.SIZE -> SizePicker(sizes, { size -> selectedSize = size; picker = SteamPicker.NONE }, { picker = SteamPicker.NONE })
        SteamPicker.NONE -> Unit
    }
}

@Composable
private fun PickerButton(label: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(label); Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun ModelPicker(models: List<ModelBaju>, onPick: (ModelBaju) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Pilih model baju") }, text = {
        LazyColumn(modifier = Modifier.height(360.dp)) { items(models, key = { it.id }) { model -> TextButton(onClick = { onPick(model) }, modifier = Modifier.fillMaxWidth()) { Text(model.nama_model, modifier = Modifier.fillMaxWidth()) } } }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } })
}

@Composable
private fun ColorPicker(colors: List<WarnaTersedia>, onPick: (WarnaTersedia?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Pilih warna") }, text = {
        LazyColumn(modifier = Modifier.height(320.dp)) {
            item { TextButton(onClick = { onPick(null) }, modifier = Modifier.fillMaxWidth()) { Text("Tanpa warna", modifier = Modifier.fillMaxWidth()) } }
            items(colors, key = { it.warna_id }) { color -> TextButton(onClick = { onPick(color) }, modifier = Modifier.fillMaxWidth()) { Text(color.nama_warna, modifier = Modifier.fillMaxWidth()) } }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } })
}

@Composable
private fun SizePicker(sizes: List<String>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Pilih ukuran") }, text = {
        Column { sizes.forEach { size -> TextButton(onClick = { onPick(size) }, modifier = Modifier.fillMaxWidth()) { Text(size, modifier = Modifier.fillMaxWidth()) } } }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } })
}

@Composable
private fun SteamJobCard(job: PekerjaanSteam) {
    val color = try { Color(android.graphics.Color.parseColor(job.kode_hex_warna ?: "#94A3B8")) } catch (_: Exception) { Color.Gray }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.foundation.layout.Box(Modifier.width(10.dp).height(10.dp).clip(CircleShape).background(color))
                Column {
                    Text(job.nama_model, fontWeight = FontWeight.SemiBold)
                    Text("${job.nama_warna ?: "Tanpa warna"} · ${job.ukuran}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    job.timestamp?.let { Text(it.toFormattedDateTime(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            Text("${job.pcs} pcs", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}
