package com.yoki.zarqaproduction

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.yoki.zarqaproduction.data.model.NotificationItem
import com.yoki.zarqaproduction.data.repository.AuthRepository
import com.yoki.zarqaproduction.data.repository.NotificationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import timber.log.Timber

class ZarqaMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Timber.d("FCM token baru: $token")
        // Simpan token ke Firestore agar bisa dikirim notifikasi targeted
        val uid = Firebase.auth.currentUser?.uid ?: return
        CoroutineScope(Dispatchers.IO).launch {
            AuthRepository().saveFcmToken(uid, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        Timber.d("FCM diterima dari: ${message.from}")

        val title = message.notification?.title
            ?: message.data["title"]
            ?: "Zarqa Worker"

        val body = message.notification?.body
            ?: message.data["body"]
            ?: "Ada batch produksi baru untuk Anda"

        showNotification(title, body)

        // Simpan ke riwayat notifikasi agar bisa dilihat di in-app inbox
        val uid = Firebase.auth.currentUser?.uid
        if (uid != null) {
            CoroutineScope(Dispatchers.IO).launch {
                NotificationRepository().simpanNotifikasi(
                    uid = uid,
                    item = NotificationItem(judul = title, pesan = body),
                )
            }
        }
    }

    private fun showNotification(title: String, body: String) {
        val intent = packageManager
            .getLaunchIntentForPackage(packageName)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP) }

        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_BATCH)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(System.currentTimeMillis().toInt(), notification)
    }

    companion object {
        const val CHANNEL_BATCH = "channel_batch_produksi"
    }
}
