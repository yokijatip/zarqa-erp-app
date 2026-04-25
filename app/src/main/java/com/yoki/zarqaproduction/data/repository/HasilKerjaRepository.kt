package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.BatchProduksi
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import java.util.Date

data class HasilKerjaEntry(
    val batchId: String,
    val namaModel: String,
    val namaWarna: String?,
    val kodeHexWarna: String?,
    val kodeHexList: String?,
    val statusDari: String,
    val statusKe: String,
    val pcsBerhasil: Int,
    val pcsReject: Int,
    val timestamp: Timestamp?
)

class HasilKerjaRepository {

    private val firestore = Firebase.firestore

    suspend fun getHasilKerja(uid: String, dari: Date, sampai: Date): Result<List<HasilKerjaEntry>> {
        return try {
            val startMs = dari.time
            val endMs   = sampai.time + 86_399_999L // akhir hari sampai

            // Hanya filter by uid — hindari composite index, filter tanggal di client
            val snapshot = firestore.collectionGroup("riwayat_proses")
                .whereEqualTo("updated_by_uid", uid)
                .get()
                .await()

            // Filter tanggal di client
            val filtered = snapshot.documents.filter { doc ->
                val tsMs = doc.getTimestamp("timestamp")?.toDate()?.time ?: return@filter false
                tsMs in startMs..endMs
            }

            // Ambil batchId unik dari path dokumen
            val batchIds = filtered
                .mapNotNull { it.reference.parent.parent?.id }
                .distinct()

            // Fetch batch docs untuk nama model
            val batchMap: Map<String, BatchProduksi> = if (batchIds.isNotEmpty()) {
                batchIds.chunked(10).flatMap { chunk ->
                    firestore.collection("batch_produksi")
                        .whereIn(FieldPath.documentId(), chunk)
                        .get()
                        .await()
                        .documents
                        .mapNotNull { doc ->
                            doc.toObject(BatchProduksi::class.java)?.copy(id = doc.id)
                        }
                }.associateBy { it.id }
            } else emptyMap()

            val entries = filtered.mapNotNull { doc ->
                val batchId = doc.reference.parent.parent?.id ?: return@mapNotNull null
                val batch = batchMap[batchId]
                HasilKerjaEntry(
                    batchId      = batchId,
                    namaModel    = batch?.nama_model ?: "—",
                    namaWarna    = batch?.nama_warna,
                    kodeHexWarna = batch?.kode_hex_warna,
                    kodeHexList  = batch?.kode_hex_list,
                    statusDari   = doc.getString("status_dari") ?: "",
                    statusKe     = doc.getString("status_ke") ?: "",
                    pcsBerhasil  = (doc.getLong("pcs_berhasil") ?: 0).toInt(),
                    pcsReject    = (doc.getLong("pcs_reject") ?: 0).toInt(),
                    timestamp    = doc.getTimestamp("timestamp")
                )
            }.sortedByDescending { it.timestamp?.seconds }

            Result.success(entries)
        } catch (e: Exception) {
            android.util.Log.e("HasilKerja", "ERROR: ${e.javaClass.simpleName}: ${e.message}", e)
            Result.failure(e)
        }
    }
}
