package com.yoki.zarqaproduction.data.repository

import com.yoki.zarqaproduction.data.model.kode
import com.yoki.zarqaproduction.data.model.kodeDasar
import java.util.Date
import com.yoki.zarqaproduction.data.LiveCache
import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.*
import kotlinx.coroutines.tasks.await
import timber.log.Timber

class BatchRepository {

    private val firestore = Firebase.firestore

    private fun com.google.firebase.firestore.DocumentSnapshot.toBatchProduksi(): BatchProduksi? {
        val batch = toObject(BatchProduksi::class.java) ?: return null
        return batch.copy(
            id = id,
            detail_ukuran = normalizeDetailUkuran(batch.detail_ukuran),
            sumber_cutting = batch.sumber_cutting.map { lot ->
                lot.copy(ukuran = lot.ukuran?.let(::canonicalUkuran))
            }
        )
    }

    private fun normalizeDetailUkuran(details: List<DetailUkuran>): List<DetailUkuran> =
        details
            .map { it.copy(ukuran = canonicalUkuran(it.ukuran)) }
            .groupBy { it.ukuran }
            .map { (ukuran, values) -> DetailUkuran(ukuran, values.sumOf { it.jumlah_pcs }) }
            .sortedBy { ukuranOrderIndex(it.ukuran) }

    private class KodeBatchBaru(val kode: String, val simpan: () -> Unit)

    /**
     * ID batch bernomor urut (sama dengan web). Nomor terakhir disimpan di
     * `kode_batch/{kunci}` dan diambil di dalam transaksi pembuatan batch, supaya
     * order yang dibuat bersamaan tidak mendapat ID sama. Panggil hasilnya
     * sebelum write pertama.
     */
    private suspend fun siapkanKode(
        dasar: String,
        hanyaJahit: Boolean = false
    ): (Transaction) -> KodeBatchBaru {
        // Batch lama belum tercatat di counter, jadi ID yang sudah ada tetap dicek.
        val terpakai = firestore.collection("batch_produksi")
            .whereGreaterThanOrEqualTo("kode_batch", dasar)
            .whereLessThanOrEqualTo("kode_batch", dasar + "\uf8ff")
            .get()
            .await()
            .documents
            .filter { !hanyaJahit || it.getBoolean("dari_potongan") == true }
            .mapNotNull { it.getString("kode_batch") }
            .toSet()
        val ref = firestore.collection("kode_batch")
            .document(if (hanyaJahit) "jahit_$dasar" else dasar)
        return { transaction ->
            var nomor = (transaction.get(ref).getLong("nomor") ?: 0L) + 1
            fun susun() = if (nomor == 1L) dasar else "$dasar-$nomor"
            while (susun() in terpakai) nomor++
            KodeBatchBaru(susun()) { transaction.set(ref, mapOf("nomor" to nomor)) }
        }
    }

    private fun transaksiBahanBakuPayload(
        nominal: Double,
        deskripsi: String,
        referensi: String,
        catatan: String?,
        dibuatOlehUid: String,
        dibuatOlehNama: String
    ): Map<String, Any> {
        val data = mutableMapOf<String, Any>(
            "tipe" to "pengeluaran",
            "kategori" to "bahan_baku",
            "tanggal" to FieldValue.serverTimestamp(),
            "nominal" to nominal.coerceAtLeast(0.0),
            "deskripsi" to deskripsi.trim(),
            "referensi" to referensi,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!catatan.isNullOrBlank()) data["catatan"] = catatan.trim()
        if (dibuatOlehUid.isNotBlank()) data["dibuat_oleh_uid"] = dibuatOlehUid
        if (dibuatOlehNama.isNotBlank()) data["dibuat_oleh_nama"] = dibuatOlehNama
        return data
    }

