package com.yoki.zarqaproduction.data.repository

import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.KanalPenjualan
import com.yoki.zarqaproduction.data.model.normalizeChannelKey
import com.yoki.zarqaproduction.data.model.ukuranAliases
import com.yoki.zarqaproduction.data.scan.BarisScan
import com.yoki.zarqaproduction.data.scan.DataKeluar
import com.yoki.zarqaproduction.data.scan.DataMasuk
import com.yoki.zarqaproduction.data.scan.Dok
import com.yoki.zarqaproduction.data.scan.KodeBarang
import com.yoki.zarqaproduction.data.scan.ambilSatuLot
import com.yoki.zarqaproduction.data.scan.angka
import com.yoki.zarqaproduction.data.scan.bulat
import com.yoki.zarqaproduction.data.scan.daftar
import com.yoki.zarqaproduction.data.scan.dok
import com.yoki.zarqaproduction.data.scan.gabungLot
import com.yoki.zarqaproduction.data.scan.hargaiItem
import com.yoki.zarqaproduction.data.scan.itemBaju
import com.yoki.zarqaproduction.data.scan.itemHijab
import com.yoki.zarqaproduction.data.scan.itemSet
import com.yoki.zarqaproduction.data.scan.kurangiPcs
import com.yoki.zarqaproduction.data.scan.selisihStok
import com.yoki.zarqaproduction.data.scan.tambahPcs
import com.yoki.zarqaproduction.data.scan.teks
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Perubahan stok yang ditampilkan ke petugas setelah scan. */
data class Perubahan(val sebelum: Int, val sesudah: Int)

/**
 * Scan barcode barang masuk dan keluar. Satu scan = satu transaksi = 1 pcs.
 * Padanan `src/lib/firebase/scan-barang.ts` di web; bentuk dokumennya harus sama.
 */
class ScanRepository {

    private val db = Firebase.firestore
    private val kodeDikenal = mutableMapOf<String, KodeBarang>()

    /** Kode tidak pernah berubah setelah dicetak, jadi cukup dibaca sekali. */
    suspend fun cariKode(kode: String): KodeBarang {
        kodeDikenal[kode]?.let { return it }
        // Barcode lain bisa berisi "/" yang tidak sah sebagai ID dokumen.
        val snap = if (Regex("[A-Z0-9-]+").matches(kode)) db.collection("kode_barang").document(kode).get().await() else null
        check(snap?.exists() == true) { "Kode tidak dikenal. Pakai label dari menu Label Barcode di web." }
        return KodeBarang.dari(kode, snap!!.data.orEmpty()).also { kodeDikenal[kode] = it }
    }

    private suspend fun baca(koleksi: String, id: String?): Dok? {
        if (id.isNullOrBlank()) return null
        val snap = db.collection(koleksi).document(id).get().await()
        return if (snap.exists()) snap.data.orEmpty() + ("id" to snap.id) else null
    }

    private suspend fun modelBaju(barang: KodeBarang): Dok =
        checkNotNull(baca("model_baju", barang.model_id)) { "Model ${barang.nama_model} sudah dihapus" }

    // ─── MASUK ───────────────────────────────────────────────────────

    suspend fun scanMasuk(barang: KodeBarang, uid: String, nama: String): Pair<DataMasuk, Perubahan> =
        if (barang.hijab) hijabMasuk(barang) else bajuMasuk(barang, uid, nama)

