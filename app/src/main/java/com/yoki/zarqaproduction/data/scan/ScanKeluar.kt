package com.yoki.zarqaproduction.data.scan

import com.yoki.zarqaproduction.data.model.KanalPenjualan
import com.yoki.zarqaproduction.data.model.adminFeeForChannel
import com.yoki.zarqaproduction.data.model.canonicalUkuran
import com.yoki.zarqaproduction.data.model.channelIdForName
import com.yoki.zarqaproduction.data.model.netSalesValue
import com.yoki.zarqaproduction.data.model.ukuranAliases

// Aturan scan barang keluar. Harus identik dengan `src/lib/scan/keluar.ts` di repo web:
// kedua aplikasi menulis ke catatan harian yang sama. Dokumen sengaja dibiarkan berupa
// Map, supaya field yang tidak dikenal Android tidak hilang saat ditulis ulang.
typealias Dok = Map<String, Any?>

data class KodeBarang(
    val id: String,
    val jenis: String,
    val model_id: String,
    val nama_model: String,
    val warna_id: String? = null,
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val ukuran: String? = null,
    val stok_hijab_id: String? = null
) {
    val hijab get() = jenis == "hijab"
    val nama get() = listOf(nama_model, nama_warna, ukuran).filterNot { it.isNullOrBlank() }.joinToString(" · ")

    fun toDok(): Dok = dok(
        "id" to id, "jenis" to jenis, "model_id" to model_id, "nama_model" to nama_model, "warna_id" to warna_id,
        "nama_warna" to nama_warna, "kode_hex_warna" to kode_hex_warna, "ukuran" to ukuran, "stok_hijab_id" to stok_hijab_id
    )

    companion object {
        fun dari(id: String, d: Dok) = KodeBarang(
            id = id,
            jenis = d.teks("jenis") ?: "baju",
            model_id = d.teks("model_id").orEmpty(),
            nama_model = d.teks("nama_model").orEmpty(),
            warna_id = d.teks("warna_id"),
            nama_warna = d.teks("nama_warna"),
            kode_hex_warna = d.teks("kode_hex_warna"),
            ukuran = d.teks("ukuran"),
            stok_hijab_id = d.teks("stok_hijab_id")
        )
    }
}

enum class StatusScan { OK, GAGAL, BATAL }

/** Yang disimpan di baris scan keluar, supaya bisa dijadikan set atau dibatalkan. */
data class DataKeluar(val docId: String, val barang: KodeBarang, val hijab: KodeBarang?, val item: Dok) {
    val nama get() = barang.nama + (hijab?.let { " + ${it.nama}" } ?: "")
}

data class DataMasuk(val stokId: String, val riwayatId: String)

data class BarisScan(
    val id: String,
    val waktu: Long,
    val status: StatusScan,
    val judul: String,
    val detail: String = "",
    /** Kosong kalau kodenya tidak dikenal. */
    val jenis: String? = null,
    val tujuan: String? = null,
    val masuk: DataMasuk? = null,
    val keluar: DataKeluar? = null
)

/**
 * Baju yang boleh dipasangi hijab: harus scan tepat sebelumnya (baris terbaru di depan).
 * Scan baju yang gagal memutus pasangan, supaya hijab tidak menempel ke baju yang salah.
 */
fun bajuUntukHijab(rows: List<BarisScan>, tujuan: String): BarisScan? {
    val terakhir = rows.firstOrNull { it.status != StatusScan.BATAL && !(it.status == StatusScan.GAGAL && it.jenis == "hijab") }
    if (terakhir == null || terakhir.status != StatusScan.OK || terakhir.jenis != "baju" || terakhir.tujuan != tujuan) return null
    return terakhir.takeIf { it.keluar != null && it.keluar.hijab == null }
}

// ── Pembaca Map ──────────────────────────────────────────────────

