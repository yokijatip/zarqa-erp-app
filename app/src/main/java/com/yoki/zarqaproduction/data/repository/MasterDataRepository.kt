package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.MasterKain
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.Warna
import com.yoki.zarqaproduction.data.model.WarnaTersedia
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * Repository untuk master data yang dipakai oleh halaman admin:
 * - Warna (katalog warna)
 * - ModelBaju (katalog model)
 * - Karyawan (untuk pilih penugasan cutting/jahit)
 */
class MasterDataRepository {

    private val firestore = Firebase.firestore

    private fun Map<String, Any?>.numberOrNull(key: String): Double? {
        return when (val value = this[key]) {
            is Double -> value
            is Long -> value.toDouble()
            is Int -> value.toDouble()
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull()
            else -> null
        }
    }

    // ─── WARNA ──────────────────────────────────────────────────────────

    suspend fun listWarna(): Result<List<Warna>> = try {
        val snap = firestore.collection("warna").orderBy("nama_warna").get().await()
        val list = snap.documents.map { doc ->
            Warna(
                id = doc.id,
                nama_warna = doc.getString("nama_warna") ?: "",
                kode_hex = doc.getString("kode_hex") ?: ""
            )
        }
        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar warna")
        Result.failure(e)
    }

    suspend fun listMasterKain(): Result<List<MasterKain>> = try {
        val snap = firestore.collection("master_kain").orderBy("nama_kain").get().await()
        val list = snap.documents.map { doc ->
            MasterKain(
                id = doc.id,
                nama_kain = doc.getString("nama_kain") ?: "",
                nama_lower = doc.getString("nama_lower")
            )
        }.filter { it.nama_kain.isNotBlank() }
        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar master kain")
        Result.failure(e)
    }

    // ─── MODEL BAJU ─────────────────────────────────────────────────────

    suspend fun listModelBaju(aktifOnly: Boolean = true): Result<List<ModelBaju>> = try {
        val ref = firestore.collection("model_baju").orderBy("nama_model")
        val snap = if (aktifOnly) ref.whereEqualTo("aktif", true).get().await() else ref.get().await()
        val list = snap.documents.map { doc ->
            val data = doc.data ?: emptyMap<String, Any?>()
            @Suppress("UNCHECKED_CAST")
            val ukuran = (data["ukuran_tersedia"] as? List<String>) ?: emptyList()
            @Suppress("UNCHECKED_CAST")
            val warnaRaw = (data["warna_tersedia"] as? List<Map<String, Any?>>) ?: emptyList()
            val warnas = warnaRaw.mapNotNull { w ->
                val id = w["warna_id"] as? String ?: return@mapNotNull null
                WarnaTersedia(
                    warna_id = id,
                    nama_warna = w["nama_warna"] as? String ?: "",
                    kode_hex = w["kode_hex"] as? String ?: ""
                )
            }
            @Suppress("UNCHECKED_CAST")
            val kebutuhanYardRaw = (data["kebutuhan_yard_per_pcs"] as? Map<String, Any?>) ?: emptyMap()
            val kebutuhanYard = kebutuhanYardRaw.mapNotNull { (ukuranKey, value) ->
                val number = when (value) {
                    is Double -> value
                    is Long -> value.toDouble()
                    is Int -> value.toDouble()
                    is Number -> value.toDouble()
                    is String -> value.toDoubleOrNull()
                    else -> null
                }
                if (number != null && number > 0.0) ukuranKey to number else null
            }.toMap()
            ModelBaju(
                id = doc.id,
                nama_model = data["nama_model"] as? String ?: "",
                deskripsi = data["deskripsi"] as? String,
                ukuran_tersedia = ukuran,
                warna_tersedia = warnas,
                kebutuhan_yard_per_pcs = kebutuhanYard,
                tarif_cutting = data.numberOrNull("tarif_cutting"),
                tarif_jahit = data.numberOrNull("tarif_jahit"),
                tarif_steam = data.numberOrNull("tarif_steam"),
                aktif = data["aktif"] as? Boolean ?: true
            )
        }
        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar model baju")
        Result.failure(e)
    }

    // ─── KARYAWAN ───────────────────────────────────────────────────────

    // ─── KARYAWAN ───────────────────────────────────────────────────────

    suspend fun listKaryawanByRole(role: String): Result<List<UserProfile>> = try {
        // Query tanpa orderBy untuk menghindari error 'requires an index' di Firestore
        val snap = firestore.collection("users")
            .whereEqualTo("role", role)
            .get()
            .await()

        val docs = if (snap.isEmpty && role == "kepala_cutting") {
            // Fallback jika query role 'kepala_cutting' kosong, cari role 'cutting' atau 'operator_cutting'
            val allSnap = firestore.collection("users").get().await()
            allSnap.documents.filter { doc ->
                val r = (doc.getString("role") ?: "").lowercase()
                r == "kepala_cutting" || r == "cutting" || r == "operator_cutting"
            }
        } else {
            snap.documents
        }

        val list = docs.map { doc ->
            UserProfile(
                uid = doc.id,
                name = doc.getString("name") ?: doc.getString("nama") ?: doc.getString("username") ?: doc.id,
                email = doc.getString("email") ?: "",
                role = doc.getString("role") ?: "",
                tipe_akun = doc.getString("tipe_akun") ?: "permanent"
            )
        }.sortedBy { it.name }

        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar karyawan role=$role, mencoba fallback fetch all users")
        try {
            val allSnap = firestore.collection("users").get().await()
            val list = allSnap.documents.mapNotNull { doc ->
                val r = (doc.getString("role") ?: "").lowercase()
                val targetRole = role.lowercase()
                if (r == targetRole || (targetRole == "kepala_cutting" && (r == "cutting" || r == "operator_cutting"))) {
                    UserProfile(
                        uid = doc.id,
                        name = doc.getString("name") ?: doc.getString("nama") ?: doc.getString("username") ?: doc.id,
                        email = doc.getString("email") ?: "",
                        role = doc.getString("role") ?: "",
                        tipe_akun = doc.getString("tipe_akun") ?: "permanent"
                    )
                } else null
            }.sortedBy { it.name }
            Result.success(list)
        } catch (err: Exception) {
            Timber.e(err, "Fallback fetch all users juga gagal")
            Result.failure(err)
        }
    }
}
