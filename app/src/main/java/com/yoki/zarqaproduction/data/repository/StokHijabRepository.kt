package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.StokHijab
import timber.log.Timber

/** Pembacaan stok hijab yang dibuat dari produksi atau migrasi web. */
class StokHijabRepository {

    private val firestore = Firebase.firestore

    fun listenToStokHijab(
        onError: (Exception) -> Unit = {},
        onUpdate: (List<StokHijab>) -> Unit
    ): ListenerRegistration {
        return firestore.collection("stok_hijab")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.e(error, "Gagal listener stok hijab")
                    onError(error)
                    return@addSnapshotListener
                }
                val rows = snapshot?.documents.orEmpty()
                    .mapNotNull { document ->
                        document.toObject(StokHijab::class.java)?.copy(id = document.id)
                    }
                    .sortedWith(compareBy<StokHijab> { it.nama_hijab }.thenBy { it.nama_warna.orEmpty() })
                onUpdate(rows)
            }
    }
}
