package com.yoki.zarqaproduction.ui.worker

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.firebase.messaging.FirebaseMessaging
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.normalizeUserRole
import com.yoki.zarqaproduction.data.repository.AuthRepository
import com.yoki.zarqaproduction.ui.theme.ZarqaProductionTheme
import com.yoki.zarqaproduction.util.AppAnalytics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WorkerActivity : ComponentActivity() {

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* izin diberikan atau tidak, app tetap berjalan */ }

    /** Diisi tab Scan selama terbuka; `true` berarti tombol sudah dipakai scanner. */
    var penerimaTombol: ((KeyEvent) -> Boolean)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        penerimaTombol?.invoke(event) == true || super.dispatchKeyEvent(event)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppAnalytics.logScreen(screenName = "worker_home", screenClass = "WorkerActivity")

        requestNotificationPermissionIfNeeded()

        val userProfile = UserProfile(
            uid  = intent.getStringExtra("USER_UID")  ?: "",
            name = intent.getStringExtra("USER_NAME") ?: "",
            role = normalizeUserRole(intent.getStringExtra("USER_ROLE") ?: "")
        )
        AppAnalytics.logLoginSuccess(role = userProfile.role, uid = userProfile.uid)

        // Simpan FCM token ke Firestore agar bisa menerima push notification
        if (userProfile.uid.isNotEmpty()) {
            saveFcmToken(userProfile.uid)
        }

        setContent {
            ZarqaProductionTheme {
                WorkerRouter(userProfile = userProfile)
            }
        }
    }

    private fun saveFcmToken(uid: String) {
        FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
            lifecycleScope.launch(Dispatchers.IO) {
                AuthRepository().saveFcmToken(uid, token)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
