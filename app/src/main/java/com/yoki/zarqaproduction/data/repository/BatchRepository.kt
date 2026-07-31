package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import kotlinx.coroutines.tasks.await
import timber.log.Timber

class BatchRepository {

    private val firestore = Firebase.firestore

    /**
     * Real-time listener: callback dipanggil setiap kali data berubah di Firestore.
     * Kembalikan [ListenerRegistration] dan panggil .remove() saat ViewModel di-clear.
     */
    fun listenToBatchByStatuses(
        statuses: List<String>,
        onUpdate: (List<BatchProduksi>) -> Unit
    ): ListenerRegistration {
        return firestore.collection("batch_produksi")
            .whereIn("status", statuses)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.e(error, "Error listener batch")
                    return@addSnapshotListener
                }
                val batches = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(BatchProduksi::class.java)?.copy(id = doc.id)
                } ?: emptyList()
                onUpdate(batches)
            }
    }

    suspend fun getBatchByStatuses(statuses: List<String>): Result<List<BatchProduksi>> {
        return try {
            val snapshot = firestore.collection("batch_produksi")
                .whereIn("status", statuses)
                .get()
                .await()
            val batches = snapshot.documents.mapNotNull { doc ->
                doc.toObject(BatchProduksi::class.java)?.copy(id = doc.id)
            }
            Result.success(batches)
        } catch (e: Exception) {
            Timber.e(e, "Gagal mengambil batch")
            Result.failure(e)
        }
    }

    /**
     * Mulai proses: update status + simpan penugasan + tulis riwayat
     * [penugasanKey] = "cutting" | "jahit" | "steam"
     */
    suspend fun startProcess(
        batchId: String,
        statusDari: String,
        statusBaru: String,
        penugasanKey: String,
        uid: String,
        nama: String,
        initialPcsSaatIni: Int? = null
    ): Result<Unit> {
        return try {
            val ref = firestore.collection("batch_produksi").document(batchId)
            val updateMap = mutableMapOf<String, Any>(
                "status" to statusBaru,
                "penugasan.$penugasanKey" to mapOf("uid" to uid, "nama" to nama),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (initialPcsSaatIni != null) updateMap["pcs_saat_ini"] = initialPcsSaatIni
            ref.update(updateMap).await()
            ref.collection("riwayat_proses").add(mapOf(
                "tipe"            to "status_update",
                "status_dari"     to statusDari,
                "status_ke"       to statusBaru,
                "updated_by_uid"  to uid,
                "updated_by_nama" to nama,
                "pcs_berhasil"    to 0,
                "pcs_reject"      to 0,
                "timestamp"       to FieldValue.serverTimestamp()
            )).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Gagal mulai proses $statusBaru")
            Result.failure(e)
        }
    }

    /**
     * Selesai cutting: pisahkan pcs ke jahit, disimpan (stok potongan), dan reject.
     * Dipanggil khusus dari CuttingViewModel — berbeda dari finishProcess generik.
     */
    suspend fun finishCuttingProcess(
        batchId: String,
        uid: String,
        nama: String,
        pcsKeJahit: Int,
        pcsReject: Int,
        detailRejectUkuran: List<DetailUkuran>,
        detailKeJahit: List<DetailUkuran>,
        detailDisimpan: List<DetailUkuran>,
        catatan: String?
    ): Result<Unit> {
        return try {
            val ref = firestore.collection("batch_produksi").document(batchId)
            val latestSnap = ref.get().await()
            val latestBatch = latestSnap.toObject(BatchProduksi::class.java)
                ?: return Result.failure(IllegalStateException("Batch tidak ditemukan"))

            val pcsBatas = latestBatch.pcs_saat_ini ?: latestBatch.total_pcs
            val pcsDisimpan = detailDisimpan.sumOf { it.jumlah_pcs }

            if (pcsReject > pcsBatas) {
                return Result.failure(
                    IllegalArgumentException("Reject melebihi jumlah batch ($pcsBatas pcs)")
                )
            }

            if (pcsKeJahit + pcsDisimpan > pcsBatas) {
                return Result.failure(
                    IllegalArgumentException(
                        "Total (ke jahit + disimpan) melebihi jumlah batch ($pcsBatas pcs)"
                    )
                )
            }

            // Kurangi stok kain (hanya batch cutting original, bukan dari_potongan)
            if (!latestBatch.dari_potongan) {
                val kainList = latestBatch.kain_digunakan.filter { it.jumlah_dipakai > 0 }
                if (kainList.isNotEmpty()) {
                    firestore.runTransaction { transaction ->
                        // Baca semua stok kain dulu (reads harus sebelum writes)
                        val kainRefs = kainList.map {
                            firestore.collection("stok_kain").document(it.kain_id)
                        }
                        val kainSnaps = kainRefs.map { transaction.get(it) }

                        // Validasi stok
                        kainSnaps.forEachIndexed { i, snap ->
                            if (!snap.exists())
                                throw IllegalStateException("Kain '${kainList[i].nama_kain}' tidak ditemukan (id: ${kainList[i].kain_id})")
                            val stok = snap.getDouble("stok_tersedia") ?: 0.0
                            if (stok < kainList[i].jumlah_dipakai)
                                throw IllegalStateException(
                                    "Stok kain '${kainList[i].nama_kain}' tidak mencukupi " +
                                    "(tersedia: $stok, dibutuhkan: ${kainList[i].jumlah_dipakai})"
                                )
                        }

                        // Kurangi stok + tulis riwayat
                        kainSnaps.forEachIndexed { i, snap ->
                            val stokTersedia = snap.getDouble("stok_tersedia") ?: 0.0
                            val stokTerpakai = snap.getDouble("stok_terpakai") ?: 0.0
                            val stokBaru = stokTersedia - kainList[i].jumlah_dipakai
                            transaction.update(kainRefs[i], mapOf(
                                "stok_tersedia" to stokBaru,
                                "stok_terpakai" to stokTerpakai + kainList[i].jumlah_dipakai,
                                "updatedAt"     to FieldValue.serverTimestamp()
                            ))
                            val riwayatRef = kainRefs[i].collection("riwayat").document()
                            transaction.set(riwayatRef, mapOf(
                                "tipe"        to "pemakaian_produksi",
                                "jumlah"      to kainList[i].jumlah_dipakai,
                                "stok_sebelum" to stokTersedia,
                                "stok_sesudah" to stokBaru,
                                "catatan"     to "Batch produksi: ${latestBatch.nama_model}",
                                "timestamp"   to FieldValue.serverTimestamp()
                            ))
                        }
                    }.await()
                    Timber.d("Stok kain berhasil dikurangi untuk batch $batchId (${kainList.size} jenis kain)")
                } else {
                    Timber.w("finishCuttingProcess: kain_digunakan kosong/nol untuk batch $batchId — stok kain tidak dikurangi")
                }
            }

            // Update batch: status CUTTING_DONE, pcs_saat_ini dan detail ukuran mengikuti hasil cutting aktual.
            ref.update(mapOf(
                "status"       to "CUTTING_DONE",
                "pcs_saat_ini" to pcsKeJahit,
                "detail_ukuran" to detailKeJahit.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "updatedAt"    to FieldValue.serverTimestamp()
            )).await()

            // Tulis riwayat proses
            ref.collection("riwayat_proses").add(mapOf(
                "tipe"                   to "status_update",
                "status_dari"            to "CUTTING_IN_PROGRESS",
                "status_ke"              to "CUTTING_DONE",
                "updated_by_uid"         to uid,
                "updated_by_nama"        to nama,
                "pcs_berhasil"           to pcsKeJahit,
                "pcs_reject"             to pcsReject,
                "reject_per_ukuran"      to detailRejectUkuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "ke_jahit_per_ukuran"    to detailKeJahit.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "disimpan_per_ukuran"    to detailDisimpan.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "catatan"                to catatan,
                "timestamp"              to FieldValue.serverTimestamp()
            )).await()

            // Jika ada sisa yang disimpan, tambah ke stok potongan
            if (detailDisimpan.isNotEmpty()) {
                StokPotonganRepository().tambahStokPotongan(
                    modelId      = latestBatch.model_id,
                    namaModel    = latestBatch.nama_model,
                    namaWarna    = latestBatch.nama_warna,
                    kodeHexWarna = latestBatch.kode_hex_warna,
                    detail       = detailDisimpan
                ).getOrThrow()
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Gagal selesai cutting process")
            Result.failure(e)
        }
    }

    /**
     * Selesai proses: update status + tulis riwayat dengan pcs hasil + detail reject per ukuran
     */
    suspend fun finishProcess(
        batchId: String,
        statusDari: String,
        statusBaru: String,
        uid: String,
        nama: String,
        pcsBerhasil: Int,
        pcsReject: Int,
        detailRejectUkuran: List<DetailUkuran>,
        catatan: String?
    ): Result<Unit> {
        return try {
            val ref = firestore.collection("batch_produksi").document(batchId)
            firestore.runTransaction { transaction ->
                val latestSnap = transaction.get(ref)
                val latestBatch = latestSnap.toObject(BatchProduksi::class.java)
                    ?: throw IllegalStateException("Batch tidak ditemukan")

                val pcsLimit = latestBatch.pcs_saat_ini ?: latestBatch.total_pcs
                if (pcsReject < 0) {
                    throw IllegalArgumentException("Reject tidak boleh negatif")
                }
                if (pcsBerhasil < 0) {
                    throw IllegalArgumentException("PCS berhasil tidak boleh negatif")
                }
                if (pcsReject > pcsLimit) {
                    throw IllegalArgumentException("Reject melebihi jumlah batch")
                }
                if (pcsBerhasil > pcsLimit) {
                    throw IllegalArgumentException("PCS berhasil melebihi jumlah batch")
                }

                val safePcsBerhasil = minOf(pcsBerhasil, pcsLimit)

                transaction.update(ref, mapOf(
                    "status"       to statusBaru,
                    "pcs_saat_ini" to safePcsBerhasil,
                    "updatedAt"    to FieldValue.serverTimestamp()
                ))

                val riwayatRef = ref.collection("riwayat_proses").document()
                transaction.set(riwayatRef, mapOf(
                    "tipe"              to "status_update",
                    "status_dari"       to statusDari,
                    "status_ke"         to statusBaru,
                    "updated_by_uid"    to uid,
                    "updated_by_nama"   to nama,
                    "pcs_berhasil"      to safePcsBerhasil,
                    "pcs_reject"        to pcsReject,
                    "reject_per_ukuran" to detailRejectUkuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                    "catatan"           to catatan,
                    "timestamp"         to FieldValue.serverTimestamp()
                ))
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Gagal selesai proses $statusBaru")
            Result.failure(e)
        }
    }
}
