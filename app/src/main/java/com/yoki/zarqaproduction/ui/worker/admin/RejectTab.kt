package com.yoki.zarqaproduction.ui.worker.admin

import com.yoki.zarqaproduction.ui.common.ZqCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import com.yoki.zarqaproduction.data.model.RejectItem
import com.yoki.zarqaproduction.ui.common.EmptyScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RejectTab(
    rejectItems: List<RejectItem>,
    isLoading: Boolean,
    isSubmitting: Boolean,
    onRefresh: () -> Unit,
    onResolve: (RejectItem, String, Int, String?) -> Unit
) {
    var selectedReject by remember { mutableStateOf<RejectItem?>(null) }

    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column {
                    Text("Reject Produksi", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${rejectItems.sumOf { (it.jumlah - it.jumlah_diperbaiki - it.jumlah_gagal).coerceAtLeast(0) }} pcs belum diselesaikan",
                        fontSize = 12.sp
                    )
                }
            }
            if (!isLoading && rejectItems.isEmpty()) {
                item { EmptyScreen("Tidak ada reject pending") }
            } else {
                items(rejectItems, key = { it.id }) { reject ->
                    val sisa = (reject.jumlah - reject.jumlah_diperbaiki - reject.jumlah_gagal).coerceAtLeast(0)
                    ZqCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(reject.nama_model, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text("$sisa pcs", fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                listOfNotNull(
                                    reject.nama_warna,
                                    reject.ukuran.takeIf { it.isNotBlank() } ?: "Hijab".takeIf { reject.jenis_produk == "hijab" },
                                    "Dari ${reject.asal_proses}"
                                ).joinToString(" · "),
                                fontSize = 12.sp
                            )
                            reject.attribusi_penyebab?.let { attribution ->
                                Text("Atribusi: ${attribution.divisi} · ${attribution.nama}", fontSize = 11.sp)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = { selectedReject = reject },
                                enabled = !isSubmitting && sisa > 0,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Selesaikan Reject") }
                        }
                    }
                }
            }
        }
    }

    selectedReject?.let { reject ->
        RejectResolveDialog(
            reject = reject,
            isSubmitting = isSubmitting,
            onDismiss = { if (!isSubmitting) selectedReject = null },
            onResolve = { aksi, jumlah, catatan ->
                selectedReject = null
                onResolve(reject, aksi, jumlah, catatan)
            }
        )
    }
}

@Composable
private fun RejectResolveDialog(
    reject: RejectItem,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onResolve: (String, Int, String?) -> Unit
) {
    val sisa = (reject.jumlah - reject.jumlah_diperbaiki - reject.jumlah_gagal).coerceAtLeast(0)
    var jumlahText by remember(reject.id) { mutableStateOf(sisa.toString()) }
    var catatan by remember(reject.id) { mutableStateOf("") }
    var error by remember(reject.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Selesaikan Reject") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${reject.nama_model} · ${reject.ukuran.ifBlank { if (reject.jenis_produk == "hijab") "Hijab" else "Tanpa ukuran" }}")
                Text("Sisa yang belum diselesaikan: $sisa pcs", fontSize = 12.sp)
                Text("Yang sudah diperbaiki masuk stok setelah labelnya di-scan masuk.", fontSize = 12.sp)
                OutlinedTextField(
                    value = jumlahText,
                    onValueChange = { jumlahText = it; error = null },
                    label = { Text("Jumlah pcs") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan (opsional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !isSubmitting,
                    onClick = {
                        val jumlah = jumlahText.toIntOrNull() ?: 0
                        if (jumlah !in 1..sisa) {
                            error = "Jumlah harus 1 sampai $sisa pcs"
                        } else {
                            onResolve("tidak_bisa_diperbaiki", jumlah, catatan.trim().ifBlank { null })
                        }
                    }
                ) { Text("Buang") }
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        val jumlah = jumlahText.toIntOrNull() ?: 0
                        if (jumlah !in 1..sisa) {
                            error = "Jumlah harus 1 sampai $sisa pcs"
                        } else {
                            onResolve("diperbaiki", jumlah, catatan.trim().ifBlank { null })
                        }
                    }
                ) { Text("Sudah Diperbaiki") }
            }
        },
        dismissButton = { TextButton(enabled = !isSubmitting, onClick = onDismiss) { Text("Batal") } }
    )
}
