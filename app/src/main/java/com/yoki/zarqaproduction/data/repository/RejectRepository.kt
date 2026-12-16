package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.RejectItem
import com.yoki.zarqaproduction.data.model.SumberProduksi
import com.yoki.zarqaproduction.data.model.StokBarangJadi
import com.yoki.zarqaproduction.data.model.canonicalUkuran
import com.yoki.zarqaproduction.data.model.ukuranAliases
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * Satu pintu untuk membaca dan menyelesaikan reject produksi.
 * Resolusi stok dan audit selalu ditulis dalam satu transaksi Firestore.
 */
class RejectRepository {

    private val firestore = Firebase.firestore

    fun listenToPendingRejects(
        onError: (Exception) -> Unit = {},
        onUpdate: (List<RejectItem>) -> Unit
    ): ListenerRegistration {
        return firestore.collection("reject_items")
            .whereEqualTo("status", "pending")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.e(error, "Gagal listener reject")
                    onError(error)
                    return@addSnapshotListener
                }
                val items = snapshot?.documents.orEmpty()
                    .mapNotNull { doc -> doc.toObject(RejectItem::class.java)?.copy(id = doc.id) }
                    .map { item -> item.copy(ukuran = canonicalUkuran(item.ukuran)) }
                    .sortedWith(
                        compareByDescending<RejectItem> { it.createdAt?.seconds ?: it.updatedAt?.seconds ?: 0L }
                            .thenBy { it.nama_model }
                            .thenBy { it.ukuran }
                    )
                onUpdate(items)
            }
    }

    suspend fun getRejectItemsByBatch(batchId: String): Result<List<RejectItem>> = runCatching {
        firestore.collection("reject_items")
            .whereEqualTo("batch_id", batchId)
            .get()
            .await()
            .documents
            .mapNotNull { doc -> doc.toObject(RejectItem::class.java)?.copy(id = doc.id) }
            .map { it.copy(ukuran = canonicalUkuran(it.ukuran)) }
            .sortedBy { it.ukuran }
    }

    /**
     * `diperbaiki` menjadi stok barang jadi dan `tidak_bisa_diperbaiki`
     * menjadi scrap. Keduanya menyimpan audit di subkoleksi resolusi.
     */
    suspend fun resolveRejectItem(
        rejectItemId: String,
        aksi: String,
        jumlah: Int,
        uid: String,
        nama: String,
        catatan: String? = null,
        batchIdFallback: String? = null
    ): Result<Unit> = runCatching {
        require(aksi == "diperbaiki" || aksi == "tidak_bisa_diperbaiki") {
            "Aksi resolusi reject tidak valid"
        }
        require(jumlah > 0) { "Jumlah harus lebih dari 0" }

        val rejectRef = firestore.collection("reject_items").document(rejectItemId)
        val resolusiRef = rejectRef.collection("riwayat_resolusi").document()

        // Query hanya untuk mencari dokumen stok. Semua dokumen dibaca ulang di transaksi.
        val initialRejectSnap = rejectRef.get().await()
        if (!initialRejectSnap.exists()) throw IllegalStateException("Reject item tidak ditemukan")
        val initialReject = initialRejectSnap.toObject(RejectItem::class.java)
            ?.copy(id = initialRejectSnap.id)
            ?: throw IllegalStateException("Data reject tidak valid")
        val ukuran = canonicalUkuran(initialReject.ukuran)
        val hijab = initialReject.jenis_produk == "hijab"
        val stokHijabRef = if (aksi == "diperbaiki" && hijab) {
            firestore.collection("stok_hijab").document(
                initialReject.stok_hijab_id ?: throw IllegalStateException("Stok hijab reject tidak diketahui")
            )
        } else {
            null
        }
        val stokRef = if (aksi == "diperbaiki" && !hijab) {
            val candidates = firestore.collection("stok_barang_jadi")
                .whereEqualTo("model_id", initialReject.model_id)
                .get()
                .await()
                .documents
            candidates.firstOrNull { doc ->
                val docUkuran = canonicalUkuran(doc.getString("ukuran").orEmpty())
                val sameSize = ukuranAliases(ukuran).any { alias ->
                    alias.equals(doc.getString("ukuran").orEmpty(), ignoreCase = true)
                } || docUkuran == ukuran
                val sameColor = initialReject.nama_warna.isNullOrBlank() ||
                    doc.getString("nama_warna").equals(initialReject.nama_warna, ignoreCase = true)
                sameSize && sameColor
            }?.reference ?: firestore.collection("stok_barang_jadi").document(
                buildStokId(initialReject.model_id, ukuran, initialReject.nama_warna)
            )
        } else {
            null
        }

        firestore.runTransaction { transaction ->
            val rejectSnap = transaction.get(rejectRef)
            if (!rejectSnap.exists()) throw IllegalStateException("Reject item tidak ditemukan")
            val reject = rejectSnap.toObject(RejectItem::class.java)
                ?.copy(id = rejectSnap.id, ukuran = canonicalUkuran(rejectSnap.getString("ukuran").orEmpty()))
                ?: throw IllegalStateException("Data reject tidak valid")

            val sisa = reject.jumlah - reject.jumlah_diperbaiki - reject.jumlah_gagal
            if (sisa <= 0 || jumlah > sisa) {
                throw IllegalArgumentException("Sisa reject yang belum diselesaikan hanya ${sisa.coerceAtLeast(0)} pcs")
            }

            val resolvedBatchId = reject.batch_id.ifBlank { batchIdFallback.orEmpty() }
            val sourceBatch = if (resolvedBatchId.isBlank()) {
                null
            } else {
                val batchSnap = transaction.get(firestore.collection("batch_produksi").document(resolvedBatchId))
                batchSnap.toObject(BatchProduksi::class.java)?.copy(id = batchSnap.id)
            }
            val fixed = aksi == "diperbaiki"
            val jumlahDiperbaiki = reject.jumlah_diperbaiki + if (fixed) jumlah else 0
            val jumlahGagal = reject.jumlah_gagal + if (fixed) 0 else jumlah

            val rejectUpdate = mutableMapOf<String, Any>(
                "jumlah_diperbaiki" to jumlahDiperbaiki,
                "jumlah_gagal" to jumlahGagal,
                "status" to if (reject.jumlah - jumlahDiperbaiki - jumlahGagal <= 0) "selesai" else "pending",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (reject.batch_id.isBlank() && !batchIdFallback.isNullOrBlank()) {
                rejectUpdate["batch_id"] = batchIdFallback
            }
            // Semua baca harus sebelum tulis.
            val hijabSnap = stokHijabRef?.let { transaction.get(it) }
            val jadiSnap = stokRef?.let { transaction.get(it) }

            transaction.update(rejectRef, rejectUpdate)

            val resolusiData = mutableMapOf<String, Any>(
                "aksi" to aksi,
                "jumlah" to jumlah,
                "dicatat_oleh_uid" to uid,
                "dicatat_oleh_nama" to nama,
                "timestamp" to FieldValue.serverTimestamp()
            )
            if (!catatan.isNullOrBlank()) resolusiData["catatan"] = catatan.trim()
            transaction.set(resolusiRef, resolusiData)

            // Hijab yang diperbaiki kembali ke Stok Hijab, bukan barang jadi.
            if (fixed && stokHijabRef != null && hijabSnap != null) {
                val sebelum = number(hijabSnap.get("stok_tersedia"))
                val data = mutableMapOf<String, Any?>(
                    "model_hijab_id" to reject.model_hijab_id,
                    "nama_hijab" to reject.nama_model,
                    "satuan" to "pcs",
                    "stok_tersedia" to sebelum + jumlah,
                    "total_masuk" to number(hijabSnap.get("total_masuk")) + jumlah,
                    "total_keluar" to number(hijabSnap.get("total_keluar")),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                reject.warna_id?.let { data["warna_id"] = it }
                reject.nama_warna?.let { data["nama_warna"] = it }
                reject.kode_hex_warna?.let { data["kode_hex_warna"] = it }
                if (hijabSnap.exists()) transaction.update(stokHijabRef, data) else transaction.set(stokHijabRef, data)
                transaction.set(stokHijabRef.collection("riwayat").document(), mapOf(
                    "tipe" to "reject_diperbaiki",
                    "jumlah" to jumlah,
                    "stok_sebelum" to sebelum,
                    "stok_sesudah" to sebelum + jumlah,
                    "batch_id" to resolvedBatchId,
                    "catatan" to (catatan?.trim()?.takeIf { it.isNotBlank() } ?: "Reject hijab diperbaiki"),
                    "timestamp" to FieldValue.serverTimestamp()
                ))
                return@runTransaction
            }

            if (!fixed || stokRef == null) return@runTransaction

            val stokSnap = jadiSnap ?: return@runTransaction
            val stok = if (stokSnap.exists()) {
                stokSnap.toObject(StokBarangJadi::class.java) ?: StokBarangJadi()
            } else {
                StokBarangJadi()
            }
            val stokSebelum = number(stokSnap.get("stok_tersedia"))
            val stokSesudah = stokSebelum + jumlah
            val lot = SumberProduksi(
                batch_id = resolvedBatchId,
                jumlah_pcs = jumlah,
                penugasan = sourceBatch?.penugasan
            )
            val sumberBaru = appendLot(stok.sumber_produksi, lot)

            if (!stokSnap.exists()) {
                val data = mutableMapOf<String, Any>(
                    "model_id" to reject.model_id,
                    "nama_model" to reject.nama_model,
                    "ukuran" to ukuran,
                    "stok_tersedia" to jumlah,
                    "total_masuk" to jumlah,
                    "total_keluar" to 0,
                    "sumber_produksi" to sumberBaru,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                reject.nama_warna?.let { data["nama_warna"] = it }
                reject.kode_hex_warna?.let { data["kode_hex_warna"] = it }
                transaction.set(stokRef, data)
            } else {
                transaction.update(stokRef, mapOf(
                    "ukuran" to ukuran,
                    "stok_tersedia" to stokSesudah,
                    "total_masuk" to number(stokSnap.get("total_masuk")) + jumlah,
                    "sumber_produksi" to sumberBaru,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }

            val historyRef = firestore.collection("riwayat_barang_jadi").document()
            val history = mutableMapOf<String, Any>(
                "model_id" to reject.model_id,
                "nama_model" to reject.nama_model,
                "ukuran" to ukuran,
                "tipe" to "reject_diperbaiki",
                "jumlah" to jumlah,
                "stok_sebelum" to stokSebelum,
                "stok_sesudah" to stokSesudah,
                "catatan" to (catatan?.trim()?.takeIf { it.isNotBlank() }
                    ?: "Reject diperbaiki dari proses ${reject.asal_proses.substringBefore('_').lowercase()}"),
                "dicatat_oleh_uid" to uid,
                "dicatat_oleh_nama" to nama,
                "timestamp" to FieldValue.serverTimestamp()
            )
            reject.nama_warna?.let { history["nama_warna"] = it }
            reject.kode_hex_warna?.let { history["kode_hex_warna"] = it }
            if (resolvedBatchId.isNotBlank()) history["batch_id"] = resolvedBatchId
            transaction.set(historyRef, history)
        }.await()
    }.onFailure { Timber.e(it, "Gagal menyelesaikan reject $rejectItemId") }

    private fun buildStokId(modelId: String, ukuran: String, namaWarna: String?): String {
        if (namaWarna.isNullOrBlank()) return "${modelId}__${ukuran}"
        val warnaKey = namaWarna.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
        return "${modelId}__${ukuran}__${warnaKey}"
    }

    private fun appendLot(existing: List<SumberProduksi>, lot: SumberProduksi): List<SumberProduksi> {
        if (lot.batch_id.isBlank()) return existing
        val result = existing.toMutableList()
        val last = result.lastOrNull()
        if (last?.batch_id == lot.batch_id &&
            last.penugasan?.cutting?.uid == lot.penugasan?.cutting?.uid &&
            last.penugasan?.jahit?.uid == lot.penugasan?.jahit?.uid &&
            last.penugasan?.steam?.uid == lot.penugasan?.steam?.uid
        ) {
            result[result.lastIndex] = last.copy(jumlah_pcs = last.jumlah_pcs + lot.jumlah_pcs)
        } else {
            result += lot
        }
        return result
    }

    private fun number(value: Any?): Int = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: 0
        else -> 0
    }
}
