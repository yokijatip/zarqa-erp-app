package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.PekerjaanSteam
import kotlinx.coroutines.tasks.await
import timber.log.Timber

class PekerjaanSteamRepository {

    private val firestore = Firebase.firestore

    suspend fun listByUser(uid: String): Result<List<PekerjaanSteam>> = try {
        val snapshot = firestore.collection("pekerjaan_steam")
            .whereEqualTo("uid", uid)
            .get()
            .await()

        Result.success(snapshot.documents.mapNotNull { document ->
            val data = document.data ?: return@mapNotNull null
            PekerjaanSteam(
                id = document.id,
                uid = data["uid"] as? String ?: uid,
                nama = data["nama"] as? String ?: "",
                model_id = data["model_id"] as? String ?: "",
                nama_model = data["nama_model"] as? String ?: "",
                warna_id = data["warna_id"] as? String,
                nama_warna = data["nama_warna"] as? String,
                kode_hex_warna = data["kode_hex_warna"] as? String,
                ukuran = data["ukuran"] as? String ?: "All Size",
                pcs = numberAsInt(data["pcs"]),
                tarif_steam_snapshot = numberAsDouble(data["tarif_steam_snapshot"]),
                catatan = data["catatan"] as? String,
                timestamp = document.getTimestamp("timestamp")
            )
        }.sortedByDescending { it.timestamp?.seconds ?: 0L })
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil pekerjaan Steam")
        Result.failure(e)
    }

    suspend fun add(
        modelId: String,
        modelName: String,
        warnaId: String?,
        warnaName: String?,
        warnaHex: String?,
        ukuran: String,
        pcs: Int,
        tarifSteam: Double?,
        catatan: String?,
        uid: String,
        nama: String
    ): Result<Unit> = try {
        require(modelId.isNotBlank()) { "Model wajib dipilih" }
        require(pcs > 0) { "Jumlah pcs harus lebih dari 0" }

        val values = hashMapOf<String, Any?>(
            "uid" to uid,
            "nama" to nama,
            "model_id" to modelId,
            "nama_model" to modelName,
            "ukuran" to ukuran.ifBlank { "All Size" },
            "pcs" to pcs,
            "timestamp" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (!warnaId.isNullOrBlank()) values["warna_id"] = warnaId
        if (!warnaName.isNullOrBlank()) values["nama_warna"] = warnaName
        if (!warnaHex.isNullOrBlank()) values["kode_hex_warna"] = warnaHex
        if (tarifSteam != null && tarifSteam > 0) values["tarif_steam_snapshot"] = tarifSteam
        if (!catatan.isNullOrBlank()) values["catatan"] = catatan.trim()

        firestore.collection("pekerjaan_steam").add(values).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Timber.e(e, "Gagal menyimpan pekerjaan Steam")
        Result.failure(e)
    }

    private fun numberAsInt(value: Any?): Int = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: 0
        else -> 0
    }

    private fun numberAsDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    }
}
