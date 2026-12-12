package com.yoki.zarqaproduction.data.repository

import com.yoki.zarqaproduction.data.LiveCache
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.DEFAULT_KANAL_PENJUALAN
import com.yoki.zarqaproduction.data.model.KanalPenjualan
import kotlinx.coroutines.tasks.await
import timber.log.Timber

class PenjualanRepository {
    private val firestore = Firebase.firestore

    suspend fun getChannels(): Result<List<KanalPenjualan>> = runCatching {
        val snapshot = LiveCache.get(firestore.collection("pengaturan_penjualan").document("kanal"))
        val stored = (snapshot.get("kanal") as? List<*>)
            .orEmpty()
            .mapNotNull { raw ->
                val value = raw as? Map<*, *> ?: return@mapNotNull null
                val id = value["id"] as? String ?: return@mapNotNull null
                val nama = value["nama"] as? String ?: return@mapNotNull null
                KanalPenjualan(
                    id = id,
                    nama = nama,
                    biaya_admin_persen = number(value["biaya_admin_persen"]).coerceIn(0.0, 100.0),
                    aktif = value["aktif"] as? Boolean ?: true,
                    bawaan = value["bawaan"] as? Boolean ?: false
                )
            }
        val byId = linkedMapOf<String, KanalPenjualan>()
        DEFAULT_KANAL_PENJUALAN.forEach { byId[it.id] = it }
        stored.forEach { byId[it.id] = it }
        byId.values.filter { it.aktif }
    }.onFailure { Timber.e(it, "Gagal mengambil pengaturan kanal penjualan") }

    private fun number(value: Any?): Double = when (value) {
        is Number -> value.toDouble()
        is String -> value.replace(',', '.').toDoubleOrNull() ?: 0.0
        else -> 0.0
    }
}