    /**
     * Real-time listener: callback dipanggil setiap kali data berubah di Firestore.
     * Kembalikan [ListenerRegistration] dan panggil .remove() saat ViewModel di-clear.
     */
    fun listenToBatchByStatuses(
        statuses: List<String>,
        onError: (Exception) -> Unit = {},
        onUpdate: (List<BatchProduksi>) -> Unit
    ): ListenerRegistration {
        return firestore.collection("batch_produksi")
            .whereIn("status", statuses)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.e(error, "Error listener batch")
                    onError(error)
                    return@addSnapshotListener
                }
                val batches = snapshot?.documents?.mapNotNull { doc ->
                    doc.toBatchProduksi()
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
                doc.toBatchProduksi()
            }
            Result.success(batches)
        } catch (e: Exception) {
            Timber.e(e, "Gagal mengambil batch")
            Result.failure(e)
        }
    }

    /**
     * Listener batch cutting untuk admin gudang: pending, proses, dan selesai.
     */
    fun listenToBatchSelesai(
        limit: Long = 100,
        onError: (Exception) -> Unit = {},
        onUpdate: (List<BatchProduksi>) -> Unit
    ): ListenerRegistration {
        return firestore.collection("batch_produksi")
            .whereIn("status", listOf("PENDING_KAIN", "PENDING_CUTTING", "CUTTING_IN_PROGRESS", "CUTTING_DONE", "JAHIT_IN_PROGRESS", "JAHIT_DONE", "STEAM_IN_PROGRESS", "STEAM_DONE", "COMPLETED"))
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.e(error, "Error listener batch selesai")
                    onError(error)
                    return@addSnapshotListener
                }
                val batches = snapshot?.documents?.mapNotNull { doc ->
                    doc.toBatchProduksi()
                }?.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                    ?.take(limit.toInt())
                    ?: emptyList()
                onUpdate(batches)
            }
    }

    /**
     * Buat batch cutting baru dari admin gudang.
     * Status awal = PENDING_KAIN jika pembagian kain belum lengkap.
     * Kalau detail pcs + kain sudah lengkap, stok kain langsung dikurangi dan
     * status menjadi PENDING_CUTTING.
     */
    suspend fun createBatchCutting(
        model: com.yoki.zarqaproduction.data.model.ModelBaju,
        warnaId: String?,
        warnaNama: String?,
        warnaHex: String?,
        detailUkuran: List<DetailUkuran>,
        kainDigunakan: List<KainDigunakan> = emptyList(),
        penugasanCutting: PenugasanWorker?,
        catatanAdmin: String?,
        dibuatOlehUid: String
    ): Result<String> = runCatching {
        if (detailUkuran.isEmpty()) {
            throw IllegalArgumentException("Detail ukuran tidak boleh kosong")
        }
        val detailUkuranKanonis = normalizeDetailUkuran(detailUkuran)
        val totalPcs = detailUkuranKanonis.sumOf { it.jumlah_pcs }

        val batchRef = firestore.collection("batch_produksi").document()
        val kainList = kainDigunakan.filter { it.jumlah_dipakai > 0.0 }
        val siapCutting = totalPcs > 0 && kainList.isNotEmpty()
        val ambilKode = siapkanKode(kodeDasar(model.nama_model, warnaNama, false, detailUkuranKanonis, Date()))
        val data = mutableMapOf<String, Any?>(
            "model_id" to model.id,
            "nama_model" to model.nama_model,
            "detail_ukuran" to detailUkuranKanonis.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
            "total_pcs" to totalPcs,
            "pcs_saat_ini" to totalPcs,
            "kain_digunakan" to (if (siapCutting) kainList else emptyList<KainDigunakan>()).map {
                mapOf(
                    "kain_id" to it.kain_id,
                    "nama_kain" to it.nama_kain,
                    "satuan" to it.satuan,
                    "jumlah_dipakai" to it.jumlah_dipakai
                )
            },
            "dari_potongan" to false,
            "stok_kain_dipotong" to siapCutting,
            "status" to if (siapCutting) "PENDING_CUTTING" else "PENDING_KAIN",
            "dibuat_oleh" to dibuatOlehUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!warnaNama.isNullOrBlank()) {
            data["nama_warna"] = warnaNama
        }
        if (!warnaHex.isNullOrBlank()) {
            data["kode_hex_warna"] = warnaHex
        }
        if (!catatanAdmin.isNullOrBlank()) {
            data["catatan_admin"] = catatanAdmin
        }
        if (penugasanCutting != null) {
            data["penugasan"] = mapOf(
                "cutting" to mapOf("uid" to penugasanCutting.uid, "nama" to penugasanCutting.nama)
            )
        }
        firestore.runTransaction { transaction ->
            val kode = ambilKode(transaction)
            val kainRefs = (if (siapCutting) kainList else emptyList()).map { firestore.collection("stok_kain").document(it.kain_id) }
            val kainSnaps = kainRefs.map { transaction.get(it) }
            kainSnaps.forEachIndexed { i, snap ->
                val kain = kainList[i]
                if (!snap.exists()) {
                    throw IllegalStateException("Kain '${kain.nama_kain}' tidak ditemukan (id: ${kain.kain_id})")
                }
                val stok = snap.getDouble("stok_tersedia") ?: 0.0
                if (stok < kain.jumlah_dipakai) {
                    throw IllegalStateException(
                        "Stok kain '${snap.getString("nama_kain") ?: kain.nama_kain}' tidak mencukupi " +
                            "(tersedia: $stok, dibutuhkan: ${kain.jumlah_dipakai})"
                    )
                }
            }

            data["kode_batch"] = kode.kode
            kode.simpan()
            transaction.set(batchRef, data)
            transaction.set(batchRef.collection("riwayat_proses").document(), mapOf(
                "tipe" to "status_update",
                "status_dari" to "",
                "status_ke" to if (siapCutting) "PENDING_CUTTING" else "PENDING_KAIN",
                "updated_by_uid" to dibuatOlehUid,
                "updated_by_nama" to "Admin Gudang",
                "pcs_berhasil" to 0,
                "pcs_reject" to 0,
                "catatan" to (catatanAdmin ?: "Order cutting dibuat oleh admin"),
                "timestamp" to FieldValue.serverTimestamp()
            ))

            kainSnaps.forEachIndexed { i, snap ->
                val kain = kainList[i]
                val stokSebelum = snap.getDouble("stok_tersedia") ?: 0.0
                val stokTerpakai = snap.getDouble("stok_terpakai") ?: 0.0
                val stokSesudah = Math.round((stokSebelum - kain.jumlah_dipakai) * 1000) / 1000.0
                transaction.update(kainRefs[i], mapOf(
                    "stok_tersedia" to stokSesudah,
                    "stok_terpakai" to stokTerpakai + kain.jumlah_dipakai,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                transaction.set(kainRefs[i].collection("riwayat").document(), mapOf(
                    "tipe" to "pemakaian_produksi",
                    "jumlah" to kain.jumlah_dipakai,
                    "stok_sebelum" to stokSebelum,
                    "stok_sesudah" to stokSesudah,
                    "batch_id" to batchRef.id,
                    "model_id" to model.id,
                    "nama_model" to model.nama_model,
                    "nama_warna" to warnaNama,
                    "detail_ukuran" to detailUkuranKanonis.map {
                        mapOf("ukuran" to it.ukuran, "pcs" to it.jumlah_pcs)
                    },
                    "catatan" to "Order cutting: ${model.nama_model}",
                    "timestamp" to FieldValue.serverTimestamp()
                ))
            }
        }.await()

        batchRef.id
    }

    suspend fun createBatchCuttingAdmin(
        model: com.yoki.zarqaproduction.data.model.ModelBaju,
        warnaId: String?,
        warnaNama: String?,
        warnaHex: String?,
        detailUkuran: List<DetailUkuran>,
        kainDigunakan: List<KainDigunakan> = emptyList(),
        penugasanCutting: PenugasanWorker?,
        catatanAdmin: String?,
        dibuatOlehUid: String
    ): Result<String> = createBatchCutting(
        model = model,
        warnaId = warnaId,
        warnaNama = warnaNama,
        warnaHex = warnaHex,
        detailUkuran = detailUkuran,
        kainDigunakan = kainDigunakan,
        penugasanCutting = penugasanCutting,
        catatanAdmin = catatanAdmin,
        dibuatOlehUid = dibuatOlehUid
    )

    suspend fun lengkapiKainBatchCutting(
        batchId: String,
        detailUkuran: List<DetailUkuran>,
        kainDigunakan: List<KainDigunakan>,
        updatedByUid: String,
        updatedByNama: String,
        catatan: String?
    ): Result<Unit> = runCatching {
        val totalPcs = detailUkuran.sumOf { it.jumlah_pcs }
        if (totalPcs <= 0) throw IllegalArgumentException("Estimasi pcs harus lebih dari 0")
        val kainList = kainDigunakan.filter { it.kain_id.isNotBlank() && it.jumlah_dipakai > 0.0 }
        if (kainList.isEmpty()) throw IllegalArgumentException("Isi minimal satu kain")

        val batchRef = firestore.collection("batch_produksi").document(batchId)
        firestore.runTransaction { transaction ->
            val batchSnap = transaction.get(batchRef)
            val batch = batchSnap.toBatchProduksi()
                ?: throw IllegalStateException("Batch tidak ditemukan")
            if (batch.status != "PENDING_KAIN") {
                throw IllegalStateException("Pembagian kain hanya untuk batch yang masih menunggu kain")
            }
            if (batch.dari_potongan) {
                throw IllegalStateException("Batch dari potongan tidak memakai pembagian kain")
            }

            val kainRefs = kainList.map { firestore.collection("stok_kain").document(it.kain_id) }
            val kainSnaps = kainRefs.map { transaction.get(it) }
            kainSnaps.forEachIndexed { i, snap ->
                val kain = kainList[i]
                if (!snap.exists()) throw IllegalStateException("Kain '${kain.nama_kain}' tidak ditemukan")
                val stok = snap.getDouble("stok_tersedia") ?: 0.0
                if (stok < kain.jumlah_dipakai) {
                    throw IllegalStateException(
                        "Stok kain '${snap.getString("nama_kain") ?: kain.nama_kain}' tidak mencukupi " +
                            "(tersedia: $stok, dibutuhkan: ${kain.jumlah_dipakai})"
                    )
                }
            }

            transaction.update(batchRef, mapOf(
                "detail_ukuran" to detailUkuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "kain_digunakan" to kainList.map {
                    mapOf(
                        "kain_id" to it.kain_id,
                        "nama_kain" to it.nama_kain,
                        "satuan" to it.satuan,
                        "jumlah_dipakai" to it.jumlah_dipakai
                    )
                },
                "total_pcs" to totalPcs,
                "pcs_saat_ini" to totalPcs,
                "status" to "PENDING_CUTTING",
                "stok_kain_dipotong" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            ))

            transaction.set(batchRef.collection("riwayat_proses").document(), mapOf(
                "tipe" to "status_update",
                "status_dari" to "PENDING_KAIN",
                "status_ke" to "PENDING_CUTTING",
                "updated_by_uid" to updatedByUid,
                "updated_by_nama" to updatedByNama,
                "pcs_berhasil" to totalPcs,
                "pcs_reject" to 0,
                "detail_ukuran" to detailUkuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "catatan" to (catatan?.takeIf { it.isNotBlank() } ?: "Pembagian kain produksi dilengkapi"),
                "timestamp" to FieldValue.serverTimestamp()
            ))

            kainSnaps.forEachIndexed { i, snap ->
                val kain = kainList[i]
                val stokSebelum = snap.getDouble("stok_tersedia") ?: 0.0
                val stokTerpakai = snap.getDouble("stok_terpakai") ?: 0.0
                val stokSesudah = Math.round((stokSebelum - kain.jumlah_dipakai) * 1000) / 1000.0
                transaction.update(kainRefs[i], mapOf(
                    "stok_tersedia" to stokSesudah,
                    "stok_terpakai" to stokTerpakai + kain.jumlah_dipakai,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                transaction.set(kainRefs[i].collection("riwayat").document(), mapOf(
                    "tipe" to "pemakaian_produksi",
                    "jumlah" to kain.jumlah_dipakai,
                    "stok_sebelum" to stokSebelum,
                    "stok_sesudah" to stokSesudah,
                    "batch_id" to batch.id,
                    "model_id" to batch.model_id,
                    "nama_model" to batch.nama_model,
                    "nama_warna" to batch.nama_warna,
                    "detail_ukuran" to detailUkuran.map {
                        mapOf("ukuran" to it.ukuran, "pcs" to it.jumlah_pcs)
                    },
                    "catatan" to "Order cutting: ${batch.nama_model}",
                    "timestamp" to FieldValue.serverTimestamp()
                ))
            }
        }.await()
    }

    suspend fun batalkanBatchCutting(
        batchId: String,
        dibatalkanOlehUid: String,
        dibatalkanOlehNama: String
    ): Result<Unit> = runCatching {
        val batchRef = firestore.collection("batch_produksi").document(batchId)
        firestore.runTransaction { transaction ->
            val batchSnap = transaction.get(batchRef)
            val batch = batchSnap.toBatchProduksi()
                ?: throw IllegalStateException("Batch tidak ditemukan")

            if (batch.status == "COMPLETED") {
                throw IllegalStateException("Batch yang sudah selesai tidak bisa dibatalkan")
            }

            val kainList = if (!batch.dari_potongan && batch.stok_kain_dipotong) {
                batch.kain_digunakan.filter { it.jumlah_dipakai > 0.0 }
            } else {
                emptyList()
            }
            val kainRefs = kainList.map { firestore.collection("stok_kain").document(it.kain_id) }
            val kainSnaps = kainRefs.map { transaction.get(it) }

            kainSnaps.forEachIndexed { i, snap ->
                if (!snap.exists()) return@forEachIndexed
                val kain = kainList[i]
                val stokSebelum = snap.getDouble("stok_tersedia") ?: 0.0
                val stokTerpakai = snap.getDouble("stok_terpakai") ?: 0.0
                val stokSesudah = stokSebelum + kain.jumlah_dipakai
                transaction.update(kainRefs[i], mapOf(
                    "stok_tersedia" to stokSesudah,
                    "stok_terpakai" to maxOf(0.0, stokTerpakai - kain.jumlah_dipakai),
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                transaction.set(kainRefs[i].collection("riwayat").document(), mapOf(
                    "tipe" to "pembatalan_produksi",
                    "jumlah" to kain.jumlah_dipakai,
                    "stok_sebelum" to stokSebelum,
                    "stok_sesudah" to stokSesudah,
                    "batch_id" to batch.id,
                    "model_id" to batch.model_id,
                    "nama_model" to batch.nama_model,
                    "nama_warna" to batch.nama_warna,
                    "catatan" to "Pembatalan order cutting oleh $dibatalkanOlehNama",
                    "timestamp" to FieldValue.serverTimestamp()
                ))
            }

            transaction.delete(batchRef)
        }.await()
    }

    private fun sumberCuttingMap(source: SumberCutting): MutableMap<String, Any> {
        val map = mutableMapOf<String, Any>(
            "batch_id" to source.batch_id,
            "nama_model" to source.nama_model
        )
        source.nama_warna?.let { map["nama_warna"] = it }
        source.ukuran?.let { map["ukuran"] = it }
        source.jumlah_pcs?.let { map["jumlah_pcs"] = it }
        source.penugasan?.cutting?.let { worker ->
            map["penugasan"] = mapOf(
                "cutting" to mapOf("uid" to worker.uid, "nama" to worker.nama)
            )
        }
        return map
    }

    private fun fallbackSumberCutting(batch: BatchProduksi, ukuran: String, jumlahPcs: Int): SumberCutting {
        return SumberCutting(
            batch_id = batch.id,
            nama_model = batch.nama_model,
            nama_warna = batch.nama_warna,
            ukuran = ukuran,
            jumlah_pcs = jumlahPcs,
            penugasan = batch.penugasan?.cutting?.let { Penugasan(cutting = it) }
        )
    }

    private fun fallbackSumberCuttingHijab(batch: BatchProduksi, jumlahPcs: Int): SumberCutting {
        return SumberCutting(
            batch_id = batch.id,
            nama_model = batch.nama_model,
            nama_warna = batch.nama_warna,
            jumlah_pcs = jumlahPcs,
            penugasan = batch.penugasan?.cutting?.let { Penugasan(cutting = it) }
        )
    }

    private fun consumeSumberCuttingLots(
        queue: List<SumberCutting>,
        qty: Int,
        fallback: SumberCutting
    ): Pair<List<SumberCutting>, List<SumberCutting>> {
        val consumed = mutableListOf<SumberCutting>()
        val remaining = mutableListOf<SumberCutting>()
        var sisa = qty

        queue.forEach { lot ->
            val tersedia = lot.jumlah_pcs ?: 0
            if (sisa <= 0 || tersedia <= 0) {
                remaining.add(lot)
                return@forEach
            }
            val diambil = minOf(sisa, tersedia)
            consumed.add(lot.copy(jumlah_pcs = diambil))
            sisa -= diambil
            if (tersedia > diambil) {
                remaining.add(lot.copy(jumlah_pcs = tersedia - diambil))
            }
        }

        if (sisa > 0) {
            consumed.add(fallback.copy(jumlah_pcs = sisa))
        }
        return consumed to remaining
    }

    /**
     * Buat batch jahit dari pool stok_potongan seperti web createBatchDariPotongan.
     * Batch cutting asli tetap menjadi riwayat; stok potongan dikurangi agar tidak bisa dipakai dua kali.
     */
    suspend fun createBatchJahitDariPotongan(
        cuttingBatchId: String,
        pekerjaJahit: PenugasanWorker,
        dibuatOlehUid: String
    ): Result<String> = runCatching {
        val cuttingRef = firestore.collection("batch_produksi").document(cuttingBatchId)
        val cuttingSnap = cuttingRef.get().await()
        val cuttingBatch = cuttingSnap.toBatchProduksi()
            ?: throw IllegalStateException("Batch cutting tidak ditemukan")
        if (cuttingBatch.status != "CUTTING_DONE") {
            throw IllegalStateException("Hanya hasil cutting selesai yang bisa diproses ke jahit")
        }
        if (cuttingBatch.dari_potongan) {
            throw IllegalStateException("Batch ini sudah berasal dari stok potongan")
        }

        if (cuttingBatch.jenis_produk == "hijab") {
            return@runCatching createBatchJahitHijabDariPotongan(
                cuttingBatch,
                pekerjaJahit,
                dibuatOlehUid
            )
        }

        val detailDipakai = normalizeDetailUkuran(cuttingBatch.detail_ukuran).filter { it.jumlah_pcs > 0 }
        if (detailDipakai.isEmpty()) throw IllegalArgumentException("Detail ukuran kosong")

        data class PotonganRef(
            val detail: DetailUkuran,
            val ref: com.google.firebase.firestore.DocumentReference
        )

        val refs = detailDipakai.map { detail ->
            val baseQuery = firestore.collection("stok_potongan")
                .whereEqualTo("model_id", cuttingBatch.model_id)
                .whereIn("ukuran", ukuranAliases(detail.ukuran))
            val snap = (if (cuttingBatch.nama_warna != null) {
                baseQuery.whereEqualTo("nama_warna", cuttingBatch.nama_warna)
            } else {
                baseQuery
            }).get().await()
            if (snap.isEmpty) throw IllegalStateException("Stok potongan ${detail.ukuran} tidak ditemukan")
            PotonganRef(detail, snap.documents[0].reference)
        }

        val childRef = firestore.collection("batch_produksi").document()
        // Sama dengan web: order jahit memakai ID batch cutting asalnya.
        val ambilKode = siapkanKode(cuttingBatch.kode(), hanyaJahit = true)
        firestore.runTransaction { transaction ->
            val kode = ambilKode(transaction)
            val latestSnap = transaction.get(cuttingRef)
            val latest = latestSnap.toBatchProduksi()
                ?: throw IllegalStateException("Batch cutting tidak ditemukan")
            if (latest.status != "CUTTING_DONE") {
                throw IllegalStateException("Status batch sudah berubah")
            }

            val stokSnaps = refs.map { entry -> entry to transaction.get(entry.ref) }
            stokSnaps.forEach { (entry, snap) ->
                if (!snap.exists()) throw IllegalStateException("Stok potongan ${entry.detail.ukuran} tidak ditemukan")
                val tersedia = (snap.getLong("stok_tersedia") ?: 0L).toInt()
                if (tersedia < entry.detail.jumlah_pcs) {
                    throw IllegalStateException("Stok potongan ${entry.detail.ukuran} tidak cukup (tersedia: $tersedia pcs)")
                }
            }

            val sumberCuttingBaru = mutableListOf<SumberCutting>()
            stokSnaps.forEach { (entry, snap) ->
                val stok = snap.toObject(StokPotongan::class.java) ?: StokPotongan()
                val fallback = fallbackSumberCutting(latest, entry.detail.ukuran, entry.detail.jumlah_pcs)
                val (consumed, remaining) = consumeSumberCuttingLots(
                    queue = stok.sumber_cutting,
                    qty = entry.detail.jumlah_pcs,
                    fallback = fallback
                )
                sumberCuttingBaru.addAll(consumed.map { it.copy(ukuran = entry.detail.ukuran) })

                transaction.update(entry.ref, mapOf(
                    "stok_tersedia" to (stok.stok_tersedia - entry.detail.jumlah_pcs),
                    "total_terpakai" to (stok.total_terpakai + entry.detail.jumlah_pcs),
                    "sumber_cutting" to remaining.map { sumberCuttingMap(it) },
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }

            val totalPcs = detailDipakai.sumOf { it.jumlah_pcs }
            val penugasan = mutableMapOf<String, Any>()
            latest.penugasan?.cutting?.let { worker ->
                penugasan["cutting"] = mapOf("uid" to worker.uid, "nama" to worker.nama)
            }
            penugasan["jahit"] = mapOf("uid" to pekerjaJahit.uid, "nama" to pekerjaJahit.nama)

            val childData = mutableMapOf<String, Any?>(
                "kode_batch" to kode.kode,
                "model_id" to latest.model_id,
                "nama_model" to latest.nama_model,
                "detail_ukuran" to detailDipakai.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "total_pcs" to totalPcs,
                "pcs_saat_ini" to totalPcs,
                "kain_digunakan" to emptyList<Map<String, Any>>(),
                "status" to "CUTTING_DONE",
                "dari_potongan" to true,
                "stok_potongan_synced" to true,
                "sumber_batch_id" to latest.id,
                "sumber_cutting" to sumberCuttingBaru.map { sumberCuttingMap(it) },
                "penugasan" to penugasan,
                "dibuat_oleh" to dibuatOlehUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            latest.nama_warna?.let { childData["nama_warna"] = it }
            latest.kode_hex_warna?.let { childData["kode_hex_warna"] = it }
            latest.kode_hex_list?.let { childData["kode_hex_list"] = it }
            latest.catatan_admin?.let { childData["catatan_admin"] = it }

            kode.simpan()
            transaction.set(childRef, childData)
            transaction.set(childRef.collection("riwayat_proses").document(), mapOf(
                "tipe" to "status_update",
                "status_dari" to "CUTTING_DONE",
                "status_ke" to "CUTTING_DONE",
                "updated_by_uid" to dibuatOlehUid,
                "updated_by_nama" to pekerjaJahit.nama,
                "pcs_berhasil" to totalPcs,
                "pcs_reject" to 0,
                "detail_ukuran" to detailDipakai.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "catatan" to "Order jahit dibuat dari stok potongan",
                "timestamp" to FieldValue.serverTimestamp()
            ))
        }.await()

        childRef.id
    }

    private suspend fun createBatchJahitHijabDariPotongan(
        cuttingBatch: BatchProduksi,
        pekerjaJahit: PenugasanWorker,
        dibuatOlehUid: String
    ): String {
        val modelHijabId = cuttingBatch.model_hijab_id ?: cuttingBatch.model_id
        val jumlahPcs = (cuttingBatch.pcs_saat_ini ?: cuttingBatch.total_pcs).coerceAtLeast(0)
        if (modelHijabId.isBlank() || jumlahPcs <= 0) {
            throw IllegalArgumentException("Data batch hijab tidak lengkap")
        }

        val potonganCandidates = firestore.collection("stok_potongan")
            .whereEqualTo("model_hijab_id", modelHijabId)
            .get()
            .await()
        val potonganDoc = potonganCandidates.documents.firstOrNull { doc ->
            (doc.getString("nama_warna") ?: "") == (cuttingBatch.nama_warna ?: "")
        } ?: throw IllegalStateException("Stok potongan hijab ${cuttingBatch.nama_model} tidak ditemukan")

        val cuttingRef = firestore.collection("batch_produksi").document(cuttingBatch.id)
        val potonganRef = potonganDoc.reference
        val childRef = firestore.collection("batch_produksi").document()
        val ambilKode = siapkanKode(cuttingBatch.kode(), hanyaJahit = true)

        firestore.runTransaction { transaction ->
            val kode = ambilKode(transaction)
            val latest = transaction.get(cuttingRef).toBatchProduksi()
                ?: throw IllegalStateException("Batch cutting tidak ditemukan")
            if (latest.status != "CUTTING_DONE") throw IllegalStateException("Status batch sudah berubah")

            val stokSnap = transaction.get(potonganRef)
            val stok = stokSnap.toObject(StokPotongan::class.java)
                ?: throw IllegalStateException("Stok potongan hijab tidak ditemukan")
            if (stok.stok_tersedia < jumlahPcs) {
                throw IllegalStateException("Stok potongan hijab tidak cukup (tersedia: ${stok.stok_tersedia} pcs)")
            }
            val fallback = fallbackSumberCuttingHijab(latest, jumlahPcs)
            val (consumed, remaining) = consumeSumberCuttingLots(stok.sumber_cutting, jumlahPcs, fallback)
            transaction.update(potonganRef, mapOf(
                "stok_tersedia" to stok.stok_tersedia - jumlahPcs,
                "total_terpakai" to stok.total_terpakai + jumlahPcs,
                "sumber_cutting" to remaining.map(::sumberCuttingMap),
                "updatedAt" to FieldValue.serverTimestamp()
            ))

            val penugasan = mutableMapOf<String, Any>(
                "jahit" to mapOf("uid" to pekerjaJahit.uid, "nama" to pekerjaJahit.nama)
            )
            latest.penugasan?.cutting?.let { worker ->
                penugasan["cutting"] = mapOf("uid" to worker.uid, "nama" to worker.nama)
            }
            val childData = mutableMapOf<String, Any?>(
                "kode_batch" to kode.kode,
                "jenis_produk" to "hijab",
                "model_id" to latest.model_id,
                "model_hijab_id" to modelHijabId,
                "stok_hijab_id" to latest.stok_hijab_id,
                "nama_model" to latest.nama_model,
                "detail_ukuran" to emptyList<Map<String, Any>>(),
                "total_pcs" to jumlahPcs,
                "jumlah_target" to jumlahPcs,
                "pcs_saat_ini" to jumlahPcs,
                "status" to "CUTTING_DONE",
                "dari_potongan" to true,
                "stok_potongan_synced" to true,
                "sumber_batch_id" to latest.id,
                "sumber_cutting" to consumed.map(::sumberCuttingMap),
                "penugasan" to penugasan,
                "dibuat_oleh" to dibuatOlehUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            latest.warna_id?.let { childData["warna_id"] = it }
            latest.nama_warna?.let { childData["nama_warna"] = it }
            latest.kode_hex_warna?.let { childData["kode_hex_warna"] = it }
            latest.catatan_admin?.let { childData["catatan_admin"] = it }
            kode.simpan()
            transaction.set(childRef, childData)
            transaction.set(childRef.collection("riwayat_proses").document(), mapOf(
                "tipe" to "status_update",
                "status_dari" to "CUTTING_DONE",
                "status_ke" to "CUTTING_DONE",
                "updated_by_uid" to dibuatOlehUid,
                "updated_by_nama" to pekerjaJahit.nama,
                "pcs_berhasil" to jumlahPcs,
                "pcs_reject" to 0,
                "catatan" to "Order jahit hijab dibuat dari stok potongan",
                "timestamp" to FieldValue.serverTimestamp()
            ))
        }.await()
        return childRef.id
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
            val riwayatRef = ref.collection("riwayat_proses").document("status_$statusBaru")

            firestore.runTransaction { transaction ->
                val batchSnap = transaction.get(ref)
                val batch = batchSnap.toBatchProduksi()
                    ?: throw IllegalStateException("Batch tidak ditemukan")
                if (batch.status == statusBaru) {
                    return@runTransaction
                }
                if (batch.status == "PENDING_KAIN" && statusBaru == "CUTTING_IN_PROGRESS") {
                    throw IllegalStateException("Lengkapi pembagian kain sebelum mulai cutting.")
                }
                if (batch.status != statusDari) {
                    throw IllegalStateException("Status batch sudah berubah, tarik refresh dulu")
                }

                val kainList = if (statusBaru == "CUTTING_IN_PROGRESS" && !batch.dari_potongan && !batch.stok_kain_dipotong) {
                    val list = batch.kain_digunakan.filter { it.jumlah_dipakai > 0.0 }
                    val totalPcs = batch.detail_ukuran.sumOf { it.jumlah_pcs }
                    if (totalPcs > 0 && list.isEmpty()) {
                        throw IllegalStateException("Kain belum diinput. Lengkapi kain sebelum mulai cutting.")
                    }
                    list
                } else {
                    emptyList()
                }

                val kainRefs = kainList.map { firestore.collection("stok_kain").document(it.kain_id) }
                val kainSnaps = kainRefs.map { transaction.get(it) }
                kainSnaps.forEachIndexed { i, snap ->
                    val kain = kainList[i]
                    if (!snap.exists()) {
                        throw IllegalStateException("Kain '${kain.nama_kain}' tidak ditemukan (id: ${kain.kain_id})")
                    }
                    val stok = snap.getDouble("stok_tersedia") ?: 0.0
                    if (stok < kain.jumlah_dipakai) {
                        throw IllegalStateException(
                            "Stok kain '${snap.getString("nama_kain") ?: kain.nama_kain}' tidak mencukupi " +
                                "(tersedia: $stok, dibutuhkan: ${kain.jumlah_dipakai})"
                        )
                    }
                }

                val updateMap = mutableMapOf<String, Any>(
                    "status" to statusBaru,
                    "penugasan.$penugasanKey" to mapOf("uid" to uid, "nama" to nama),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (initialPcsSaatIni != null) updateMap["pcs_saat_ini"] = initialPcsSaatIni
                if (kainList.isNotEmpty()) updateMap["stok_kain_dipotong"] = true
                transaction.update(ref, updateMap)

                transaction.set(riwayatRef, mapOf(
                    "tipe"            to "status_update",
                    "status_dari"     to statusDari,
                    "status_ke"       to statusBaru,
                    "updated_by_uid"  to uid,
                    "updated_by_nama" to nama,
                    "pcs_berhasil"    to 0,
                    "pcs_reject"      to 0,
                    "timestamp"       to FieldValue.serverTimestamp()
                ))

                kainSnaps.forEachIndexed { i, snap ->
                    val kain = kainList[i]
                    val stokSebelum = snap.getDouble("stok_tersedia") ?: 0.0
                    val stokTerpakai = snap.getDouble("stok_terpakai") ?: 0.0
                    val stokSesudah = Math.round((stokSebelum - kain.jumlah_dipakai) * 1000) / 1000.0
                    transaction.update(kainRefs[i], mapOf(
                        "stok_tersedia" to stokSesudah,
                        "stok_terpakai" to stokTerpakai + kain.jumlah_dipakai,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                    transaction.set(kainRefs[i].collection("riwayat").document(), mapOf(
                        "tipe" to "pemakaian_produksi",
                        "jumlah" to kain.jumlah_dipakai,
                        "stok_sebelum" to stokSebelum,
                        "stok_sesudah" to stokSesudah,
                        "batch_id" to batch.id,
                        "model_id" to batch.model_id,
                        "nama_model" to batch.nama_model,
                        "nama_warna" to batch.nama_warna,
                        "detail_ukuran" to batch.detail_ukuran.map {
                            mapOf("ukuran" to it.ukuran, "pcs" to it.jumlah_pcs)
                        },
                        "catatan" to "Batch produksi: ${batch.nama_model}",
                        "timestamp" to FieldValue.serverTimestamp()
                    ))
                }
            }.await()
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
        catatan: String?,
        kainDipakai: List<com.yoki.zarqaproduction.data.model.KainDigunakan>?
    ): Result<Unit> {
        return try {
            val ref = firestore.collection("batch_produksi").document(batchId)
            val latestSnap = ref.get().await()
            val latestBatch = latestSnap.toBatchProduksi()
                ?: return Result.failure(IllegalStateException("Batch tidak ditemukan"))
            if (latestBatch.status == "CUTTING_DONE") {
                return Result.success(Unit)
            }
            if (latestBatch.status != "CUTTING_IN_PROGRESS") {
                return Result.failure(IllegalStateException("Status batch sudah berubah, tarik refresh dulu"))
            }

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

            // Effective kain list: gunakan input dari UI jika diberikan, atau fallback ke kain_digunakan di batch
            val originalKainList = latestBatch.kain_digunakan
            val effectiveKainList = if (!kainDipakai.isNullOrEmpty()) {
                kainDipakai
            } else {
                originalKainList
            }


            // Update batch: status CUTTING_DONE, pcs_saat_ini dan detail ukuran mengikuti hasil cutting aktual.
            val updateMap = mutableMapOf<String, Any>(
                "status"       to "CUTTING_DONE",
                "pcs_saat_ini" to pcsKeJahit,
                "detail_ukuran" to detailKeJahit.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "updatedAt"    to FieldValue.serverTimestamp()
            )
            // jika ada input kain, simpan ringkasan total yard di batch juga
            val totalYard = effectiveKainList.sumOf { it.jumlah_dipakai }
            if (totalYard > 0.0) updateMap["kain_total_yard"] = totalYard

            ref.update(updateMap).await()

            // Tulis riwayat proses
            val riwayatMap = mutableMapOf<String, Any?>(
                "tipe"                   to "status_update",
                "status_dari"            to "CUTTING_IN_PROGRESS",
                "status_ke"              to "CUTTING_DONE",
                "updated_by_uid"         to uid,
                "updated_by_nama"        to nama,
                "pcs_berhasil"           to pcsKeJahit,
                "pcs_reject"             to pcsReject,
                "detail_ukuran"          to detailKeJahit.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "detail_reject"          to detailRejectUkuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "reject_per_ukuran"      to detailRejectUkuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "ke_jahit_per_ukuran"    to detailKeJahit.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "disimpan_per_ukuran"    to detailDisimpan.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "catatan"                to catatan,
                "timestamp"              to FieldValue.serverTimestamp()
            )
            if (totalYard > 0.0) riwayatMap["kain_total_yard"] = totalYard
            if (!kainDipakai.isNullOrEmpty()) {
                riwayatMap["kain_digunakan"] = effectiveKainList.map { mapOf("kain_id" to it.kain_id, "nama_kain" to it.nama_kain, "satuan" to it.satuan, "jumlah_dipakai" to it.jumlah_dipakai) }
            }

            ref.collection("riwayat_proses").document("status_CUTTING_DONE").set(riwayatMap).await()

            if (!latestBatch.dari_potongan &&
                (latestBatch.jenis_produk == "hijab" || detailKeJahit.isNotEmpty())
            ) {
                try {
                    syncCuttingResultToStokPotongan(batchId, detailKeJahit)
                } catch (syncError: Exception) {
                    Timber.w(syncError, "Gagal sinkron stok potongan untuk batch $batchId")
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Gagal selesai cutting process")
            Result.failure(e)
        }
    }

    private suspend fun syncCuttingResultToStokPotongan(
        batchId: String,
        detailBerhasil: List<DetailUkuran>
    ) {
        fun warnaKey(namaWarna: String): String =
            namaWarna.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

        fun stokPotonganId(modelId: String, ukuran: String, namaWarna: String?): String {
            if (namaWarna.isNullOrBlank()) return "${modelId}__${ukuran}"
            return "${modelId}__${ukuran}__${warnaKey(namaWarna)}"
        }

        val batchRef = firestore.collection("batch_produksi").document(batchId)
        val currentSnap = batchRef.get().await()
        val batch = currentSnap.toBatchProduksi()
            ?: throw IllegalStateException("Batch tidak ditemukan")
        if (batch.status != "CUTTING_DONE") throw IllegalStateException("Hanya batch Cutting Selesai yang bisa disinkronkan")
        if (batch.dari_potongan || batch.stok_potongan_synced) return

        if (batch.jenis_produk == "hijab") {
            syncCuttingResultToStokPotonganHijab(batch)
            return
        }

        data class PotonganRef(
            val detail: DetailUkuran,
            val ref: com.google.firebase.firestore.DocumentReference
        )

        val refs = detailBerhasil
            .filter { it.jumlah_pcs > 0 }
            .map { item ->
                val baseQuery = firestore.collection("stok_potongan")
                    .whereEqualTo("model_id", batch.model_id)
                    .whereIn("ukuran", ukuranAliases(item.ukuran))
                val snap = (if (batch.nama_warna != null) {
                    baseQuery.whereEqualTo("nama_warna", batch.nama_warna)
                } else {
                    baseQuery
                }).get().await()
                val ref = if (snap.isEmpty) {
                    firestore.collection("stok_potongan").document(
                        stokPotonganId(batch.model_id, item.ukuran, batch.nama_warna)
                    )
                } else {
                    snap.documents[0].reference
                }
                PotonganRef(item, ref)
            }

        firestore.runTransaction { transaction ->
            val latestSnap = transaction.get(batchRef)
            val latest = latestSnap.toBatchProduksi()
                ?: throw IllegalStateException("Batch tidak ditemukan")
            if (latest.status != "CUTTING_DONE") throw IllegalStateException("Hanya batch Cutting Selesai yang bisa disinkronkan")
            if (latest.dari_potongan || latest.stok_potongan_synced) return@runTransaction

            refs.forEach { entry ->
                val stokSnap = transaction.get(entry.ref)
                val stokSebelum = if (stokSnap.exists()) (stokSnap.getLong("stok_tersedia") ?: 0L).toInt() else 0
                val totalMasukLama = if (stokSnap.exists()) (stokSnap.getLong("total_masuk") ?: 0L).toInt() else 0
                val stokSesudah = stokSebelum + entry.detail.jumlah_pcs
                val lot = mutableMapOf<String, Any>(
                    "batch_id" to latest.id,
                    "nama_model" to latest.nama_model,
                    "ukuran" to entry.detail.ukuran,
                    "jumlah_pcs" to entry.detail.jumlah_pcs
                )
                latest.nama_warna?.let { lot["nama_warna"] = it }
                latest.penugasan?.cutting?.let { worker ->
                    lot["penugasan"] = mapOf(
                        "cutting" to mapOf("uid" to worker.uid, "nama" to worker.nama)
                    )
                }

                @Suppress("UNCHECKED_CAST")
                val sumberLama = if (stokSnap.exists()) {
                    stokSnap.get("sumber_cutting") as? List<Map<String, Any>>
                } else {
                    null
                } ?: emptyList()

                if (!stokSnap.exists()) {
                    val data = mutableMapOf<String, Any>(
                        "model_id" to latest.model_id,
                        "nama_model" to latest.nama_model,
                        "ukuran" to entry.detail.ukuran,
                        "stok_tersedia" to stokSesudah,
                        "total_masuk" to entry.detail.jumlah_pcs,
                        "total_terpakai" to 0,
                        "sumber_cutting" to listOf(lot),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    latest.nama_warna?.let { data["nama_warna"] = it }
                    latest.kode_hex_warna?.let { data["kode_hex_warna"] = it }
                    transaction.set(entry.ref, data)
                } else {
                    val update = mutableMapOf<String, Any>(
                        "stok_tersedia" to stokSesudah,
                        "total_masuk" to totalMasukLama + entry.detail.jumlah_pcs,
                        "sumber_cutting" to (sumberLama + lot),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    latest.nama_warna?.let { update["nama_warna"] = it }
                    latest.kode_hex_warna?.let { update["kode_hex_warna"] = it }
                    transaction.update(entry.ref, update)
                }
            }

            transaction.update(batchRef, mapOf(
                "stok_potongan_synced" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    /** [segar] dipakai setelah menulis lewat transaksi, yang tidak langsung mengubah cache. */
    suspend fun listStokKain(segar: Boolean = false): Result<List<com.yoki.zarqaproduction.data.model.StokKain>> {
        return try {
            val query = firestore.collection("stok_kain")
            if (segar) LiveCache.segarkan(query)
            val snapshot = LiveCache.get(query)
            val list = snapshot.documents.map { doc ->
                val nama = doc.getString("nama_kain") ?: ""
                val warnaId = doc.getString("warna_id")
                val namaWarna = doc.getString("nama_warna")
                val kodeHexWarna = doc.getString("kode_hex_warna")
                val satuan = doc.getString("satuan") ?: ""
                val stok = doc.getDouble("stok_tersedia") ?: 0.0
                val stokTerpakai = doc.getDouble("stok_terpakai") ?: 0.0
                val hargaPerUnit = doc.getDouble("harga_per_unit")
                val catatan = doc.getString("catatan")
                com.yoki.zarqaproduction.data.model.StokKain(
                    id = doc.id,
                    master_kain_id = doc.getString("master_kain_id"),
                    nama_kain = nama,
                    warna_id = warnaId,
                    nama_warna = namaWarna,
                    kode_hex_warna = kodeHexWarna,
                    satuan = satuan,
                    stok_tersedia = stok,
                    stok_terpakai = stokTerpakai,
                    harga_per_unit = hargaPerUnit,
                    catatan = catatan
                )
            }.sortedWith(compareBy<com.yoki.zarqaproduction.data.model.StokKain> { it.nama_kain }.thenBy { it.nama_warna.orEmpty() })
            Result.success(list)
        } catch (e: Exception) {
            Timber.e(e, "Gagal mengambil daftar stok_kain")
            Result.failure(e)
        }
    }

    suspend fun tambahStokKain(
        masterKainId: String?,
        namaKain: String,
        warna: Warna?,
        satuan: String,
        stokAwal: Double,
        hargaPerUnit: Double?,
        catatan: String?,
        dibuatOlehUid: String,
        dibuatOlehNama: String
    ): Result<String> = runCatching {
        if (namaKain.isBlank()) throw IllegalArgumentException("Nama kain wajib diisi")
        if (satuan.isBlank()) throw IllegalArgumentException("Satuan wajib dipilih")
        if (stokAwal < 0.0) throw IllegalArgumentException("Stok awal tidak valid")

        // Jenis + warna yang sama tidak boleh dobel (sama dengan web).
        val kembar = firestore.collection("stok_kain").get().await().documents.any {
            it.getString("nama_kain").orEmpty().trim().equals(namaKain.trim(), ignoreCase = true) &&
                it.getString("warna_id").orEmpty() == warna?.id.orEmpty()
        }
        if (kembar) throw IllegalArgumentException("Kain dengan jenis dan warna ini sudah ada. Gunakan Restock.")

        val ref = firestore.collection("stok_kain").document()
        val riwayatRef = ref.collection("riwayat").document()
        val harga = hargaPerUnit?.takeIf { it > 0.0 }
        val nominal = stokAwal * (harga ?: 0.0)
        val transaksiRef = if (nominal > 0.0) firestore.collection("transaksi_keuangan").document() else null
        val data = mutableMapOf<String, Any?>(
            "master_kain_id" to masterKainId,
            "nama_kain" to namaKain.trim(),
            "satuan" to satuan,
            "stok_tersedia" to stokAwal,
            "stok_terpakai" to 0.0,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        warna?.let {
            data["warna_id"] = it.id
            data["nama_warna"] = it.nama_warna
            data["kode_hex_warna"] = it.kode_hex
        }
        if (harga != null) data["harga_per_unit"] = harga
        if (!catatan.isNullOrBlank()) data["catatan"] = catatan.trim()

        firestore.runTransaction { transaction ->
            transaction.set(ref, data)
            if (stokAwal > 0.0) {
                transaction.set(riwayatRef, mapOf(
                    "tipe" to "stok_awal",
                    "jumlah" to stokAwal,
                    "stok_sebelum" to 0.0,
                    "stok_sesudah" to stokAwal,
                    "catatan" to (catatan?.trim() ?: "Stok awal"),
                    "harga_per_unit" to (harga ?: 0.0),
                    "timestamp" to FieldValue.serverTimestamp()
                ))
            }
            if (transaksiRef != null) {
                val warnaText = warna?.nama_warna?.takeIf { it.isNotBlank() }?.let { " - $it" } ?: ""
                transaction.set(transaksiRef, transaksiBahanBakuPayload(
                    nominal = nominal,
                    deskripsi = "Pembelian bahan baku: ${namaKain.trim()}$warnaText",
                    referensi = "stok_kain:${ref.id}",
                    catatan = catatan,
                    dibuatOlehUid = dibuatOlehUid,
                    dibuatOlehNama = dibuatOlehNama
                ))
            }
        }.await()
        ref.id
    }

    suspend fun restockKain(
        id: String,
        jumlah: Double,
        catatan: String?,
        supplier: String?,
        hargaPerUnit: Double?,
        catatPembelian: Boolean,
        dibuatOlehUid: String,
        dibuatOlehNama: String
    ): Result<Unit> = runCatching {
        if (jumlah <= 0.0) throw IllegalArgumentException("Jumlah restock harus lebih dari 0")
        val ref = firestore.collection("stok_kain").document(id)
        val riwayatRef = ref.collection("riwayat").document()
        val harga = hargaPerUnit?.takeIf { it > 0.0 }
        val transaksiRef = if (catatPembelian && harga != null) firestore.collection("transaksi_keuangan").document() else null
        firestore.runTransaction { transaction ->
            val snap = transaction.get(ref)
            if (!snap.exists()) throw IllegalArgumentException("Kain tidak ditemukan")
            val stokSebelum = snap.getDouble("stok_tersedia") ?: 0.0
            val stokSesudah = stokSebelum + jumlah
            val update = mutableMapOf<String, Any>(
                "stok_tersedia" to stokSesudah,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (harga != null) update["harga_per_unit"] = harga
            transaction.update(ref, update)
            val riwayat = mutableMapOf<String, Any>(
                "tipe" to "restock",
                "jumlah" to jumlah,
                "stok_sebelum" to stokSebelum,
                "stok_sesudah" to stokSesudah,
                "timestamp" to FieldValue.serverTimestamp()
            )
            if (!catatan.isNullOrBlank()) riwayat["catatan"] = catatan.trim()
            if (!supplier.isNullOrBlank()) riwayat["supplier"] = supplier.trim()
            if (harga != null) riwayat["harga_per_unit"] = harga
            transaction.set(riwayatRef, riwayat)
            if (transaksiRef != null) {
                val hargaBeli = harga ?: 0.0
                val namaKain = snap.getString("nama_kain") ?: "Kain"
                val warnaText = snap.getString("nama_warna")?.takeIf { it.isNotBlank() }?.let { " - $it" } ?: ""
                val supplierText = supplier?.takeIf { it.isNotBlank() }?.let { "Supplier: ${it.trim()}" }
                transaction.set(transaksiRef, transaksiBahanBakuPayload(
                    nominal = jumlah * hargaBeli,
                    deskripsi = "Restock bahan baku: $namaKain$warnaText",
                    referensi = "restock_kain:$id:${riwayatRef.id}",
                    catatan = listOfNotNull(supplierText, catatan?.trim()?.takeIf { it.isNotBlank() }).joinToString(" - ").ifBlank { null },
                    dibuatOlehUid = dibuatOlehUid,
                    dibuatOlehNama = dibuatOlehNama
                ))
            }
        }.await()
    }

    private suspend fun syncCuttingResultToStokPotonganHijab(batch: BatchProduksi) {
        val modelHijabId = batch.model_hijab_id ?: batch.model_id
        val jumlahMasuk = (batch.pcs_saat_ini ?: batch.total_pcs).coerceAtLeast(0)
        if (modelHijabId.isBlank() || jumlahMasuk <= 0) {
            throw IllegalStateException("PCS batch hijab tidak valid")
        }

        val candidates = firestore.collection("stok_potongan")
            .whereEqualTo("model_hijab_id", modelHijabId)
            .get()
            .await()
        val existing = candidates.documents.firstOrNull { doc ->
            (doc.getString("nama_warna") ?: "") == (batch.nama_warna ?: "")
        }
        val warnaKey = batch.warna_id
            ?: batch.nama_warna?.lowercase()?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_')
            ?: "tanpa_warna"
        val stokRef = existing?.reference
            ?: firestore.collection("stok_potongan").document("${modelHijabId}__${warnaKey}")

        firestore.runTransaction { transaction ->
            val latest = transaction.get(firestore.collection("batch_produksi").document(batch.id)).toBatchProduksi()
                ?: throw IllegalStateException("Batch tidak ditemukan")
            if (latest.status != "CUTTING_DONE") throw IllegalStateException("Hanya cutting selesai yang bisa disinkronkan")
            if (latest.jenis_produk != "hijab") throw IllegalStateException("Batch ini bukan batch hijab")
            if (latest.dari_potongan || latest.stok_potongan_synced) return@runTransaction

            val stokSnap = transaction.get(stokRef)
            val stok = stokSnap.toObject(StokPotongan::class.java)
            val stokSebelum = stok?.stok_tersedia ?: 0
            val lot = fallbackSumberCuttingHijab(latest, jumlahMasuk)
            val sumberCutting = if (stok == null) {
                listOf(sumberCuttingMap(lot))
            } else {
                val existingLots = stok.sumber_cutting
                val last = existingLots.lastOrNull()
                val merged = if (last?.batch_id == lot.batch_id) {
                    existingLots.dropLast(1) + last.copy(jumlah_pcs = (last.jumlah_pcs ?: 0) + jumlahMasuk)
                } else {
                    existingLots + lot
                }
                merged.map(::sumberCuttingMap)
            }
            val stockData = mutableMapOf<String, Any?>(
                "jenis_produk" to "hijab",
                "model_id" to latest.model_id,
                "model_hijab_id" to modelHijabId,
                "nama_model" to latest.nama_model,
                "stok_tersedia" to stokSebelum + jumlahMasuk,
                "total_masuk" to (stok?.total_masuk ?: 0) + jumlahMasuk,
                "total_terpakai" to (stok?.total_terpakai ?: 0),
                "sumber_cutting" to sumberCutting,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            latest.warna_id?.let { stockData["warna_id"] = it }
            latest.nama_warna?.let { stockData["nama_warna"] = it }
            latest.kode_hex_warna?.let { stockData["kode_hex_warna"] = it }
            if (stokSnap.exists()) transaction.update(stokRef, stockData)
            else transaction.set(stokRef, stockData)
            transaction.update(firestore.collection("batch_produksi").document(latest.id), mapOf(
                "stok_potongan_synced" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    suspend fun kurangiStokKainManual(
        id: String,
        jumlah: Double,
        catatan: String?
    ): Result<Unit> = runCatching {
        if (jumlah <= 0.0) throw IllegalArgumentException("Jumlah pengurangan harus lebih dari 0")
        val ref = firestore.collection("stok_kain").document(id)
        val riwayatRef = ref.collection("riwayat").document()
        firestore.runTransaction { transaction ->
            val snap = transaction.get(ref)
            if (!snap.exists()) throw IllegalArgumentException("Kain tidak ditemukan")
            val stokSebelum = snap.getDouble("stok_tersedia") ?: 0.0
            if (stokSebelum < jumlah) throw IllegalArgumentException("Stok kain tidak mencukupi")
            val stokSesudah = stokSebelum - jumlah
            transaction.update(ref, mapOf(
                "stok_tersedia" to stokSesudah,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            val riwayat = mutableMapOf<String, Any>(
                "tipe" to "kurangi_manual",
                "jumlah" to jumlah,
                "stok_sebelum" to stokSebelum,
                "stok_sesudah" to stokSesudah,
                "timestamp" to FieldValue.serverTimestamp()
            )
            if (!catatan.isNullOrBlank()) riwayat["catatan"] = catatan.trim()
            transaction.set(riwayatRef, riwayat)
        }.await()
    }

    suspend fun listRiwayatStokKain(kainId: String): Result<List<RiwayatStokKain>> = runCatching {
        val snapshot = LiveCache.get(
            firestore.collection("stok_kain").document(kainId).collection("riwayat")
        )
        snapshot.documents.map { doc ->
            RiwayatStokKain(
                id = doc.id,
                tipe = doc.getString("tipe") ?: "",
                jumlah = doc.getDouble("jumlah") ?: 0.0,
                stok_sebelum = doc.getDouble("stok_sebelum") ?: 0.0,
                stok_sesudah = doc.getDouble("stok_sesudah") ?: 0.0,
                catatan = doc.getString("catatan"),
                supplier = doc.getString("supplier"),
                tanggal_beli = doc.getString("tanggal_beli"),
                harga_per_unit = doc.getDouble("harga_per_unit"),
                timestamp = doc.getTimestamp("timestamp")
            )
        }.sortedByDescending { it.timestamp?.seconds ?: 0L }.take(50)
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
                val latestBatch = latestSnap.toBatchProduksi()
                    ?: throw IllegalStateException("Batch tidak ditemukan")
                if (latestBatch.status == statusBaru) {
                    return@runTransaction
                }
                if (latestBatch.status != statusDari) {
                    throw IllegalStateException("Status batch sudah berubah, tarik refresh dulu")
                }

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

                val attribusi = resolveRejectAttribusi(latestBatch, statusDari)

                val riwayatRef = ref.collection("riwayat_proses").document("status_$statusBaru")
                val riwayatMap = mutableMapOf<String, Any?>(
                    "tipe"              to "status_update",
                    "status_dari"       to statusDari,
                    "status_ke"         to statusBaru,
                    "updated_by_uid"    to uid,
                    "updated_by_nama"   to nama,
                    "pcs_berhasil"      to safePcsBerhasil,
                    "pcs_reject"        to pcsReject,
                    "detail_ukuran"     to latestBatch.detail_ukuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                    "detail_reject"     to detailRejectUkuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                    "reject_per_ukuran" to detailRejectUkuran.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                    "catatan"           to catatan,
                    "timestamp"         to FieldValue.serverTimestamp()
                )
                attribusi?.let { riwayatMap["reject_attribusi"] = mapOf("divisi" to it.divisi, "uid" to it.uid, "nama" to it.nama) }
                transaction.set(riwayatRef, riwayatMap)

                // Hijab tidak berukuran: satu item reject berisi total pcs.
                val rejectHijab = latestBatch.jenis_produk == "hijab" && pcsReject > 0 &&
                    (statusDari.startsWith("JAHIT") || statusDari.startsWith("STEAM"))
                val daftarReject = if (rejectHijab) listOf(DetailUkuran("", pcsReject)) else detailRejectUkuran
                val bukanHijab = latestBatch.jenis_produk != "hijab" && pcsReject > 0
                if ((rejectHijab || bukanHijab) && daftarReject.isNotEmpty()) {
                    createRejectItemsInTransaction(transaction, latestBatch, statusDari, daftarReject, uid, nama, catatan, attribusi)
                }
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Timber.e(e, "Gagal selesai proses $statusBaru")
            Result.failure(e)
        }
    }

    /**
     * Resolusi attributsi reject: kalau reject datang dari Steam, sebenarnya
     * itu cacat jahit — jadi lempar ke penjahit supaya performanya tercatat
     * di orang yang benar, bukan ke operator Steam.
     */
    private fun resolveRejectAttribusi(batch: BatchProduksi, asalProses: String): RejectAttribusi? {
        val fromSteam = asalProses == "STEAM_IN_PROGRESS" || asalProses == "STEAM_DONE"
        if (fromSteam && batch.penugasan?.jahit != null) {
            return RejectAttribusi(
                divisi = "Jahit",
                uid = batch.penugasan.jahit.uid,
                nama = batch.penugasan.jahit.nama
            )
        }
        return null
    }

    /**
     * Buat dokumen reject_items di dalam transaksi aktif, satu per ukuran.
     * Dipakai setiap kali ada detail_reject > 0 di event setoran.
     */
    private fun createRejectItemsInTransaction(
        transaction: com.google.firebase.firestore.Transaction?,
        batch: BatchProduksi,
        asalProses: String,
        detailReject: List<DetailUkuran>,
        uid: String,
        nama: String,
        catatan: String?,
        attribusi: RejectAttribusi?
    ) {
        for (item in detailReject) {
            if (item.jumlah_pcs <= 0) continue
            val ref = firestore.collection("reject_items").document()
            val data = mutableMapOf<String, Any?>(
                "batch_id" to batch.id,
                "model_id" to batch.model_id,
                "nama_model" to batch.nama_model,
                "ukuran" to canonicalUkuran(item.ukuran),
                "jumlah" to item.jumlah_pcs,
                "jumlah_diperbaiki" to 0,
                "jumlah_gagal" to 0,
                "status" to "pending",
                "asal_proses" to asalProses,
                "dicatat_oleh_uid" to uid,
                "dicatat_oleh_nama" to nama
            )
            batch.nama_warna?.let { data["nama_warna"] = it }
            batch.kode_hex_warna?.let { data["kode_hex_warna"] = it }
            if (batch.jenis_produk == "hijab") {
                val modelHijabId = batch.model_hijab_id ?: batch.model_id
                val warnaKey = batch.warna_id
                    ?: batch.nama_warna?.lowercase()?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_')
                    ?: "tanpa_warna"
                data["jenis_produk"] = "hijab"
                data["model_hijab_id"] = modelHijabId
                data["stok_hijab_id"] = batch.stok_hijab_id ?: "${modelHijabId}__${warnaKey}"
                batch.warna_id?.let { data["warna_id"] = it }
            }
            catatan?.trim()?.let { if (it.isNotEmpty()) data["catatan"] = it }
            attribusi?.let { data["attribusi_penyebab"] = mapOf("divisi" to it.divisi, "uid" to it.uid, "nama" to it.nama) }
            data["createdAt"] = FieldValue.serverTimestamp()
            data["updatedAt"] = FieldValue.serverTimestamp()
            if (transaction != null) {
                transaction.set(ref, data)
            } else {
                ref.set(data)
            }
        }
    }

    /**
     * Setor jahit PARSIAL: buat batch child dengan status JAHIT_DONE untuk pcs berhasil,
     * sisanya tetap di batch utama (masih JAHIT_IN_PROGRESS). Reject dicatat di reject_items.
     */
    suspend fun submitJahitPartial(
        batchId: String,
        uid: String,
        nama: String,
        detailBerhasil: List<DetailUkuran>,
        detailReject: List<DetailUkuran>,
        catatan: String?
    ): Result<String?> = runCatching {
        val ref = firestore.collection("batch_produksi").document(batchId)
        val childRef = firestore.collection("batch_produksi").document()
        val sourceRiwayatRef = ref.collection("riwayat_proses").document()
        val childRiwayatRef = childRef.collection("riwayat_proses").document()
        var createdChildId: String? = null
        val induk = ref.get().await().toBatchProduksi()
            ?: throw IllegalStateException("Batch tidak ditemukan")
        // Pecahan setoran masih barang yang sama, jadi ID-nya sama dengan induk.
        val kodeAnak = induk.kode()

        firestore.runTransaction { transaction ->
            val snap = transaction.get(ref)
            val batch = snap.toBatchProduksi()
                ?: throw IllegalStateException("Batch tidak ditemukan")
            if (batch.status != "JAHIT_IN_PROGRESS") {
                throw IllegalStateException("Setor parsial hanya bisa dari status Sedang Jahit")
            }

            val berhasilBySize = detailBerhasil.associate { it.ukuran to it.jumlah_pcs }
            val rejectBySize = detailReject.associate { it.ukuran to it.jumlah_pcs }
            val remainingDetail = batch.detail_ukuran
                .map { du ->
                    DetailUkuran(
                        ukuran = du.ukuran,
                        jumlah_pcs = du.jumlah_pcs - (berhasilBySize[du.ukuran] ?: 0) - (rejectBySize[du.ukuran] ?: 0)
                    )
                }
                .filter { it.jumlah_pcs > 0 }
            val childDetail = batch.detail_ukuran
                .map { du -> DetailUkuran(du.ukuran, berhasilBySize[du.ukuran] ?: 0) }
                .filter { it.jumlah_pcs > 0 }

            val totalBerhasil = childDetail.sumOf { it.jumlah_pcs }
            val totalReject = detailReject.sumOf { it.jumlah_pcs }
            val totalRemaining = remainingDetail.sumOf { it.jumlah_pcs }

            if (totalBerhasil <= 0 && totalReject <= 0) {
                throw IllegalArgumentException("Isi minimal 1 pcs berhasil atau reject")
            }
            if (totalRemaining <= 0) {
                throw IllegalStateException("Gunakan Selesaikan Jahit untuk setoran terakhir")
            }
            for (du in batch.detail_ukuran) {
                val used = (berhasilBySize[du.ukuran] ?: 0) + (rejectBySize[du.ukuran] ?: 0)
                if (used < 0 || used > du.jumlah_pcs) {
                    throw IllegalArgumentException("Jumlah ukuran ${du.ukuran} melebihi sisa pekerjaan")
                }
            }

            transaction.update(ref, mapOf(
                "kode_batch" to batch.kode(),
                "detail_ukuran" to remainingDetail.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "pcs_saat_ini" to totalRemaining,
                "updatedAt" to FieldValue.serverTimestamp()
            ))

            transaction.set(sourceRiwayatRef, mapOf(
                "tipe" to "setor_proses",
                "status_dari" to batch.status,
                "status_ke" to batch.status,
                "updated_by_uid" to uid,
                "updated_by_nama" to nama,
                "pcs_berhasil" to totalBerhasil,
                "pcs_reject" to totalReject,
                "detail_reject" to detailReject.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "catatan" to "Setor parsial $totalBerhasil pcs" + (if (totalReject > 0) ", $totalReject reject" else ""),
                "timestamp" to FieldValue.serverTimestamp()
            ))

            if (totalReject > 0 && batch.jenis_produk != "hijab") {
                createRejectItemsInTransaction(transaction, batch, batch.status, detailReject, uid, nama, catatan, null)
            }

            if (totalBerhasil > 0) {
                val childData = mutableMapOf<String, Any?>(
                    "kode_batch" to kodeAnak,
                    "model_id" to batch.model_id,
                    "nama_model" to batch.nama_model,
                    "detail_ukuran" to childDetail.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                    "total_pcs" to totalBerhasil,
                    "pcs_saat_ini" to totalBerhasil,
                    "status" to "JAHIT_DONE",
                    "kain_digunakan" to batch.kain_digunakan.map { kain ->
                        mapOf(
                            "kain_id" to kain.kain_id,
                            "nama_kain" to kain.nama_kain,
                            "satuan" to kain.satuan,
                            "jumlah_dipakai" to kain.jumlah_dipakai
                        )
                    },
                    "dari_potongan" to batch.dari_potongan,
                    "stok_potongan_synced" to batch.stok_potongan_synced,
                    "sumber_batch_id" to batch.id,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.nama_warna?.let { childData["nama_warna"] = it }
                batch.kode_hex_warna?.let { childData["kode_hex_warna"] = it }
                batch.kode_hex_list?.let { childData["kode_hex_list"] = it }
                batch.dibuat_oleh.takeIf { it.isNotEmpty() }?.let { childData["dibuat_oleh"] = it }
                batch.catatan_admin?.let { childData["catatan_admin"] = it }
                batch.penugasan?.let { p ->
                    val penMap = mutableMapOf<String, Any?>()
                    p.cutting?.let { penMap["cutting"] = mapOf("uid" to it.uid, "nama" to it.nama) }
                    p.jahit?.let { penMap["jahit"] = mapOf("uid" to it.uid, "nama" to it.nama) }
                    penMap["jahit"] = mapOf("uid" to uid, "nama" to nama)
                    childData["penugasan"] = penMap
                }
                childDetail.flatMap { du ->
                    val sisa = batch.detail_ukuran.find { it.ukuran == du.ukuran }?.jumlah_pcs ?: 0
                    potongLot(batch.sumber_cutting, du.ukuran, du.jumlah_pcs, sisa)
                }.let {
                    if (it.isNotEmpty()) childData["sumber_cutting"] = it.map { sc ->
                        val m = mutableMapOf<String, Any?>(
                            "batch_id" to sc.batch_id,
                            "nama_model" to sc.nama_model
                        )
                        sc.nama_warna?.let { w -> m["nama_warna"] = w }
                        sc.ukuran?.let { u -> m["ukuran"] = u }
                        sc.jumlah_pcs?.let { j -> m["jumlah_pcs"] = j }
                        sc.penugasan?.let { pt ->
                            pt.cutting?.let { c -> m["penugasan"] = mapOf("cutting" to mapOf("uid" to c.uid, "nama" to c.nama)) }
                        }
                        m
                    }
                }
                transaction.set(childRef, childData)
                transaction.set(childRiwayatRef, mapOf(
                    "tipe" to "status_update",
                    "status_dari" to "JAHIT_IN_PROGRESS",
                    "status_ke" to "JAHIT_DONE",
                    "updated_by_uid" to uid,
                    "updated_by_nama" to nama,
                    "pcs_berhasil" to totalBerhasil,
                    "pcs_reject" to 0,
                    "detail_ukuran" to childDetail.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                    "catatan" to "Hasil setor parsial dari batch ${batch.nama_model}",
                    "timestamp" to FieldValue.serverTimestamp()
                ))
                createdChildId = childRef.id
            }
        }.await()
        createdChildId
    }

    /**
     * Setor jahit FINAL: pindahkan batch utama ke JAHIT_DONE dengan pcs hasil aktual.
     * Sisa = pcs_saat_ini dari batch. Reject dicatat di reject_items.
     */
    suspend fun submitJahitFinal(
        batchId: String,
        uid: String,
        nama: String,
        detailBerhasil: List<DetailUkuran>,
        detailReject: List<DetailUkuran>,
        catatan: String?,
        pcsBerhasil: Int? = null,
        pcsReject: Int? = null
    ): Result<Unit> = runCatching {
        val ref = firestore.collection("batch_produksi").document(batchId)
        firestore.runTransaction { transaction ->
            val snap = transaction.get(ref)
            val batch = snap.toBatchProduksi()
                ?: throw IllegalStateException("Batch tidak ditemukan")
            if (batch.status == "JAHIT_DONE") {
                return@runTransaction
            }
            if (batch.status != "JAHIT_IN_PROGRESS") {
                throw IllegalStateException("Selesaikan Jahit hanya dari status Sedang Jahit")
            }

            val isHijab = batch.jenis_produk == "hijab"
            val newDetail = if (isHijab) emptyList() else detailBerhasil.filter { it.jumlah_pcs > 0 }
            val totalBerhasil = if (isHijab) {
                (pcsBerhasil ?: batch.pcs_saat_ini ?: batch.total_pcs).coerceAtLeast(0)
            } else newDetail.sumOf { it.jumlah_pcs }
            val totalReject = if (isHijab) (pcsReject ?: 0).coerceAtLeast(0) else detailReject.sumOf { it.jumlah_pcs }
            val pcsLimit = batch.pcs_saat_ini ?: batch.total_pcs
            if (totalBerhasil + totalReject <= 0) {
                throw IllegalArgumentException("Isi minimal 1 pcs berhasil atau reject")
            }
            if (totalBerhasil + totalReject > pcsLimit) {
                throw IllegalArgumentException("Total setoran melebihi sisa batch ($pcsLimit pcs)")
            }

            transaction.update(ref, mapOf(
                "status" to "JAHIT_DONE",
                "pcs_saat_ini" to totalBerhasil,
                "detail_ukuran" to newDetail.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "updatedAt" to FieldValue.serverTimestamp()
            ))

            val riwayatRef = ref.collection("riwayat_proses").document("status_JAHIT_DONE")
            transaction.set(riwayatRef, mapOf(
                "tipe" to "status_update",
                "status_dari" to "JAHIT_IN_PROGRESS",
                "status_ke" to "JAHIT_DONE",
                "updated_by_uid" to uid,
                "updated_by_nama" to nama,
                "pcs_berhasil" to totalBerhasil,
                "pcs_reject" to totalReject,
                "detail_reject" to detailReject.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "catatan" to catatan,
                "timestamp" to FieldValue.serverTimestamp()
            ))

            if (totalReject > 0 && !isHijab) {
                createRejectItemsInTransaction(transaction, batch, "JAHIT_IN_PROGRESS", detailReject, uid, nama, catatan, null)
            }
        }.await()
        Unit
    }

    /**
     * Setor steam: pcs berhasil masuk STEAM_DONE, reject dicatat dengan attributsi ke jahit.
     */
    suspend fun submitSteam(
        batchId: String,
        uid: String,
        nama: String,
        pcsBerhasil: Int,
        detailUkuran: List<DetailUkuran>,
        detailReject: List<DetailUkuran>,
        catatan: String?,
        pcsReject: Int? = null
    ): Result<Unit> = runCatching {
        val ref = firestore.collection("batch_produksi").document(batchId)
        firestore.runTransaction { transaction ->
            val snap = transaction.get(ref)
            val batch = snap.toBatchProduksi()
                ?: throw IllegalStateException("Batch tidak ditemukan")
            if (batch.status == "STEAM_DONE") {
                return@runTransaction
            }
            if (batch.status != "STEAM_IN_PROGRESS") {
                throw IllegalStateException("Selesaikan Steam hanya dari status Sedang Steam")
            }

            val isHijab = batch.jenis_produk == "hijab"
            val totalReject = if (isHijab) (pcsReject ?: 0).coerceAtLeast(0) else detailReject.sumOf { it.jumlah_pcs }
            if (pcsBerhasil < 0) {
                throw IllegalArgumentException("PCS berhasil tidak boleh negatif")
            }
            if (totalReject < 0) {
                throw IllegalArgumentException("Reject tidak boleh negatif")
            }
            if (pcsBerhasil == 0 && totalReject == 0) {
                throw IllegalArgumentException("Isi minimal 1 pcs berhasil atau reject")
            }

            val newDetail = if (isHijab) emptyList() else detailUkuran.filter { it.jumlah_pcs > 0 }
            val pcsLimit = batch.pcs_saat_ini ?: batch.total_pcs
            if (pcsBerhasil + totalReject > pcsLimit) {
                throw IllegalArgumentException("Total setoran melebihi sisa batch ($pcsLimit pcs)")
            }
            val updateMap = mutableMapOf<String, Any>(
                "status" to "STEAM_DONE",
                "pcs_saat_ini" to pcsBerhasil,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newDetail.isNotEmpty()) {
                updateMap["detail_ukuran"] = newDetail.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) }
            }
            transaction.update(ref, updateMap)

            val attribusi = resolveRejectAttribusi(batch, "STEAM_IN_PROGRESS")

            val riwayatRef = ref.collection("riwayat_proses").document("status_STEAM_DONE")
            val riwayatMap = mutableMapOf<String, Any?>(
                "tipe" to "status_update",
                "status_dari" to batch.status,
                "status_ke" to "STEAM_DONE",
                "updated_by_uid" to uid,
                "updated_by_nama" to nama,
                "pcs_berhasil" to pcsBerhasil,
                "pcs_reject" to totalReject,
                "detail_ukuran" to newDetail.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "detail_reject" to detailReject.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "catatan" to catatan,
                "timestamp" to FieldValue.serverTimestamp()
            )
            attribusi?.let { riwayatMap["reject_attribusi"] = mapOf("divisi" to it.divisi, "uid" to it.uid, "nama" to it.nama) }
            transaction.set(riwayatRef, riwayatMap)

            if (totalReject > 0 && !isHijab) {
                createRejectItemsInTransaction(transaction, batch, "STEAM_IN_PROGRESS", detailReject, uid, nama, catatan, attribusi)
            }
        }.await()
        Unit
    }

    /**
     * Selesaikan batch dari STEAM_DONE / STEAM_IN_PROGRESS ke COMPLETED,
     * dan tambah stok_barang_jadi dengan sumber_produksi untuk FIFO nanti.
     */
    suspend fun completeSteamBatch(
        batchId: String,
        uid: String,
        nama: String,
        detailBerhasil: List<DetailUkuran>,
        catatan: String?,
        pcsBerhasil: Int? = null
    ): Result<Unit> = runCatching {
        val ref = firestore.collection("batch_produksi").document(batchId)
        val snap = ref.get().await()
        val batch = snap.toBatchProduksi()
            ?: throw IllegalStateException("Batch tidak ditemukan")
        if (batch.status != "STEAM_DONE" && batch.status != "STEAM_IN_PROGRESS") {
            throw IllegalStateException("Batch hanya bisa diselesaikan dari status Steam")
        }

        val totalBerhasil = if (batch.jenis_produk == "hijab") {
            (pcsBerhasil ?: batch.pcs_saat_ini ?: batch.jumlah_target ?: batch.total_pcs).coerceAtLeast(0)
        } else {
            detailBerhasil.sumOf { it.jumlah_pcs }
        }
        if (totalBerhasil <= 0) {
            throw IllegalArgumentException("PCS berhasil harus lebih dari 0 untuk menyelesaikan batch")
        }

        if (batch.jenis_produk == "hijab") {
            completeSteamHijabBatch(batch, uid, nama, totalBerhasil, catatan)
            return@runCatching Unit
        }

        fun warnaKey(namaWarna: String): String =
            namaWarna.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

        fun barangJadiId(modelId: String, ukuran: String, namaWarna: String?): String {
            if (namaWarna.isNullOrEmpty()) return "${modelId}__${ukuran}"
            return "${modelId}__${ukuran}__${warnaKey(namaWarna)}"
        }

        val detailNonEmpty = normalizeDetailUkuran(detailBerhasil).filter { it.jumlah_pcs > 0 }

        // Pre-resolve stok_barang_jadi refs di luar transaction (reads harus sebelum writes)
        data class StokJadiRef(val ukuran: String, val ref: com.google.firebase.firestore.DocumentReference, val jumlah: Int)
        val stokRefs = detailNonEmpty.map { item ->
            val existing = firestore.collection("stok_barang_jadi")
                .whereEqualTo("model_id", batch.model_id)
                .whereIn("ukuran", ukuranAliases(item.ukuran))
                .let { q -> if (batch.nama_warna != null) q.whereEqualTo("nama_warna", batch.nama_warna) else q }
                .get().await()
            val refJadi = if (existing.isEmpty) {
                firestore.collection("stok_barang_jadi").document(
                    barangJadiId(batch.model_id, item.ukuran, batch.nama_warna)
                )
            } else existing.documents[0].reference
            StokJadiRef(item.ukuran, refJadi, item.jumlah_pcs)
        }

        firestore.runTransaction { transaction ->
            val latest = transaction.get(ref)
            val current = latest.toBatchProduksi()
            if (current == null) {
                throw IllegalStateException("Batch tidak ditemukan")
            }
            if (current.status == "COMPLETED") {
                return@runTransaction
            }
            if (current.status != "STEAM_DONE" && current.status != "STEAM_IN_PROGRESS") {
                throw IllegalStateException("Status batch sudah berubah, tarik refresh dulu")
            }

            for (entry in stokRefs) {
                val stokSnap = transaction.get(entry.ref)
                val stokSebelum = if (stokSnap.exists()) (stokSnap.getLong("stok_tersedia") ?: 0L).toInt() else 0
                val totalMasukLama = if (stokSnap.exists()) (stokSnap.getLong("total_masuk") ?: 0L).toInt() else 0
                val stokSesudah = stokSebelum + entry.jumlah
                val sisa = current.detail_ukuran.find { it.ukuran == entry.ukuran }?.jumlah_pcs ?: entry.jumlah
                val sumberLot = lotProduksi(current, entry.ukuran, entry.jumlah, sisa).map { lot ->
                    buildMap<String, Any> {
                        put("batch_id", lot.batch_id)
                        put("jumlah_pcs", lot.jumlah_pcs)
                        val petugas = listOf(
                            "cutting" to lot.penugasan?.cutting,
                            "jahit" to lot.penugasan?.jahit,
                            "steam" to lot.penugasan?.steam
                        ).mapNotNull { (tahap, w) -> w?.let { tahap to mapOf("uid" to it.uid, "nama" to it.nama) } }.toMap()
                        if (petugas.isNotEmpty()) put("penugasan", petugas)
                    }
                }

                if (!stokSnap.exists()) {
                    val newData = mutableMapOf<String, Any>(
                        "model_id" to current.model_id,
                        "nama_model" to current.nama_model,
                        "ukuran" to entry.ukuran,
                        "stok_tersedia" to stokSesudah,
                        "total_masuk" to entry.jumlah,
                        "total_keluar" to 0,
                        "sumber_produksi" to sumberLot,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    current.nama_warna?.let { newData["nama_warna"] = it }
                    current.kode_hex_warna?.let { newData["kode_hex_warna"] = it }
                    transaction.set(entry.ref, newData)
                } else {
                    val updateMap = mutableMapOf<String, Any>(
                        "stok_tersedia" to stokSesudah,
                        "total_masuk" to totalMasukLama + entry.jumlah,
                        "sumber_produksi" to (
                            @Suppress("UNCHECKED_CAST")
                            (stokSnap.get("sumber_produksi") as? List<Map<String, Any>>) ?: emptyList()
                        ) + sumberLot,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    transaction.update(entry.ref, updateMap)
                }

                // Riwayat barang jadi
                val riRef = firestore.collection("riwayat_barang_jadi").document()
                val riData = mutableMapOf<String, Any?>(
                    "model_id" to current.model_id,
                    "nama_model" to current.nama_model,
                    "nama_warna" to current.nama_warna,
                    "kode_hex_warna" to current.kode_hex_warna,
                    "ukuran" to entry.ukuran,
                    "tipe" to "masuk_produksi",
                    "jumlah" to entry.jumlah,
                    "stok_sebelum" to stokSebelum,
                    "stok_sesudah" to stokSesudah,
                    "catatan" to (catatan ?: "Batch produksi selesai"),
                    "batch_id" to current.id,
                    "dicatat_oleh_uid" to uid,
                    "dicatat_oleh_nama" to nama,
                    "timestamp" to FieldValue.serverTimestamp()
                )
                transaction.set(riRef, riData)
            }

            transaction.update(ref, mapOf(
                "status" to "COMPLETED",
                "detail_ukuran" to detailNonEmpty.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "pcs_saat_ini" to totalBerhasil,
                "updatedAt" to FieldValue.serverTimestamp()
            ))

            val riwayatRef = ref.collection("riwayat_proses").document("status_COMPLETED")
            transaction.set(riwayatRef, mapOf(
                "tipe" to "status_update",
                "status_dari" to current.status,
                "status_ke" to "COMPLETED",
                "updated_by_uid" to uid,
                "updated_by_nama" to nama,
                "pcs_berhasil" to totalBerhasil,
                "pcs_reject" to 0,
                "detail_ukuran" to detailNonEmpty.map { mapOf("ukuran" to it.ukuran, "jumlah_pcs" to it.jumlah_pcs) },
                "catatan" to catatan,
                "timestamp" to FieldValue.serverTimestamp()
            ))
        }.await()
        Unit
    }

    private suspend fun completeSteamHijabBatch(
        batch: BatchProduksi,
        uid: String,
        nama: String,
        jumlahMasuk: Int,
        catatan: String?
    ) {
        val modelHijabId = batch.model_hijab_id ?: batch.model_id
        if (modelHijabId.isBlank()) throw IllegalStateException("Batch hijab tidak memiliki model hijab")

        val warnaKey = batch.warna_id
            ?: batch.nama_warna?.lowercase()?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_')
            ?: "tanpa_warna"
        val stokId = batch.stok_hijab_id ?: "${modelHijabId}__${warnaKey}"
        val batchRef = firestore.collection("batch_produksi").document(batch.id)
        val stokRef = firestore.collection("stok_hijab").document(stokId)
        val modelRef = firestore.collection("model_hijab").document(modelHijabId)
        val riwayatBatchRef = batchRef.collection("riwayat_proses").document("status_COMPLETED")
        val riwayatStokRef = stokRef.collection("riwayat").document()

        firestore.runTransaction { transaction ->
            val latest = transaction.get(batchRef).toBatchProduksi()
                ?: throw IllegalStateException("Batch tidak ditemukan")
            if (latest.status == "COMPLETED") return@runTransaction
            if (latest.status != "STEAM_DONE" && latest.status != "STEAM_IN_PROGRESS") {
                throw IllegalStateException("Status batch sudah berubah, tarik refresh dulu")
            }

            val stokSnap = transaction.get(stokRef)
            val modelSnap = transaction.get(modelRef)
            val stok = stokSnap.toObject(StokHijab::class.java)
            val stokSebelum = stok?.stok_tersedia ?: 0
            val totalMasukLama = stok?.total_masuk ?: 0
            val totalKeluarLama = stok?.total_keluar ?: 0
            val hargaProduksi = latest.harga_produksi_per_pcs
                ?: modelSnap.getDouble("harga_produksi")
            val stockData = mutableMapOf<String, Any?>(
                "model_hijab_id" to modelHijabId,
                "nama_hijab" to latest.nama_model,
                "satuan" to "pcs",
                "stok_tersedia" to stokSebelum + jumlahMasuk,
                "total_masuk" to totalMasukLama + jumlahMasuk,
                "total_keluar" to totalKeluarLama,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            latest.warna_id?.let { stockData["warna_id"] = it }
            latest.nama_warna?.let { stockData["nama_warna"] = it }
            latest.kode_hex_warna?.let { stockData["kode_hex_warna"] = it }
            hargaProduksi?.takeIf { it > 0.0 }?.let { stockData["harga_per_unit"] = it }

            if (stokSnap.exists()) transaction.update(stokRef, stockData)
            else transaction.set(stokRef, stockData)

            transaction.update(batchRef, mapOf(
                "status" to "COMPLETED",
                "pcs_saat_ini" to jumlahMasuk,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            transaction.set(riwayatBatchRef, mapOf(
                "tipe" to "status_update",
                "status_dari" to latest.status,
                "status_ke" to "COMPLETED",
                "updated_by_uid" to uid,
                "updated_by_nama" to nama,
                "pcs_berhasil" to jumlahMasuk,
                "pcs_reject" to 0,
                "detail_ukuran" to emptyList<Map<String, Any>>(),
                "catatan" to (catatan ?: "Batch produksi hijab selesai"),
                "timestamp" to FieldValue.serverTimestamp()
            ))
            transaction.set(riwayatStokRef, mapOf(
                "tipe" to "hasil_produksi",
                "jumlah" to jumlahMasuk,
                "stok_sebelum" to stokSebelum,
                "stok_sesudah" to stokSebelum + jumlahMasuk,
                "batch_id" to latest.id,
                "catatan" to "Hasil produksi batch hijab ${latest.nama_model}",
                "timestamp" to FieldValue.serverTimestamp()
            ))
        }.await()
    }
}
