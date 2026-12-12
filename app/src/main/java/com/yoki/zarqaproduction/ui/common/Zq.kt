@file:OptIn(ExperimentalMaterial3Api::class)

package com.yoki.zarqaproduction.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.ui.worker.WorkerActivity

/** Kartu kertas Batik Indigo: garis tipis, tanpa bayangan. */
@Composable
fun ZqCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = color,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) { Column(content = content) }
}

/** Top bar semua layar pekerja. Keluar akun selalu dikonfirmasi dulu. */
@Composable
fun WorkerTopBar(
    title: String,
    subtitle: String,
    unreadCount: Int,
    onOpenNotifications: () -> Unit,
    onOpenHasilKerja: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var konfirmasiKeluar by rememberSaveable { mutableStateOf(false) }

    TopAppBar(
        title = {
            Column {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        actions = {
            if (onOpenHasilKerja != null) {
                IconButton(onClick = onOpenHasilKerja) { Icon(Icons.Outlined.History, contentDescription = "Hasil kerja") }
            }
            IconButton(onClick = onOpenNotifications) {
                BadgedBox(badge = { if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else "$unreadCount") } }) {
                    Icon(Icons.Outlined.Notifications, contentDescription = "Notifikasi")
                }
            }
            IconButton(onClick = { konfirmasiKeluar = true }) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Keluar akun")
            }
        }
    )

    if (konfirmasiKeluar) {
        AlertDialog(
            onDismissRequest = { konfirmasiKeluar = false },
            title = { Text("Keluar akun?") },
            text = { Text("Anda perlu login lagi untuk mencatat pekerjaan.") },
            dismissButton = { TextButton(onClick = { konfirmasiKeluar = false }) { Text("Batal") } },
            confirmButton = {
                TextButton(onClick = {
                    Firebase.auth.signOut()
                    (context as? WorkerActivity)?.finish()
                }) { Text("Keluar") }
            }
        )
    }
}
