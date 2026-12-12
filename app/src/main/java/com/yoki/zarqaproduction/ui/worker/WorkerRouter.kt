package com.yoki.zarqaproduction.ui.worker

import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.BuildConfig
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.normalizeUserRole
import com.yoki.zarqaproduction.ui.worker.admin.AdminScreen
import com.yoki.zarqaproduction.ui.worker.cutting.CuttingScreen
import com.yoki.zarqaproduction.ui.worker.hasilkerja.HasilKerjaScreen
import com.yoki.zarqaproduction.ui.worker.jahit.JahitScreen
import com.yoki.zarqaproduction.ui.worker.notification.NotificationScreen
import com.yoki.zarqaproduction.ui.worker.notification.NotificationViewModel
import com.yoki.zarqaproduction.ui.worker.steam.SteamScreen

@Composable
fun WorkerRouter(
    userProfile: UserProfile,
    notifViewModel: NotificationViewModel = viewModel(),
) {
    val unreadCount by notifViewModel.unreadCount.collectAsStateWithLifecycle()
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showHasilKerja    by rememberSaveable { mutableStateOf(false) }

    // Muat unread count saat pertama kali masuk
    LaunchedEffect(userProfile.uid) {
        if (userProfile.uid.isNotEmpty()) notifViewModel.muat(userProfile.uid)
    }

    if (showNotifications) {
        NotificationScreen(
            uid = userProfile.uid,
            onBack = { showNotifications = false },
            viewModel = notifViewModel,
        )
        return
    }

    if (showHasilKerja) {
        HasilKerjaScreen(
            uid    = userProfile.uid,
            onBack = { showHasilKerja = false }
        )
        return
    }

    val normalizedProfile = remember(userProfile) {
        userProfile.copy(role = normalizeUserRole(userProfile.role))
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            WorkerBottomBannerAd(adUnitId = BuildConfig.ADMOB_WORKER_BANNER_UNIT_ID)
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // Tinggi banner dan nav bar sudah dipakai; keyboard hanya menambah selisihnya.
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            when (normalizedProfile.role) {
                "kepala_cutting" -> CuttingScreen(
                    userProfile = normalizedProfile,
                    unreadCount = unreadCount,
                    onOpenNotifications = { showNotifications = true },
                    onOpenHasilKerja    = { showHasilKerja = true },
                )
                "kepala_jahit" -> JahitScreen(
                    userProfile = normalizedProfile,
                    unreadCount = unreadCount,
                    onOpenNotifications = { showNotifications = true },
                    onOpenHasilKerja    = { showHasilKerja = true },
                )
                "kepala_steam" -> SteamScreen(
                    userProfile = normalizedProfile,
                    unreadCount = unreadCount,
                    onOpenNotifications = { showNotifications = true },
                    onOpenHasilKerja    = { showHasilKerja = true },
                )
                "admin_gudang", "owner", "developer" -> AdminScreen(
                    userProfile = normalizedProfile,
                    unreadCount = unreadCount,
                    onOpenNotifications = { showNotifications = true },
                )
                else -> RoleHomeScreen(
                    userProfile = normalizedProfile,
                    unreadCount = unreadCount,
                    onOpenNotifications = { showNotifications = true },
                    onOpenHasilKerja = { showHasilKerja = true },
                )
            }
        }
    }
}

@Composable
private fun WorkerBottomBannerAd(adUnitId: String) {
    val context = LocalContext.current
    val adView = remember(context, adUnitId) {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            this.adUnitId = adUnitId
            loadAd(AdRequest.Builder().build())
        }
    }

    DisposableEffect(adView) {
        onDispose { adView.destroy() }
    }

    AndroidView(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        factory = {
            adView.apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        }
    )
}
