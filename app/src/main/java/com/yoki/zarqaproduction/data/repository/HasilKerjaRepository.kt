package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.RejectAttribusi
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
    val detailUkuran: List<DetailUkuran>,
    val detailReject: List<DetailUkuran>,
    val namaCutting: String?,
    val namaJahit: String?,
    val namaSteam: String?,
    val timestamp: Timestamp?,
    val rejectAttribusi: RejectAttribusi? = null
)

class HasilKerjaRepository {

    private val firestore = Firebase.firestore

    suspend fun getHasilKerja(uid: String, dari: Date, sampai: Date): Result<List<HasilKerjaEntry>> {
        return try {
            val startMs = dari.time
            val endMs   = sampai.time + 86_399_999L // akhir hari sampai

            // Query 1: Dokumen yang di-update oleh user ini
            val snapUpdated = firestore.collectionGroup("riwayat_proses")
                .whereEqualTo("updated_by_uid", uid)
                .get()
                .await()

            // Query 2: Dokumen di mana reject di-attribusikan ke user ini (misal cacat jahit ditemukan saat steam)
            val snapAttributed = try {
                firestore.collectionGroup("riwayat_proses")
                    .whereEqualTo("reject_attribusi.uid", uid)
                    .get()
                    .await()
            } catch (e: Exception) {
                Timber.w(e, "Gagal query reject_attribusi.uid, fallback ke empty")
                null
            }

            // Gabungkan dokumen dan hapus duplikat berdasarkan document path
            val allDocsMap = mutableMapOf<String, com.google.firebase.firestore.DocumentSnapshot>()
            snapUpdated.documents.forEach { doc -> allDocsMap[doc.reference.path] = doc }
            snapAttributed?.documents?.forEach { doc -> allDocsMap[doc.reference.path] = doc }

            // Filter tanggal di client
            val filteredDocs = allDocsMap.values.filter { doc ->
                val tsMs = doc.getTimestamp("timestamp")?.toDate()?.time ?: return@filter false
                tsMs in startMs..endMs
            }

            // Ambil batchId unik dari path dokumen
            val batchIds = filteredDocs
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

            val entries = filteredDocs.mapNotNull { doc ->
                val batchId = doc.reference.parent.parent?.id ?: return@mapNotNull null
                val batch = batchMap[batchId]

                val updatedByUid = doc.getString("updated_by_uid") ?: ""
                val pcsBerhasilRaw = (doc.getLong("pcs_berhasil") ?: 0).toInt()
                val pcsRejectRaw = (doc.getLong("pcs_reject") ?: 0).toInt()

                @Suppress("UNCHECKED_CAST")
                val attribMap = doc.get("reject_attribusi") as? Map<String, Any?>
                val attribusi = attribMap?.let {
                    RejectAttribusi(
                        divisi = (it["divisi"] as? String) ?: "",
                        uid = (it["uid"] as? String) ?: "",
                        nama = (it["nama"] as? String) ?: ""
                    )
                }

                // Kalkulasi pcsBerhasil & pcsReject berdasarkan attribusi
                val pcsBerhasil: Int
                val pcsReject: Int

                if (updatedByUid == uid && attribusi != null && attribusi.uid.isNotEmpty() && attribusi.uid != uid) {
                    // Kasus A: User pencatat (Steam), tapi reject dialihkan ke orang lain (Jahit)
                    pcsBerhasil = pcsBerhasilRaw
                    pcsReject = 0
                } else if (attribusi != null && attribusi.uid == uid && updatedByUid != uid) {
                    // Kasus B: User penerima attribusi (Jahit), bukan pencatat setoran
                    pcsBerhasil = 0
                    pcsReject = pcsRejectRaw
                } else {
                    // Kasus C: User pencatat biasa (tanggung jawab sendiri)
                    pcsBerhasil = pcsBerhasilRaw
                    pcsReject = pcsRejectRaw
                }

                if (pcsBerhasil <= 0 && pcsReject <= 0) {
                    return@mapNotNull null
                }

                val detailUkuran = doc.getDetailUkuran("detail_ukuran")
                    .ifEmpty { batch?.detail_ukuran.orEmpty() }
                val detailReject = doc.getDetailUkuran("detail_reject")
                    .ifEmpty { doc.getDetailUkuran("detail_reject_ukuran") }

                HasilKerjaEntry(
                    batchId         = batchId,
                    namaModel       = batch?.nama_model ?: "—",
                    namaWarna       = batch?.nama_warna,
                    kodeHexWarna    = batch?.kode_hex_warna,
                    kodeHexList     = batch?.kode_hex_list,
                    statusDari      = doc.getString("status_dari") ?: "",
                    statusKe        = doc.getString("status_ke") ?: "",
                    pcsBerhasil     = pcsBerhasil,
                    pcsReject       = pcsReject,
                    detailUkuran    = detailUkuran,
                    detailReject    = detailReject,
                    namaCutting     = batch?.penugasan?.cutting?.nama,
                    namaJahit       = batch?.penugasan?.jahit?.nama,
                    namaSteam       = batch?.penugasan?.steam?.nama,
                    timestamp       = doc.getTimestamp("timestamp"),
                    rejectAttribusi = attribusi
                )
            }.sortedByDescending { it.timestamp?.seconds }

            Result.success(entries)
        } catch (e: Exception) {
            android.util.Log.e("HasilKerja", "ERROR: ${e.javaClass.simpleName}: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.getDetailUkuran(field: String): List<DetailUkuran> {
        @Suppress("UNCHECKED_CAST")
        val raw = get(field) as? List<Map<String, Any?>> ?: return emptyList()
        return raw.mapNotNull { item ->
            val ukuran = item["ukuran"] as? String ?: return@mapNotNull null
            val jumlah = when (val value = item["jumlah_pcs"] ?: item["pcs"]) {
                is Long -> value.toInt()
                is Int -> value
                is Double -> value.toInt()
                is Number -> value.toInt()
                else -> 0
            }
            if (jumlah <= 0) null else DetailUkuran(ukuran = ukuran, jumlah_pcs = jumlah)
        }
    }
}
