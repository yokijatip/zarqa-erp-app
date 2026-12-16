package com.yoki.zarqaproduction.data.repository

import java.util.Date
import java.util.Calendar
import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.BarangKeluar
import com.yoki.zarqaproduction.data.model.BarangKeluarItem
import com.yoki.zarqaproduction.data.model.DetailKeluar
import com.yoki.zarqaproduction.data.model.SumberProduksi
import com.yoki.zarqaproduction.data.model.StokBarangJadi
import com.yoki.zarqaproduction.data.model.canonicalUkuran
import com.yoki.zarqaproduction.data.model.resolveStokHijabIdUntukWarna
import com.yoki.zarqaproduction.data.model.stokHijabIdUntukWarna
import kotlinx.coroutines.tasks.await
import timber.log.Timber

class BarangJadiRepository {

    private val firestore = Firebase.firestore

    fun listenToStokBarangJadi(
        onError: (Exception) -> Unit = {},
        onUpdate: (List<StokBarangJadi>) -> Unit
    ): ListenerRegistration {
        return firestore.collection("stok_barang_jadi")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Timber.e(error, "Error listener stok barang jadi")
                    onError(error)
                    return@addSnapshotListener
                }
                val stok = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(StokBarangJadi::class.java)?.copy(id = doc.id)
                } ?: emptyList()
                onUpdate(mergeLegacySizes(stok))
            }
    }

    suspend fun getStokBarangJadi(): Result<List<StokBarangJadi>> = runCatching {
        val snapshot = firestore.collection("stok_barang_jadi").get().await()
        mergeLegacySizes(snapshot.documents.mapNotNull { doc ->
            doc.toObject(StokBarangJadi::class.java)?.copy(id = doc.id)
        })
    }.onFailure { Timber.e(it, "Gagal mengambil stok barang jadi") }

    /** Sama dengan web: hari sampai tanggal tutup buku sudah terkunci. */
    private suspend fun pastikanBelumTutupBuku() {
        val tahun = Calendar.getInstance().get(Calendar.YEAR)
        val terakhir = firestore.collection("tutup_buku_keuangan").whereGreaterThanOrEqualTo("tahun", tahun)
            .get().await().documents
            .mapNotNull { it.getTimestamp("tanggal_tutup")?.toDate() }
            .maxOrNull() ?: return
        val batas = Calendar.getInstance().apply {
            time = terakhir
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
        }
        check(Date().after(batas.time)) { "Pembukuan sampai hari ini sudah ditutup. Barang keluar belum bisa dicatat." }
    }

    /** Catat pengiriman dan konsumsi stok baju/add-on hijab secara atomik. */
    suspend fun catatBarangKeluar(
        barangKeluar: BarangKeluar,
        stokIdPerUkuran: Map<String, String>
    ): Result<Unit> = runCatching {
        val details = barangKeluar.detail_keluar.filter { it.jumlah_pcs > 0 }
        if (barangKeluar.tujuan.isBlank()) throw IllegalArgumentException("Tujuan pengiriman wajib diisi")
        val isHijab = barangKeluar.jenis_produk == "hijab"
        val requestedTotal = if (isHijab) barangKeluar.total_pcs else details.sumOf { it.jumlah_pcs }
        if (requestedTotal <= 0) throw IllegalArgumentException("Jumlah barang keluar belum diisi")
        pastikanBelumTutupBuku()

        // Form Android dapat menampilkan model yang belum memiliki stok. Resolve ID
        // yang tersedia, tetapi biarkan referensi kosong agar kuantitas masuk pending.
        val hydrated = hydrateHijabReferences(barangKeluar)
        val stockRefs = if (isHijab) emptyMap() else details.associateWith { detail ->
            stokIdPerUkuran[canonicalUkuran(detail.ukuran)]
                ?.split("|")
                ?.filter { it.isNotBlank() }
                ?.map { firestore.collection("stok_barang_jadi").document(it) }
                .orEmpty()
        }
        val allStockRefs = stockRefs.values.flatten().distinctBy { it.path }
        val usagePerUnit = collectHijabUsage(hydrated, 1)
        val managedComponentMissing = hydrated.jenis_produk != "hijab" && hydrated.komponen_varian.any {
            it.tipe == "aksesori" && it.kelola_stok && it.jumlah > 0 && it.stok_hijab_id.isNullOrBlank()
        }
        val keluarRef = firestore.collection("barang_keluar").document()

        firestore.runTransaction { transaction ->
            val stockSnapshots = allStockRefs.associateWith { ref -> transaction.get(ref) }
            val hijabSnapshots = usagePerUnit.map { usage ->
                val ref = firestore.collection("stok_hijab").document(usage.id)
                val snapshot = transaction.get(ref)
                usage.id to Triple(ref, snapshot, if (snapshot.exists()) number(snapshot.get("stok_tersedia")) else 0)
            }.toMap()

            val addOnCapacity = if (isHijab) {
                usagePerUnit.minOfOrNull { usage ->
                    val tersedia = hijabSnapshots[usage.id]?.third ?: 0
                    tersedia / usage.jumlah.coerceAtLeast(1)
                } ?: 0
            } else if (managedComponentMissing) {
                0
            } else {
                usagePerUnit.minOfOrNull { usage ->
                    val tersedia = hijabSnapshots[usage.id]?.third ?: 0
                    tersedia / usage.jumlah.coerceAtLeast(1)
                } ?: Int.MAX_VALUE
            }

            var remainingAddOn = addOnCapacity
            val outgoingDetails = mutableListOf<DetailKeluar>()
            val pendingDetails = mutableListOf<DetailKeluar>()
            val stockTakenByRef = linkedMapOf<com.google.firebase.firestore.DocumentReference, Int>()

            if (isHijab) {
                val actual = minOf(requestedTotal, addOnCapacity)
                if (actual > 0) {
                    // Hijab dicatat sebagai item tanpa ukuran; stoknya diproses di bawah.
                }
            } else {
                details.forEach { detail ->
                    val refs = stockRefs[detail].orEmpty()
                    val available = refs.sumOf { ref ->
                        stockSnapshots[ref]?.let { if (it.exists()) number(it.get("stok_tersedia")) else 0 } ?: 0
                    }
                    val actual = minOf(detail.jumlah_pcs, available, remainingAddOn)
                    val pending = detail.jumlah_pcs - actual
                    if (actual > 0) {
                        var left = actual
                        val consumed = mutableListOf<SumberProduksi>()
                        refs.forEach { ref ->
                            if (left <= 0) return@forEach
                            val snapshot = stockSnapshots[ref] ?: return@forEach
                            if (!snapshot.exists()) return@forEach
                            val stok = snapshot.toObject(StokBarangJadi::class.java) ?: StokBarangJadi()
                            val taken = minOf(left, stok.stok_tersedia)
                            if (taken <= 0) return@forEach
                            val (fromLots, _) = consumeSumberProduksi(stok.sumber_produksi, taken)
                            consumed += fromLots
                            stockTakenByRef[ref] = (stockTakenByRef[ref] ?: 0) + taken
                            left -= taken
                        }
                        outgoingDetails += detail.copy(
                            ukuran = canonicalUkuran(detail.ukuran),
                            jumlah_pcs = actual,
                            sumber = consumed
                        )
                        remainingAddOn = (remainingAddOn - actual).coerceAtLeast(0)
                    }
                    if (pending > 0) {
                        pendingDetails += detail.copy(ukuran = canonicalUkuran(detail.ukuran), jumlah_pcs = pending, sumber = emptyList())
                    }
                }
            }

            val actualHijabTotal = if (isHijab) minOf(requestedTotal, addOnCapacity) else 0
            val pendingHijabTotal = if (isHijab) requestedTotal - actualHijabTotal else 0
            val actualTotal = if (isHijab) actualHijabTotal else outgoingDetails.sumOf { it.jumlah_pcs }
            val pendingTotal = if (isHijab) pendingHijabTotal else pendingDetails.sumOf { it.jumlah_pcs }
            val actualUsage = collectHijabUsage(hydrated, actualTotal)

            // Tulis perubahan stok baju hanya untuk bagian yang benar-benar keluar.
            stockTakenByRef.forEach { (ref, taken) ->
                val snapshot = stockSnapshots.getValue(ref)
                val stok = snapshot.toObject(StokBarangJadi::class.java) ?: StokBarangJadi()
                val (_, remaining) = consumeSumberProduksi(stok.sumber_produksi, taken)
                transaction.update(ref, mapOf(
                    "stok_tersedia" to (stok.stok_tersedia - taken).coerceAtLeast(0),
                    "total_keluar" to stok.total_keluar + taken,
                    "sumber_produksi" to remaining.map(::sumberProduksiMap),
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }

            actualUsage.forEach { usage ->
                val tuple = hijabSnapshots[usage.id] ?: return@forEach
                val (stockRef, snapshot, stokSebelum) = tuple
                if (!snapshot.exists()) return@forEach
                val stokSesudah = (stokSebelum - usage.jumlah).coerceAtLeast(0)
                val historyRef = stockRef.collection("riwayat").document()
                transaction.update(stockRef, mapOf(
                    "stok_tersedia" to stokSesudah,
                    "total_keluar" to number(snapshot.get("total_keluar")) + usage.jumlah,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                transaction.set(historyRef, mapOf(
                    "tipe" to "barang_keluar",
                    "jumlah" to usage.jumlah,
                    "stok_sebelum" to stokSebelum,
                    "stok_sesudah" to stokSesudah,
                    "catatan" to "Keluar ${hydrated.nama_model} ke ${hydrated.tujuan}",
                    "timestamp" to FieldValue.serverTimestamp()
                ))
            }

            val outgoingItem = hydrated.copy(
                detail_keluar = outgoingDetails,
                total_pcs = actualTotal,
                total_pending_pcs = 0,
                status = "keluar"
            ).toItem(status = "keluar", totalPcs = actualTotal, details = outgoingDetails)
            val pendingItem = hydrated.copy(
                detail_keluar = pendingDetails,
                total_pcs = pendingTotal,
                total_pending_pcs = pendingTotal,
                status = "pending"
            ).toItem(
                status = "pending",
                totalPcs = pendingTotal,
                details = pendingDetails,
                alasanPending = if (managedComponentMissing) "Stok add-on belum terhubung" else "Stok belum tersedia"
            )
            val items = buildList {
                if (actualTotal > 0) add(outgoingItem)
                if (pendingTotal > 0) add(pendingItem)
            }
            transaction.set(keluarRef, mapOf(
                "model_id" to hydrated.model_id,
                "jenis_produk" to hydrated.jenis_produk,
                "stok_model_id" to hydrated.stok_model_id,
                "model_hijab_id" to hydrated.model_hijab_id,
                "stok_hijab_id" to hydrated.stok_hijab_id,
                "model_ids" to listOf(hydrated.model_id),
                "nama_model" to hydrated.nama_model,
                "nama_varian" to hydrated.nama_varian,
                "varian_id" to hydrated.varian_id,
                "nama_warna" to hydrated.nama_warna,
                "warna_id" to hydrated.warna_id,
                "kode_hex_warna" to hydrated.kode_hex_warna,
                "harga_jual_per_pcs" to hydrated.harga_jual_per_pcs,
                "harga_jual_bersih_per_pcs" to hydrated.harga_jual_bersih_per_pcs,
                "harga_produksi_per_pcs" to hydrated.harga_produksi_per_pcs,
                "kanal_penjualan_id" to hydrated.kanal_penjualan_id,
                "biaya_admin_persen" to hydrated.biaya_admin_persen,
                "komponen_varian" to hydrated.komponen_varian.map(::componentMap),
                "detail_keluar" to details.map(::detailKeluarMap),
                "items" to items.map(::itemMap),
                "status" to if (pendingTotal > 0) "pending" else "selesai",
                "total_pending_pcs" to pendingTotal,
                "total_pcs" to actualTotal,
                "tujuan" to hydrated.tujuan.trim(),
                "keterangan" to hydrated.keterangan,
                "dicatat_oleh" to hydrated.dicatat_oleh,
                "tanggal_keluar" to FieldValue.serverTimestamp()
            ))
        }.await()
        Unit
    }.onFailure { Timber.e(it, "Gagal catat barang keluar") }

    private data class HijabUsage(val id: String, val nama: String, val jumlah: Int)

    private suspend fun hydrateHijabReferences(barangKeluar: BarangKeluar): BarangKeluar {
        val needsLookup = barangKeluar.stok_hijab_id.isNullOrBlank() || barangKeluar.komponen_varian.any {
            it.tipe == "aksesori" && it.kelola_stok && it.jumlah > 0 &&
                it.stok_hijab_id.isNullOrBlank() &&
                it.stok_hijab_per_warna.isEmpty() &&
                !it.model_hijab_id.isNullOrBlank()
        }
        if (!needsLookup) return barangKeluar
        val stocks = firestore.collection("stok_hijab").get().await().documents.mapNotNull {
            it.toObject(com.yoki.zarqaproduction.data.model.StokHijab::class.java)?.copy(id = it.id)
        }
        fun findStock(modelId: String?, name: String?, colorId: String?, colorName: String?): String? {
            val candidates = stocks.filter { stock ->
                (!modelId.isNullOrBlank() && stock.model_hijab_id == modelId) ||
                    (!name.isNullOrBlank() && stock.nama_hijab.equals(name, ignoreCase = true))
            }
            return candidates.firstOrNull { stock ->
                (!colorId.isNullOrBlank() && stock.warna_id == colorId) ||
                    (!colorName.isNullOrBlank() && stock.nama_warna.equals(colorName, ignoreCase = true))
            }?.id ?: candidates.singleOrNull()?.id
        }
        val directId = barangKeluar.stok_hijab_id ?: findStock(
            barangKeluar.model_hijab_id,
            barangKeluar.nama_model,
            barangKeluar.warna_id,
            barangKeluar.nama_warna
        )
        val components = barangKeluar.komponen_varian.map { component ->
            val explicit = if (component.stok_hijab_id.isNullOrBlank() && component.stok_hijab_per_warna.isEmpty()) {
                null
            } else {
                stokHijabIdUntukWarna(component, barangKeluar.warna_id, barangKeluar.nama_warna)
            }
            val resolved = explicit ?: resolveStokHijabIdUntukWarna(
                component,
                barangKeluar.warna_id,
                barangKeluar.nama_warna,
                stocks
            ) ?: findStock(component.model_hijab_id, component.nama, barangKeluar.warna_id, barangKeluar.nama_warna)
            component.copy(stok_hijab_id = resolved)
        }
        return barangKeluar.copy(stok_hijab_id = directId, komponen_varian = components)
    }

    private fun collectHijabUsage(barangKeluar: BarangKeluar, quantity: Int): List<HijabUsage> {
        val usage = linkedMapOf<String, HijabUsage>()
        fun add(id: String?, nama: String, jumlah: Int) {
            if (id.isNullOrBlank() || jumlah <= 0) return
            val current = usage[id]
            usage[id] = HijabUsage(id, nama.ifBlank { id }, (current?.jumlah ?: 0) + jumlah)
        }
        if (barangKeluar.jenis_produk == "hijab") {
            add(barangKeluar.stok_hijab_id, barangKeluar.nama_model, quantity)
        }
        barangKeluar.komponen_varian
            .filter { it.tipe == "aksesori" && it.kelola_stok && it.jumlah > 0 }
            .forEach { component ->
                val stockId = stokHijabIdUntukWarna(component, barangKeluar.warna_id, barangKeluar.nama_warna)
                add(component.stok_hijab_id ?: stockId, component.nama, quantity * component.jumlah)
            }
        return usage.values.toList()
    }

    private fun BarangKeluar.toItem(
        status: String,
        totalPcs: Int,
        details: List<DetailKeluar>,
        alasanPending: String? = null
    ): BarangKeluarItem = BarangKeluarItem(
        model_id = model_id,
        jenis_produk = jenis_produk,
        stok_model_id = stok_model_id,
        model_hijab_id = model_hijab_id,
        stok_hijab_id = stok_hijab_id,
        nama_model = nama_model,
        nama_varian = nama_varian,
        varian_id = varian_id,
        nama_warna = nama_warna,
        warna_id = warna_id,
        kode_hex_warna = kode_hex_warna,
        harga_jual_per_pcs = harga_jual_per_pcs,
        harga_jual_bersih_per_pcs = harga_jual_bersih_per_pcs,
        harga_produksi_per_pcs = harga_produksi_per_pcs,
        kanal_penjualan_id = kanal_penjualan_id,
        biaya_admin_persen = biaya_admin_persen,
        komponen_varian = komponen_varian,
        detail_keluar = details,
        total_pcs = totalPcs,
        status = status,
        tujuan = tujuan.trim(),
        keterangan = keterangan,
        alasan_pending = alasanPending
    )

    private fun componentMap(component: com.yoki.zarqaproduction.data.model.KomponenVarianPenjualan): Map<String, Any?> = mapOf(
        "tipe" to component.tipe,
        "ref_id" to component.ref_id,
        "model_hijab_id" to component.model_hijab_id,
        "stok_hijab_id" to component.stok_hijab_id,
        "nama" to component.nama,
        "jumlah" to component.jumlah,
        "kelola_stok" to component.kelola_stok,
        "stok_hijab_per_warna" to component.stok_hijab_per_warna
    )

    private fun number(value: Any?): Int = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: 0
        else -> 0
    }

    private fun mergeLegacySizes(rows: List<StokBarangJadi>): List<StokBarangJadi> {
        val merged = linkedMapOf<String, StokBarangJadi>()
        rows.forEach { row ->
            val ukuran = canonicalUkuran(row.ukuran)
            val key = "${row.model_id}|${row.nama_warna.orEmpty()}|$ukuran"
            val current = merged[key]
            if (current == null) {
                merged[key] = row.copy(ukuran = ukuran, source_ids = listOf(row.id))
            } else {
                merged[key] = current.copy(
                    stok_tersedia = current.stok_tersedia + row.stok_tersedia,
                    total_masuk = current.total_masuk + row.total_masuk,
                    total_keluar = current.total_keluar + row.total_keluar,
                    sumber_produksi = current.sumber_produksi + row.sumber_produksi,
                    source_ids = current.source_ids + row.id
                )
            }
        }
        return merged.values.sortedWith(
            compareBy<StokBarangJadi> { it.nama_model }
                .thenBy { it.nama_warna.orEmpty() }
        )
    }

    private fun consumeSumberProduksi(
        queue: List<SumberProduksi>,
        qty: Int
    ): Pair<List<SumberProduksi>, List<SumberProduksi>> {
        val consumed = mutableListOf<SumberProduksi>()
        val remaining = mutableListOf<SumberProduksi>()
        var left = qty
        queue.forEach { lot ->
            val available = lot.jumlah_pcs.coerceAtLeast(0)
            if (left <= 0 || available == 0) {
                remaining += lot
            } else {
                val taken = minOf(left, available)
                consumed += lot.copy(jumlah_pcs = taken)
                left -= taken
                if (available > taken) remaining += lot.copy(jumlah_pcs = available - taken)
            }
        }
        return consumed to remaining
    }

    private fun sumberProduksiMap(source: SumberProduksi): Map<String, Any> = buildMap {
        put("batch_id", source.batch_id)
        put("jumlah_pcs", source.jumlah_pcs)
        source.penugasan?.let { assignment ->
            val map = mutableMapOf<String, Any>()
            assignment.cutting?.let { map["cutting"] = mapOf("uid" to it.uid, "nama" to it.nama) }
            assignment.jahit?.let { map["jahit"] = mapOf("uid" to it.uid, "nama" to it.nama) }
            assignment.steam?.let { map["steam"] = mapOf("uid" to it.uid, "nama" to it.nama) }
            if (map.isNotEmpty()) put("penugasan", map)
        }
    }

    private fun detailKeluarMap(detail: DetailKeluar): Map<String, Any> = buildMap {
        put("ukuran", canonicalUkuran(detail.ukuran))
        put("jumlah_pcs", detail.jumlah_pcs)
        detail.harga_jual?.let { put("harga_jual", it) }
        detail.harga_jual_bersih?.let { put("harga_jual_bersih", it) }
        detail.harga_produksi?.let { put("harga_produksi", it) }
        detail.biaya_admin_persen?.let { put("biaya_admin_persen", it) }
        if (detail.sumber.isNotEmpty()) put("sumber", detail.sumber.map(::sumberProduksiMap))
    }

    private fun itemMap(item: BarangKeluarItem): Map<String, Any?> = mapOf(
        "model_id" to item.model_id,
        "jenis_produk" to item.jenis_produk,
        "stok_model_id" to item.stok_model_id,
        "model_hijab_id" to item.model_hijab_id,
        "stok_hijab_id" to item.stok_hijab_id,
        "nama_model" to item.nama_model,
        "nama_varian" to item.nama_varian,
        "varian_id" to item.varian_id,
        "nama_warna" to item.nama_warna,
        "warna_id" to item.warna_id,
        "kode_hex_warna" to item.kode_hex_warna,
        "harga_jual_per_pcs" to item.harga_jual_per_pcs,
        "harga_jual_bersih_per_pcs" to item.harga_jual_bersih_per_pcs,
        "harga_produksi_per_pcs" to item.harga_produksi_per_pcs,
        "kanal_penjualan_id" to item.kanal_penjualan_id,
        "biaya_admin_persen" to item.biaya_admin_persen,
        "komponen_varian" to item.komponen_varian.map(::componentMap),
        "detail_keluar" to item.detail_keluar.map(::detailKeluarMap),
        "total_pcs" to item.total_pcs,
        "status" to item.status,
        "tujuan" to item.tujuan,
        "keterangan" to item.keterangan
    )
}
