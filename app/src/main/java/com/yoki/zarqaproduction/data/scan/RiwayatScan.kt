package com.yoki.zarqaproduction.data.scan

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Daftar scan hari ini, disimpan di HP supaya tetap bisa dibatalkan setelah aplikasi ditutup.
 * shortcut: hanya scan dari HP ini; pindah ke Firestore kalau daftarnya perlu sama di semua perangkat.
 */
class RiwayatScan(context: Context, private val jenis: String, private val uid: String) {
    private val prefs = context.getSharedPreferences("scan_$jenis", Context.MODE_PRIVATE)
    private fun kunci() = "${uid}_${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}"

    fun baca(): List<BarisScan> = runCatching {
        val array = JSONArray(prefs.getString(kunci(), "[]"))
        List(array.length()) { baris(keMap(array.getJSONObject(it))) }
    }.getOrDefault(emptyList())

    fun simpan(rows: List<BarisScan>) {
        val kunci = kunci()
        prefs.edit {
            prefs.all.keys.filter { it.startsWith("${uid}_") && it != kunci }.forEach(::remove)
            putString(kunci, JSONArray(rows.map { JSONObject(peta(it)) }).toString())
        }
    }

    private fun peta(b: BarisScan): Dok = dok(
        "id" to b.id, "waktu" to b.waktu, "status" to b.status.name, "judul" to b.judul, "detail" to b.detail,
        "jenis" to b.jenis, "tujuan" to b.tujuan,
        "masuk" to b.masuk?.let { dok("stok" to it.stokId, "riwayat" to it.riwayatId) },
        "keluar" to b.keluar?.let { dok("doc" to it.docId, "barang" to it.barang.toDok(), "hijab" to it.hijab?.toDok(), "item" to it.item) }
    )

    private fun baris(d: Dok): BarisScan {
        fun kode(k: Dok) = KodeBarang.dari(k.teks("id").orEmpty(), k)
        return BarisScan(
            id = d.teks("id").orEmpty(),
            waktu = (d["waktu"] as Number).toLong(),
            status = StatusScan.valueOf(d.teks("status")!!),
            judul = d.teks("judul").orEmpty(),
            detail = d.teks("detail").orEmpty(),
            jenis = d.teks("jenis"),
            tujuan = d.teks("tujuan"),
            masuk = d.peta("masuk").takeIf { it.isNotEmpty() }?.let { DataMasuk(it.teks("stok")!!, it.teks("riwayat")!!) },
            keluar = d.peta("keluar").takeIf { it.isNotEmpty() }?.let { k ->
                DataKeluar(k.teks("doc")!!, kode(k.peta("barang")), k.peta("hijab").takeIf { it.isNotEmpty() }?.let(::kode), k.peta("item"))
            }
        )
    }

    private fun keMap(o: JSONObject): Dok = o.keys().asSequence().associateWith { keNilai(o.get(it)) }

    private fun keNilai(v: Any?): Any? = when (v) {
        is JSONObject -> keMap(v)
        is JSONArray -> List(v.length()) { keNilai(v.get(it)) }
        JSONObject.NULL -> null
        else -> v
    }
}