/** Map tanpa nilai null: di web field kosong tidak ditulis sama sekali. */
fun dok(vararg isi: Pair<String, Any?>): Dok = isi.filter { it.second != null }.toMap()

fun Dok.teks(key: String): String? = (this[key] as? String)?.takeIf { it.isNotBlank() }
fun Dok.angka(key: String): Double? = (this[key] as? Number)?.toDouble()
fun Dok.bulat(key: String): Int = (this[key] as? Number)?.toInt() ?: 0

@Suppress("UNCHECKED_CAST")
fun Dok.daftar(key: String): List<Dok> = (this[key] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>() as List<Dok>

@Suppress("UNCHECKED_CAST")
fun Dok.peta(key: String): Dok = (this[key] as? Map<*, *>).orEmpty() as Dok

private fun Dok.aksesori() = daftar("komponen").ifEmpty { daftar("komponen_varian") }
    .filter { it.teks("tipe") == "aksesori" && it.bulat("jumlah") > 0 }

private fun Dok.hargaUkuran(key: String, ukuran: String): Double? {
    val peta = peta(key)
    return ukuranAliases(ukuran).firstNotNullOfOrNull { alias -> peta.angka(alias)?.takeIf { it > 0 } }
}

// ── Menyusun item 1 pcs ──────────────────────────────────────────

private fun hargaProduksi(model: Dok, ukuran: String): Double =
    model.peta("harga_produksi_per_ukuran").angka(canonicalUkuran(ukuran)) ?: model.angka("harga_produksi") ?: 0.0

private fun modeCustom(varian: Dok, jenis: String): Boolean = when (varian.teks("harga_${jenis}_mode")) {
    "custom" -> true
    "induk_plus_addon" -> false
    // Data lama memakai harga tunggal sebagai harga custom total per ukuran.
    else -> (varian.angka("harga_$jenis") ?: 0.0) > 0 ||
        varian.peta("harga_${jenis}_per_ukuran").values.any { ((it as? Number)?.toDouble() ?: 0.0) > 0 }
}

private fun hargaCustom(varian: Dok, jenis: String, ukuran: String): Double? =
    if (!modeCustom(varian, jenis)) null
    else varian.hargaUkuran("harga_${jenis}_per_ukuran", ukuran) ?: varian.angka("harga_$jenis")?.takeIf { it > 0 }

private fun itemVarian(kode: KodeBarang, model: Dok, varianId: String, namaVarian: String?, komponen: List<Dok>, hpp: Double): Dok = dok(
    "model_id" to model["id"],
    "stok_model_id" to kode.model_id,
    "nama_model" to model["nama_model"],
    "varian_id" to varianId,
    "nama_varian" to namaVarian,
    "komponen_varian" to komponen,
    "warna_id" to kode.warna_id,
    "nama_warna" to kode.nama_warna,
    "kode_hex_warna" to kode.kode_hex_warna,
    "detail_keluar" to listOf(dok("ukuran" to kode.ukuran, "jumlah_pcs" to 1, "harga_produksi" to hpp)),
    "total_pcs" to 1,
    "status" to "keluar"
)

fun itemBaju(kode: KodeBarang, model: Dok): Dok = itemVarian(
    kode, model, "reguler_${model["id"]}", "Reguler",
    listOf(dok("tipe" to "model_baju", "ref_id" to model["id"], "nama" to model["nama_model"], "jumlah" to 1, "kelola_stok" to true)),
    hargaProduksi(model, kode.ukuran.orEmpty())
)

fun itemHijab(kode: KodeBarang, model: Dok?): Dok = dok(
    "jenis_produk" to "hijab",
    "model_id" to kode.model_id,
    "model_hijab_id" to kode.model_id,
    "stok_hijab_id" to kode.stok_hijab_id,
    "nama_model" to kode.nama_model,
    "nama_hijab" to kode.nama_model,
    "warna_id" to kode.warna_id,
    "nama_warna" to kode.nama_warna,
    "kode_hex_warna" to kode.kode_hex_warna,
    "detail_keluar" to emptyList<Dok>(),
    "harga_jual_per_pcs" to (model?.angka("harga_jual") ?: 0.0),
    "harga_produksi_per_pcs" to (model?.angka("harga_produksi") ?: 0.0),
    "total_pcs" to 1,
    "status" to "keluar"
)

/**
 * Set = varian penjualan yang isinya baju ini + 1 hijab dengan model yang di-scan.
 * `penumpang` = model lain yang memakai stok baju ini.
 */
fun itemSet(baju: KodeBarang, hijab: KodeBarang, induk: Dok, penumpang: List<Dok>, modelHijab: Dok?): Dok {
    fun samaHijab(k: Dok): Boolean = k.teks("model_hijab_id")?.let { it == hijab.model_id }
        ?: (k.teks("stok_hijab_id") == hijab.stok_hijab_id ||
            k.teks("nama").orEmpty().trim().equals(hijab.nama_model.trim(), ignoreCase = true))

    // shortcut: hanya set berisi tepat 1 hijab; set berisi 2+ aksesori dicatat manual sampai dibutuhkan.
    fun cari(models: List<Dok>) = models.flatMap { model ->
        model.daftar("varian_penjualan").filter { varian ->
            val aksesori = varian.aksesori()
            varian["aktif"] != false && aksesori.size == 1 && aksesori[0].bulat("jumlah") == 1 && samaHijab(aksesori[0])
        }.map { model to it }
    }

    var cocok = cari(listOf(induk))
    if (cocok.isEmpty()) cocok = cari(penumpang.filter { it["aktif"] == true && it["id"] != induk["id"] })
    check(cocok.isNotEmpty()) { "${baju.nama_model} tidak punya varian set dengan ${hijab.nama_model}" }
    check(cocok.size == 1) { "${baju.nama_model} punya ${cocok.size} varian set dengan ${hijab.nama_model}. Catat manual di Barang Keluar" }

    val (model, varian) = cocok[0]
    val ukuran = baju.ukuran.orEmpty()
    val hpp = hargaCustom(varian, "produksi", ukuran)
        ?: (hargaProduksi(induk, ukuran) + (modelHijab?.angka("harga_produksi") ?: 0.0))
    // Stok hijab dikunci ke yang di-scan, bukan ke pemetaan warna di master.
    val komponen = varian.daftar("komponen").map { k ->
        if (k.teks("tipe") != "aksesori" || k.bulat("jumlah") <= 0) k
        else k - "stok_hijab_per_warna" + dok(
            "ref_id" to hijab.stok_hijab_id, "stok_hijab_id" to hijab.stok_hijab_id,
            "model_hijab_id" to hijab.model_id, "kelola_stok" to true
        )
    }
    return itemVarian(baju, model, varian.teks("id").orEmpty(), varian.teks("nama_varian"), komponen, hpp)
}

/**
 * Kunci harga jual saat ini ke item, sama dengan `snapshotSalesPricing` di web.
 * `model` = model yang dijual, `sumber` = model pemilik stoknya.
 */
fun hargaiItem(item: Dok, tujuan: String, kanal: List<KanalPenjualan>, model: Dok?, sumber: Dok?, modelHijab: Dok?): Dok {
    val kanalId = channelIdForName(tujuan, kanal)
    val biaya = adminFeeForChannel(kanal, kanalId ?: tujuan)
    val dasar = item + dok("tujuan" to tujuan, "kanal_penjualan_id" to kanalId, "biaya_admin_persen" to biaya)
    val hargaHijab = kanalId?.let { modelHijab?.peta("harga_jual_per_kanal")?.angka(it) }?.takeIf { it > 0 }

    if (item["jenis_produk"] == "hijab") {
        val harga = hargaHijab ?: item.angka("harga_jual_per_pcs") ?: 0.0
        return dasar + dok("harga_jual_per_pcs" to harga, "harga_jual_bersih_per_pcs" to netSalesValue(harga, biaya))
    }

    val varian = model?.daftar("varian_penjualan")?.firstOrNull { it["id"] == item["varian_id"] }
    val custom = varian != null && modeCustom(varian, "jual")
    val detail = item.daftar("detail_keluar").map { d ->
        val ukuran = d.teks("ukuran").orEmpty()
        fun kanalUkuran(sumberHarga: Dok?) = kanalId?.let { sumberHarga?.peta("harga_jual_per_kanal")?.hargaUkuran(it, ukuran) }
        var harga = (if (custom) kanalUkuran(varian) ?: hargaCustom(varian!!, "jual", ukuran) else null)
            ?: kanalUkuran(sumber) ?: sumber?.hargaUkuran("harga_jual_per_ukuran", ukuran) ?: sumber?.angka("harga_jual") ?: 0.0
        if (!custom) harga += item.aksesori().sumOf { it.bulat("jumlah") * (hargaHijab ?: modelHijab?.angka("harga_jual") ?: 0.0) }
        d + dok("harga_jual" to harga, "harga_jual_bersih" to netSalesValue(harga, biaya), "biaya_admin_persen" to biaya)
    }
    return dasar + ("detail_keluar" to detail)
}

// ── Menggabung ke satu catatan harian ────────────────────────────

fun stokHijabItem(item: Dok): String? = item.teks("stok_hijab_id") ?: item.aksesori().firstOrNull()?.teks("stok_hijab_id")

private fun samaBarang(a: Dok, b: Dok): Boolean =
    a["status"] != "pending" &&
        (a["jenis_produk"] ?: "baju") == (b["jenis_produk"] ?: "baju") &&
        a["model_id"] == b["model_id"] &&
        a.teks("varian_id") == b.teks("varian_id") &&
        a.teks("nama_warna") == b.teks("nama_warna") &&
        stokHijabItem(a) == stokHijabItem(b) &&
        (a.angka("biaya_admin_persen") ?: 0.0) == (b.angka("biaya_admin_persen") ?: 0.0) &&
        a.angka("harga_jual_per_pcs") == b.angka("harga_jual_per_pcs") &&
        a.angka("harga_produksi_per_pcs") == b.angka("harga_produksi_per_pcs")

private fun samaHarga(a: Dok, b: Dok) =
    listOf("harga_jual", "harga_jual_bersih", "harga_produksi").all { a.angka(it) == b.angka(it) }

/** Tambah 1 pcs. Harga yang berubah di tengah hari menjadi baris baru, bukan menimpa yang lama. */
fun tambahPcs(items: List<Dok>, satu: Dok): List<Dok> {
    val detail = satu.daftar("detail_keluar").firstOrNull()
    val index = items.indexOfFirst { item ->
        val ada = detail?.let { d -> item.daftar("detail_keluar").firstOrNull { it["ukuran"] == d["ukuran"] } }
        samaBarang(item, satu) && (detail == null || ada == null || samaHarga(ada, detail))
    }
    if (index < 0) return items + listOf(satu)
    return items.mapIndexed { i, item ->
        if (i != index) return@mapIndexed item
        val lama = item.daftar("detail_keluar")
        val baru = when {
            detail == null -> lama
            lama.none { it["ukuran"] == detail["ukuran"] } -> lama + listOf(detail)
            else -> lama.map { d ->
                if (d["ukuran"] != detail["ukuran"]) d
                else d + mapOf(
                    "jumlah_pcs" to d.bulat("jumlah_pcs") + 1,
                    "sumber" to detail.daftar("sumber").fold(d.daftar("sumber"), ::gabungLot)
                )
            }
        }
        item + mapOf("total_pcs" to item.bulat("total_pcs") + 1, "detail_keluar" to baru)
    }
}

/** Ambil kembali 1 pcs, beserta lot produksinya kalau ada. */
fun kurangiPcs(items: List<Dok>, satu: Dok): Pair<List<Dok>, Dok?> {
    val detail = satu.daftar("detail_keluar").firstOrNull()
    val index = items.indexOfFirst { item ->
        samaBarang(item, satu) && (detail == null ||
            item.daftar("detail_keluar").any { it["ukuran"] == detail["ukuran"] && samaHarga(it, detail) })
    }
    check(index >= 0) { "Scan ini sudah dibatalkan atau diubah di menu Barang Keluar" }

    var lot: Dok? = null
    val hasil = items.mapIndexed { i, item ->
        if (i != index) return@mapIndexed item
        val detailBaru = item.daftar("detail_keluar").map { d ->
            if (detail == null || d["ukuran"] != detail["ukuran"]) return@map d
            val jumlah = d.bulat("jumlah_pcs") - 1
            var sumber = d.daftar("sumber")
            // Stok tanpa data lot tidak ikut tercatat di `sumber`, jadi lot bisa lebih sedikit dari pcs.
            if (sumber.sumOf { it.bulat("jumlah_pcs") } > jumlah) {
                val akhir = sumber.last()
                lot = akhir + ("jumlah_pcs" to 1)
                sumber = sumber.dropLast(1)
                if (akhir.bulat("jumlah_pcs") > 1) sumber = sumber + listOf(akhir + ("jumlah_pcs" to akhir.bulat("jumlah_pcs") - 1))
            }
            d + mapOf("jumlah_pcs" to jumlah, "sumber" to sumber)
        }.filter { it.bulat("jumlah_pcs") > 0 }
        item + mapOf("total_pcs" to item.bulat("total_pcs") - 1, "detail_keluar" to detailBaru)
    }.filter { it.bulat("total_pcs") > 0 }
    return hasil to lot
}

/** Perubahan stok akibat mengganti `hapus` dengan `tambah` (mis. baju saja menjadi set). */
fun selisihStok(hapus: Dok?, tambah: Dok?): Pair<Int, Map<String, Int>> {
    var baju = 0
    val hijab = linkedMapOf<String, Int>()
    for ((item, tanda) in listOf(hapus to 1, tambah to -1)) {
        if (item == null) continue
        if (item["jenis_produk"] != "hijab") baju += tanda
        stokHijabItem(item)?.let { hijab[it] = (hijab[it] ?: 0) + tanda }
    }
    return baju to hijab
}

// ── Lot produksi (FIFO) ──────────────────────────────────────────

/** Tambah lot ke akhir antrean; digabung kalau batch dan petugasnya sama dengan lot terakhir. */
fun gabungLot(lama: List<Dok>, lot: Dok): List<Dok> {
    fun petugas(l: Dok) = listOf("cutting", "jahit", "steam").map { l.peta("penugasan").peta(it)["uid"] }
    val akhir = lama.lastOrNull()
    return if (akhir != null && akhir["batch_id"] == lot["batch_id"] && petugas(akhir) == petugas(lot)) {
        lama.dropLast(1) + listOf(akhir + ("jumlah_pcs" to akhir.bulat("jumlah_pcs") + lot.bulat("jumlah_pcs")))
    } else {
        lama + listOf(lot)
    }
}

/** Ambil 1 pcs dari lot tertua. Stok lama tanpa lot menghasilkan null. */
fun ambilSatuLot(antrean: List<Dok>): Pair<Dok?, List<Dok>> {
    val i = antrean.indexOfFirst { it.bulat("jumlah_pcs") > 0 }
    if (i < 0) return null to antrean
    val lot = antrean[i]
    val sisa = lot.bulat("jumlah_pcs") - 1
    val pengganti = if (sisa > 0) listOf(lot + ("jumlah_pcs" to sisa)) else emptyList()
    return (lot + ("jumlah_pcs" to 1)) to (antrean.take(i) + pengganti + antrean.drop(i + 1))
}
