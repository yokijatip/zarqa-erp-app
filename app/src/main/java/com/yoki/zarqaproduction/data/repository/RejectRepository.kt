package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.RejectItem
import com.yoki.zarqaproduction.data.model.canonicalUkuran
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * Satu pintu untuk membaca dan menyelesaikan reject produksi.
 * Resolusi dan audit selalu ditulis dalam satu transaksi Firestore.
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
     * `diperbaiki` dihitung selesai dan `tidak_bisa_diperbaiki` menjadi scrap.
     * Stok TIDAK berubah di sini: bertambah saat labelnya di-scan masuk (tab Scan atau web).
     * Keduanya menyimpan audit di subkoleksi resolusi.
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
        }.await()
        Unit
    }.onFailure { Timber.e(it, "Gagal menyelesaikan reject $rejectItemId") }
}
