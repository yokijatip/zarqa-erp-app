package com.yoki.zarqaproduction.data.repository

import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.yoki.zarqaproduction.data.LiveCache
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.RejectAttribusi
import com.yoki.zarqaproduction.data.model.KejadianKerja
import com.yoki.zarqaproduction.data.model.buangPencatatanGanda
import com.yoki.zarqaproduction.data.model.canonicalUkuran
import com.yoki.zarqaproduction.data.model.tahapKerja
import com.yoki.zarqaproduction.data.model.ukuranOrderIndex
import kotlinx.coroutines.tasks.await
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
    val tarifPerPcs: Double,
    val namaCutting: String?,
    val namaJahit: String?,
    val namaSteam: String?,
    val timestamp: Timestamp?,
    val rejectAttribusi: RejectAttribusi? = null
)

class HasilKerjaRepository {

    private val firestore = Firebase.firestore
    private val kunciPenugasan = mapOf("CUTTING_DONE" to "cutting", "JAHIT_DONE" to "jahit", "STEAM_DONE" to "steam")

    suspend fun getHasilKerja(uid: String, dari: Date, sampai: Date): Result<List<HasilKerjaEntry>> {
        return try {
            val startMs = dari.time
            val endMs   = sampai.time + 86_399_999L // akhir hari sampai

            // Batch yang ditugaskan ke user ini, per tahap. Pekerjaannya bisa saja dicatat admin.
            val batchSaya = kunciPenugasan.mapValues { (_, kunci) ->
                LiveCache.get(
                    firestore.collection("batch_produksi").whereEqualTo("penugasan.$kunci.uid", uid)
                ).documents.associateBy { it.id }
            }

            val riwayat = LiveCache.get(
                firestore.collectionGroup("riwayat_proses")
                    .whereGreaterThanOrEqualTo("timestamp", Timestamp(dari))
                    .whereLessThanOrEqualTo("timestamp", Timestamp(Date(endMs)))
                    .orderBy("timestamp", Query.Direction.DESCENDING)
            ).documents.filter { it.tahap() != null }

            val filteredDocs = buangPencatatanGanda(riwayat) { doc ->
                KejadianKerja(
                    batchId = doc.reference.parent.parent?.id.orEmpty(),
                    statusDari = doc.getString("status_dari").orEmpty(),
                    statusKe = doc.getString("status_ke").orEmpty(),
                    pencatatUid = doc.getString("updated_by_uid").orEmpty(),
                    pcsBerhasil = doc.numberOrZero("pcs_berhasil").toInt()
                )
            }.filter { doc ->
                doc.reference.parent.parent?.id in batchSaya.getValue(doc.tahap()!!) ||
                    doc.getString("updated_by_uid") == uid ||
                    doc.getString("reject_attribusi.uid") == uid
            }

            // Ambil batchId unik dari path dokumen
            val batchIds = filteredDocs
                .mapNotNull { it.reference.parent.parent?.id }
                .distinct()

            // Fetch batch docs untuk nama model
            val batchMap: Map<String, BatchProduksi> = batchIds.mapNotNull { id ->
                val ref = firestore.collection("batch_produksi").document(id)
                val doc = batchSaya.values.firstNotNullOfOrNull { it[id] }
                    ?: runCatching { ref.get(Source.CACHE).await() }.getOrNull()?.takeIf { it.exists() }
                    ?: ref.get().await()
                doc.toObject(BatchProduksi::class.java)?.copy(id = doc.id)
            }.associateBy { it.id }

            // ID dokumen model baju dan hijab unik, jadi satu peta cukup.
            val tarifMap: Map<String, Triple<Double, Double, Double>> =
                listOf("model_baju", "model_hijab").flatMap { koleksi ->
                    LiveCache.get(firestore.collection(koleksi)).documents
                }.associate { doc ->
                    doc.id to Triple(
                        doc.numberOrZero("tarif_cutting"),
                        doc.numberOrZero("tarif_jahit"),
                        doc.numberOrZero("tarif_steam")
                    )
                }

            val entries = filteredDocs.mapNotNull { doc ->
                val batchId = doc.reference.parent.parent?.id ?: return@mapNotNull null
                val batch = batchMap[batchId]

                val tahap = doc.tahap() ?: return@mapNotNull null
                // Upah ke petugas batch, bukan pencatatnya. Setoran parsial Steam sudah menyimpan
                // petugasnya sendiri karena satu batch boleh dikerjakan beberapa orang.
                val petugas = batch?.penugasan?.let {
                    when (tahap) {
                        "CUTTING_DONE" -> it.cutting
                        "JAHIT_DONE" -> it.jahit
                        else -> it.steam
                    }
                }?.uid?.takeIf { it.isNotBlank() && doc.getString("status_ke") != "STEAM_IN_PROGRESS" }
                    ?: doc.getString("updated_by_uid").orEmpty()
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

                val pcsBerhasil = if (petugas == uid) pcsBerhasilRaw else 0
                // Reject ditanggung yang dituju attribusi (misal cacat jahit ditemukan saat steam).
                val pcsReject = if ((attribusi?.uid?.ifBlank { null } ?: petugas) == uid) pcsRejectRaw else 0

                if (pcsBerhasil <= 0 && pcsReject <= 0) {
                    return@mapNotNull null
                }

                val detailUkuran = doc.getDetailUkuran("detail_ukuran")
                    .ifEmpty { batch?.detail_ukuran.orEmpty() }
                val detailReject = doc.getDetailUkuran("detail_reject")
                    .ifEmpty { doc.getDetailUkuran("detail_reject_ukuran") }
                val tarif = batch?.let { it.model_id.ifBlank { it.model_hijab_id.orEmpty() } }?.let { modelId ->
                    val rates = tarifMap[modelId] ?: Triple(0.0, 0.0, 0.0)
                    when (tahap) {
                        "CUTTING_DONE" -> rates.first
                        "JAHIT_DONE" -> rates.second
                        "STEAM_DONE" -> rates.third
                        else -> 0.0
                    }
                } ?: 0.0

                HasilKerjaEntry(
                    batchId         = batchId,
                    namaModel       = batch?.nama_model ?: "—",
                    namaWarna       = batch?.nama_warna,
                    kodeHexWarna    = batch?.kode_hex_warna,
                    kodeHexList     = batch?.kode_hex_list,
                    statusDari      = doc.getString("status_dari") ?: "",
                    statusKe        = tahap,
                    pcsBerhasil     = pcsBerhasil,
                    pcsReject       = pcsReject,
                    detailUkuran    = detailUkuran,
                    detailReject    = detailReject,
                    tarifPerPcs     = tarif,
                    namaCutting     = batch?.penugasan?.cutting?.nama,
                    namaJahit       = batch?.penugasan?.jahit?.nama,
                    namaSteam       = batch?.penugasan?.steam?.nama,
                    timestamp       = doc.getTimestamp("timestamp"),
                    rejectAttribusi = attribusi
                )
            }

            // Steam mandiri tetap masuk ke riwayat lengkap walau daftar kerja aktif sudah dibayar.
            val standaloneSteamEntries = LiveCache.get(
                firestore.collection("pekerjaan_steam").whereEqualTo("uid", uid)
            )
                .documents
                .mapNotNull { doc ->
                    val timestamp = doc.getTimestamp("timestamp", com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: return@mapNotNull null
                    if (timestamp.toDate().time !in startMs..endMs) return@mapNotNull null
                    val pcs = doc.numberOrZero("pcs").toInt()
                    if (pcs <= 0) return@mapNotNull null
                    val ukuran = canonicalUkuran(doc.getString("ukuran") ?: "All Size")
                    HasilKerjaEntry(
                        batchId         = "steam_manual_${doc.id}",
                        namaModel       = doc.getString("nama_model") ?: "Model tidak bernama",
                        namaWarna       = doc.getString("nama_warna"),
                        kodeHexWarna    = doc.getString("kode_hex_warna"),
                        kodeHexList     = null,
                        statusDari      = "STEAM_MANUAL",
                        statusKe        = "STEAM_MANUAL",
                        pcsBerhasil     = pcs,
                        pcsReject       = 0,
                        detailUkuran    = listOf(DetailUkuran(ukuran = ukuran, jumlah_pcs = pcs)),
                        detailReject    = emptyList(),
                        tarifPerPcs     = doc.numberOrZero("tarif_steam_snapshot").takeIf { it > 0 }
                            ?: tarifMap[doc.getString("model_id")]?.third ?: 0.0,
                        namaCutting     = null,
                        namaJahit       = null,
                        namaSteam       = doc.getString("nama"),
                        timestamp       = timestamp,
                        rejectAttribusi = null
                    )
                }

            val rejectEntries = getRejectDiperbaiki(uid, startMs, endMs, tarifMap)

            (entries + standaloneSteamEntries + rejectEntries)
                .sortedByDescending { it.timestamp?.seconds }
                .let { allEntries -> Result.success(allEntries) }
        } catch (e: Exception) {
            android.util.Log.e("HasilKerja", "ERROR: ${e.javaClass.simpleName}: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Pcs reject yang berhasil diperbaiki ikut dibayar, sama dengan penggajian web:
     * reject jahit ke penjahit batch, reject steam ke pencatatnya.
     */
    private suspend fun getRejectDiperbaiki(
        uid: String,
        startMs: Long,
        endMs: Long,
        tarifMap: Map<String, Triple<Double, Double, Double>>
    ): List<HasilKerjaEntry> {
        val batchJahit = LiveCache.get(
            firestore.collection("batch_produksi").whereEqualTo("penugasan.jahit.uid", uid)
        ).documents.map { it.id }.toSet()

        return LiveCache.get(firestore.collection("reject_items")).documents.flatMap { reject ->
            val batchId = reject.getString("batch_id") ?: return@flatMap emptyList()
            val asal = reject.getString("asal_proses") ?: ""
            val jahit = asal.startsWith("JAHIT") && batchId in batchJahit
            val steam = asal.startsWith("STEAM") && reject.getString("dicatat_oleh_uid") == uid
            if (!jahit && !steam) return@flatMap emptyList()

            val diperbaiki = LiveCache.get(reject.reference.collection("riwayat_resolusi")).documents
                .filter { it.getString("aksi") == "diperbaiki" }
                .filter { (it.getTimestamp("timestamp")?.toDate()?.time ?: 0L) in startMs..endMs }
            if (diperbaiki.isEmpty()) return@flatMap emptyList()

            val batch = firestore.collection("batch_produksi").document(batchId).get().await()
                .let { doc -> doc.toObject(BatchProduksi::class.java)?.copy(id = doc.id) }
                ?: return@flatMap emptyList()
            val rates = tarifMap[batch.model_id.ifBlank { batch.model_hijab_id.orEmpty() }]
            val tarif = (if (jahit) rates?.second else rates?.third) ?: 0.0
            val tahap = if (jahit) "JAHIT_DONE" else "STEAM_DONE"

            diperbaiki.mapNotNull { resolusi ->
                val pcs = resolusi.numberOrZero("jumlah").toInt()
                if (pcs <= 0) return@mapNotNull null
                HasilKerjaEntry(
                    batchId         = batchId,
                    namaModel       = batch.nama_model,
                    namaWarna       = batch.nama_warna,
                    kodeHexWarna    = batch.kode_hex_warna,
                    kodeHexList     = batch.kode_hex_list,
                    statusDari      = "REJECT_DIPERBAIKI",
                    statusKe        = tahap,
                    pcsBerhasil     = pcs,
                    pcsReject       = 0,
                    detailUkuran    = listOf(
                        DetailUkuran(ukuran = canonicalUkuran(reject.getString("ukuran") ?: "All Size"), jumlah_pcs = pcs)
                    ),
                    detailReject    = emptyList(),
                    tarifPerPcs     = tarif,
                    namaCutting     = batch.penugasan?.cutting?.nama,
                    namaJahit       = batch.penugasan?.jahit?.nama,
                    namaSteam       = batch.penugasan?.steam?.nama,
                    timestamp       = resolusi.getTimestamp("timestamp"),
                    rejectAttribusi = null
                )
            }
        }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.tahap(): String? =
        tahapKerja(getString("tipe"), getString("status_dari").orEmpty(), getString("status_ke").orEmpty())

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
            if (jumlah <= 0) null else DetailUkuran(ukuran = canonicalUkuran(ukuran), jumlah_pcs = jumlah)
        }.groupBy { it.ukuran }
            .map { (ukuran, values) -> DetailUkuran(ukuran, values.sumOf { it.jumlah_pcs }) }
            .sortedBy { ukuranOrderIndex(it.ukuran) }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.numberOrZero(field: String): Double {
        return when (val value = get(field)) {
            is Double -> value
            is Long -> value.toDouble()
            is Int -> value.toDouble()
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }
}
