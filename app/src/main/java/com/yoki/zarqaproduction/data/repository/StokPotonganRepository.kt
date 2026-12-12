package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.StokPotongan
import com.yoki.zarqaproduction.data.model.canonicalUkuran
import com.yoki.zarqaproduction.data.model.ukuranAliases
import kotlinx.coroutines.tasks.await
import timber.log.Timber

class StokPotonganRepository {

    private val firestore = Firebase.firestore
    private val col = firestore.collection("stok_potongan")

    /**
     * Tambah stok potongan kain.
     * Dipanggil saat cutting selesai dan ada sisa yang disimpan.
     * Per ukuran: cek apakah dokumen sudah ada (model_id + ukuran), lalu update atau buat baru.
     */
    suspend fun tambahStokPotongan(
        modelId: String,
        namaModel: String,
        namaWarna: String?,
        kodeHexWarna: String?,
        detail: List<DetailUkuran>
    ): Result<Unit> {
        return try {
            val normalized = detail
                .map { it.copy(ukuran = canonicalUkuran(it.ukuran)) }
                .groupBy { it.ukuran }
                .map { (ukuran, values) -> DetailUkuran(ukuran, values.sumOf { it.jumlah_pcs }) }
            for (item in normalized) {
                if (item.jumlah_pcs <= 0) continue

                val baseQuery = col
                    .whereEqualTo("model_id", modelId)
                    .whereIn("ukuran", ukuranAliases(item.ukuran))
                val snap = (if (namaWarna != null) baseQuery.whereEqualTo("nama_warna", namaWarna) else baseQuery)
                    .get()
                    .await()

                if (snap.isEmpty) {
                    // Dokumen belum ada — buat baru
                    val newDoc = mutableMapOf<String, Any>(
                        "model_id"    to modelId,
                        "nama_model"  to namaModel,
                        "ukuran"      to item.ukuran,
                        "stok_tersedia" to item.jumlah_pcs,
                        "total_masuk"   to item.jumlah_pcs,
                        "total_terpakai" to 0,
                        "updatedAt"   to FieldValue.serverTimestamp()
                    )
                    if (namaWarna != null)    newDoc["nama_warna"]     = namaWarna
                    if (kodeHexWarna != null) newDoc["kode_hex_warna"] = kodeHexWarna
                    col.add(newDoc).await()
                } else {
                    // Dokumen sudah ada — increment
                    val docRef = snap.documents[0].reference
                    val existing = snap.documents[0].toObject(StokPotongan::class.java)
                        ?: continue
                    val updateMap = mutableMapOf<String, Any>(
                        "stok_tersedia" to (existing.stok_tersedia + item.jumlah_pcs),
                        "total_masuk"   to (existing.total_masuk + item.jumlah_pcs),
                        "updatedAt"     to FieldValue.serverTimestamp()
                    )
                    if (namaWarna != null)    updateMap["nama_warna"]     = namaWarna
                    if (kodeHexWarna != null) updateMap["kode_hex_warna"] = kodeHexWarna
                    docRef.update(updateMap).await()
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Gagal tambah stok potongan")
            Result.failure(e)
        }
    }
}
