package com.yoki.zarqaproduction.data.repository

import com.yoki.zarqaproduction.data.LiveCache
import com.google.firebase.Firebase
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.NotificationItem
import kotlinx.coroutines.tasks.await

class NotificationRepository {

    private val db = Firebase.firestore

    private fun col(uid: String) = db.collection("users").document(uid).collection("notifikasi")

    suspend fun simpanNotifikasi(uid: String, item: NotificationItem): Result<Unit> = runCatching {
        col(uid).add(
            mapOf(
                "judul"     to item.judul,
                "pesan"     to item.pesan,
                "dibaca"    to false,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            )
        ).await()
        Unit
    }

    suspend fun getNotifikasi(uid: String): Result<List<NotificationItem>> = runCatching {
        val snap = LiveCache.get(
            col(uid).orderBy("createdAt", Query.Direction.DESCENDING).limit(50)
        )
        snap.documents.map { doc ->
            doc.toObject(NotificationItem::class.java)!!.copy(id = doc.id)
        }
    }

    suspend fun tandaiDibaca(uid: String, notifId: String): Result<Unit> = runCatching {
        col(uid).document(notifId).update("dibaca", true).await()
        Unit
    }

    suspend fun tandaiSemuaDibaca(uid: String): Result<Unit> = runCatching {
        val snap = col(uid).whereEqualTo("dibaca", false).get().await()
        val batch = db.batch()
        for (doc in snap.documents) {
            batch.update(doc.reference, "dibaca", true)
        }
        batch.commit().await()
        Unit
    }

    suspend fun jumlahBelumDibaca(uid: String): Result<Int> = runCatching {
        val snap = col(uid).whereEqualTo("dibaca", false).get().await()
        snap.size()
    }
}