    private suspend fun bajuMasuk(barang: KodeBarang, uid: String, nama: String): Pair<DataMasuk, Perubahan> {
        modelBaju(barang) // Label model yang sudah dihapus tidak boleh membuat stok tanpa model.
        val ref = cariStokBaju(barang) ?: db.collection("stok_barang_jadi").document(idStokBaju(barang))
        val riwayatRef = db.collection("riwayat_barang_jadi").document()
        val identitas = dok(
            "model_id" to barang.model_id, "nama_model" to barang.nama_model,
            "nama_warna" to barang.nama_warna, "kode_hex_warna" to barang.kode_hex_warna
        )
        val stok = db.runTransaction { t ->
            val snap = t.get(ref)
            val sebelum = snap.jumlah("stok_tersedia")
            if (snap.exists()) {
                t.update(ref, dok(
                    "stok_tersedia" to sebelum + 1,
                    "total_masuk" to snap.jumlah("total_masuk") + 1,
                    "nama_warna" to barang.nama_warna,
                    "kode_hex_warna" to barang.kode_hex_warna,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            } else {
                t.set(ref, identitas + mapOf(
                    "ukuran" to barang.ukuran, "stok_tersedia" to 1, "total_masuk" to 1, "total_keluar" to 0,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            t.set(riwayatRef, identitas + mapOf(
                "ukuran" to barang.ukuran, "tipe" to "masuk_scan", "jumlah" to 1,
                "stok_sebelum" to sebelum, "stok_sesudah" to sebelum + 1, "catatan" to "Scan ${barang.id}",
                "dicatat_oleh_uid" to uid, "dicatat_oleh_nama" to nama, "timestamp" to FieldValue.serverTimestamp()
            ))
            Perubahan(sebelum, sebelum + 1)
        }.await()
        return DataMasuk(ref.id, riwayatRef.id) to stok
    }

    private suspend fun hijabMasuk(barang: KodeBarang): Pair<DataMasuk, Perubahan> {
        val ref = db.collection("stok_hijab").document(checkNotNull(barang.stok_hijab_id) { "Stok hijab tidak ditemukan" })
        val riwayatRef = ref.collection("riwayat").document()
        val stok = db.runTransaction { t ->
            val snap = t.get(ref)
            check(snap.exists()) { "Stok hijab tidak ditemukan" }
            val modelId = snap.getString("model_hijab_id")?.takeIf { it.isNotBlank() }
            val model = modelId?.let { t.get(db.collection("model_hijab").document(it)) }
            check(model == null || model.exists()) { "Model hijab tidak ditemukan" }
            val harga = (if (model != null) model.data.orEmpty().angka("harga_produksi") else snap.data.orEmpty().angka("harga_per_unit"))
                ?.takeIf { it > 0 }
            val sebelum = snap.jumlah("stok_tersedia")
            t.update(ref, dok(
                "stok_tersedia" to sebelum + 1,
                "total_masuk" to snap.jumlah("total_masuk") + 1,
                "harga_per_unit" to harga,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            t.set(riwayatRef, dok(
                "tipe" to "restock", "jumlah" to 1, "stok_sebelum" to sebelum, "stok_sesudah" to sebelum + 1,
                "catatan" to "Scan barang masuk", "harga_per_unit" to harga, "timestamp" to FieldValue.serverTimestamp()
            ))
            Perubahan(sebelum, sebelum + 1)
        }.await()
        return DataMasuk(ref.id, riwayatRef.id) to stok
    }

    suspend fun batalMasuk(hijab: Boolean, masuk: DataMasuk, uid: String, nama: String) {
        val stokRef = db.collection(if (hijab) "stok_hijab" else "stok_barang_jadi").document(masuk.stokId)
        val riwayat = if (hijab) stokRef.collection("riwayat") else db.collection("riwayat_barang_jadi")
        // ID tetap: satu scan hanya bisa dibatalkan satu kali.
        val batalRef = riwayat.document("${masuk.riwayatId}_batal")
        db.runTransaction { t ->
            val stok = t.get(stokRef)
            val asal = t.get(riwayat.document(masuk.riwayatId))
            check(!t.get(batalRef).exists()) { "Scan ini sudah dibatalkan" }
            check(stok.exists() && asal.exists()) { "Data stok sudah berubah. Koreksi lewat menu stok di web." }
            val sebelum = stok.jumlah("stok_tersedia")
            check(sebelum >= 1) { "Barang ini sudah keluar, jadi scan masuknya tidak bisa dibatalkan" }
            t.update(stokRef, mapOf(
                "stok_tersedia" to sebelum - 1,
                "total_masuk" to (stok.jumlah("total_masuk") - 1).coerceAtLeast(0),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            t.set(batalRef, asal.data.orEmpty() + mapOf(
                "tipe" to "batal_scan_masuk", "stok_sebelum" to sebelum, "stok_sesudah" to sebelum - 1,
                "catatan" to "Pembatalan scan masuk", "timestamp" to FieldValue.serverTimestamp()
            ) + if (hijab) emptyMap() else mapOf("dicatat_oleh_uid" to uid, "dicatat_oleh_nama" to nama))
            null
        }.await()
    }

    // ─── KELUAR ──────────────────────────────────────────────────────

    /** `pasangan` = baris baju yang baru di-scan dan akan dijadikan set bersama hijab ini. */
    suspend fun scanKeluar(
        barang: KodeBarang, pasangan: BarisScan?, tujuan: String, kanal: List<KanalPenjualan>, uid: String, nama: String
    ): Pair<DataKeluar, Perubahan?> {
        val lama = pasangan?.keluar
        val baju = lama?.barang ?: barang.takeUnless { it.hijab }
        val induk = baju?.let { modelBaju(it) }
        val modelHijab = if (barang.hijab) baca("model_hijab", barang.model_id) else null
        val item = when {
            lama != null -> itemSet(lama.barang, barang, induk!!, modelPenumpang(lama.barang.model_id), modelHijab)
            barang.hijab -> itemHijab(barang, modelHijab)
            else -> itemBaju(barang, induk!!)
        }
        val model = if (item["model_id"] == induk?.get("id")) induk else if (barang.hijab && lama == null) null else baca("model_baju", item.teks("model_id"))
        val sumber = model?.teks("stok_model_id")?.let { if (it == induk?.get("id")) induk else baca("model_baju", it) } ?: model
        val berharga = hargaiItem(item, tujuan, kanal, model, sumber, modelHijab)
        val docId = lama?.docId ?: idCatatanKeluar(tujuan)
        val stok = ubahKeluar(docId, tujuan, baju, lama?.item, berharga, uid, nama)
        return DataKeluar(docId, lama?.barang ?: barang, if (lama != null) barang else null, berharga) to stok
    }

    suspend fun batalKeluar(data: DataKeluar, tujuan: String, uid: String, nama: String) {
        ubahKeluar(data.docId, tujuan, data.barang.takeUnless { it.hijab }, data.item, null, uid, nama)
    }

    private suspend fun modelPenumpang(modelId: String): List<Dok> =
        db.collection("model_baju").whereEqualTo("stok_model_id", modelId).get().await()
            .documents.map { it.data.orEmpty() + ("id" to it.id) }

    /** Semua scan ke satu tujuan pada hari yang sama digabung ke satu catatan, termasuk scan dari web. */
    private fun idCatatanKeluar(tujuan: String): String =
        "scan_${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}_${normalizeChannelKey(tujuan)}"

    /** Ganti `hapus` dengan `tambah` di catatan harian dan sesuaikan stok. */
    private suspend fun ubahKeluar(
        docId: String, tujuan: String, baju: KodeBarang?, hapus: Dok?, tambah: Dok?, uid: String, nama: String
    ): Perubahan? {
        BarangJadiRepository().pastikanBelumTutupBuku()
        fun habis(barang: String): Nothing = error("Stok $barang habis. Scan di Barang Masuk dulu.")

        val (selisihBaju, selisihHijab) = selisihStok(hapus, tambah)
        val stokRef = if (selisihBaju != 0 && baju != null) cariStokBaju(baju) ?: habis(baju.nama) else null
        val keluarRef = db.collection("barang_keluar").document(docId)
        val riwayatRef = db.collection("riwayat_barang_jadi").document()
        val hijabRefs = selisihHijab.filterValues { it != 0 }.map { (id, n) -> db.collection("stok_hijab").document(id) to n }

        return db.runTransaction { t ->
            // Semua baca harus sebelum tulis.
            val keluarSnap = t.get(keluarRef)
            val bajuSnap = stokRef?.let { t.get(it) }
            val hijabSnaps = hijabRefs.map { (ref, _) -> t.get(ref) }

            val keluar = if (keluarSnap.exists()) keluarSnap.data.orEmpty() else null
            var items = keluar?.daftar("items").orEmpty()
            var lot: Dok? = null
            var ringkas: Perubahan? = null
            if (hapus != null) kurangiPcs(items, hapus).let { (sisa, kembali) -> items = sisa; lot = kembali }

            if (stokRef != null && bajuSnap != null && baju != null) {
                if (!bajuSnap.exists()) habis(baju.nama)
                val data = bajuSnap.data.orEmpty()
                val sebelum = data.bulat("stok_tersedia")
                val sesudah = sebelum + selisihBaju
                if (sesudah < 0) habis(baju.nama)
                var antrean = data.daftar("sumber_produksi")
                if (selisihBaju < 0) ambilSatuLot(antrean).let { (diambil, sisa) -> lot = diambil; antrean = sisa }
                else lot?.let { antrean = gabungLot(antrean, it) }
                t.update(stokRef, mapOf(
                    "stok_tersedia" to sesudah,
                    "total_keluar" to (data.bulat("total_keluar") - selisihBaju).coerceAtLeast(0),
                    "sumber_produksi" to antrean,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                if (selisihBaju > 0) {
                    t.set(riwayatRef, dok(
                        "model_id" to data["model_id"], "nama_model" to data["nama_model"],
                        "nama_warna" to data.teks("nama_warna"), "kode_hex_warna" to data.teks("kode_hex_warna"),
                        "ukuran" to baju.ukuran, "tipe" to "batal_keluar", "jumlah" to 1,
                        "stok_sebelum" to sebelum, "stok_sesudah" to sesudah,
                        "catatan" to "Pembatalan scan keluar ke $tujuan",
                        "dicatat_oleh_uid" to uid, "dicatat_oleh_nama" to nama, "timestamp" to FieldValue.serverTimestamp()
                    ))
                }
                ringkas = Perubahan(sebelum, sesudah)
            }

            hijabRefs.forEachIndexed { i, (ref, n) ->
                val snap = hijabSnaps[i]
                check(snap.exists()) { "Stok hijab tidak ditemukan" }
                val sebelum = snap.jumlah("stok_tersedia")
                val sesudah = sebelum + n
                if (sesudah < 0) habis(listOfNotNull(snap.getString("nama_hijab"), snap.getString("nama_warna")).joinToString(" · "))
                t.update(ref, mapOf(
                    "stok_tersedia" to sesudah,
                    "total_keluar" to (snap.jumlah("total_keluar") - n).coerceAtLeast(0),
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                t.set(ref.collection("riwayat").document(), mapOf(
                    "tipe" to if (n < 0) "barang_keluar" else "batal_keluar",
                    "jumlah" to kotlin.math.abs(n), "stok_sebelum" to sebelum, "stok_sesudah" to sesudah,
                    "catatan" to "${if (n < 0) "Scan keluar" else "Pembatalan scan keluar"} · $tujuan",
                    "timestamp" to FieldValue.serverTimestamp()
                ))
                if (ringkas == null) ringkas = Perubahan(sebelum, sesudah)
            }

            if (tambah != null) {
                val berlot = lot?.let { l -> tambah + ("detail_keluar" to tambah.daftar("detail_keluar").map { it + ("sumber" to listOf(l)) }) }
                items = tambahPcs(items, berlot ?: tambah)
            }

            if (items.isEmpty()) t.delete(keluarRef)
            else t.set(keluarRef, catatanHarian(keluar, items, tambah, tujuan, uid))
            ringkas
        }.await()
    }

    private fun catatanHarian(keluar: Dok?, items: List<Dok>, tambah: Dok?, tujuan: String, uid: String): Dok {
        val (pending, terkirim) = items.partition { it["status"] == "pending" }
        val satu = items.singleOrNull()
        val kepala = keluar ?: dok(
            "tujuan" to tujuan, "kanal_penjualan_id" to tambah?.get("kanal_penjualan_id"), "keterangan" to "Scan barcode",
            "dicatat_oleh" to uid, "tanggal_keluar" to FieldValue.serverTimestamp()
        )
        return kepala + mapOf(
            "model_id" to items[0]["model_id"],
            "model_ids" to items.map { it["model_id"] }.distinct(),
            "nama_model" to (satu?.get("nama_model") ?: "${items.size} barang"),
            "nama_warna" to satu?.get("nama_warna"),
            "kode_hex_warna" to satu?.get("kode_hex_warna"),
            "detail_keluar" to terkirim.flatMap { it.daftar("detail_keluar") },
            "items" to items,
            "status" to if (pending.isNotEmpty()) "pending" else "selesai",
            "total_pcs" to terkirim.sumOf { it.bulat("total_pcs") },
            "total_pending_pcs" to pending.sumOf { it.bulat("total_pcs") }
        )
    }

    // ─── STOK BAJU ───────────────────────────────────────────────────

    /** Data lama bisa punya beberapa dokumen beralias ukuran; pakai yang stoknya terbanyak. */
    private suspend fun cariStokBaju(barang: KodeBarang): DocumentReference? {
        var query = db.collection("stok_barang_jadi")
            .whereEqualTo("model_id", barang.model_id)
            .whereIn("ukuran", ukuranAliases(barang.ukuran.orEmpty()))
        barang.nama_warna?.let { query = query.whereEqualTo("nama_warna", it) }
        return query.get().await().documents.maxByOrNull { it.jumlah("stok_tersedia") }?.reference
    }

    private fun idStokBaju(barang: KodeBarang): String =
        listOfNotNull(barang.model_id, normalizeChannelKey(barang.ukuran.orEmpty()), barang.nama_warna?.let(::normalizeChannelKey))
            .joinToString("__")

    private fun DocumentSnapshot.jumlah(field: String): Int = (get(field) as? Number)?.toInt() ?: 0
}
