package com.yoki.zarqaproduction.util

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.yoki.zarqaproduction.R
import com.yoki.zarqaproduction.ZarqaMessagingService

object NotificationHelper {

    /**
     * Tampilkan notifikasi lokal (saat app di foreground / background tapi proses masih hidup).
     * Notifikasi dari FCM push (app killed) sudah ditangani [ZarqaMessagingService.onMessageReceived].
     */
    fun showBatchNotification(context: Context, title: String, body: String) {
        val intent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP) }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ZarqaMessagingService.CHANNEL_BATCH)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(System.currentTimeMillis().toInt(), notification)
    }
}
