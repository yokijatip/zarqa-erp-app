package com.yoki.zarqaproduction.data.model

import java.util.Calendar
import java.util.Date
import java.util.Locale

// ID batch yang terbaca: KODEBAJU-DDMMYY-WARNA-UKURAN, mis. GAIS-131226-HIT-SM.
// Aturannya harus identik dengan `src/lib/kode-batch.ts` di repo web.

/** Inisial kata-kata awal + beberapa huruf kata terakhir: "Gamis Aisyah" -> "GAIS". */
private fun singkat(teks: String, panjang: Int): String {
    val kata = teks.uppercase(Locale.ROOT).split(Regex("[^A-Z0-9]+")).filter { it.isNotEmpty() }
    val akhir = kata.lastOrNull() ?: return ""
    val inisial = kata.dropLast(1).joinToString("") { it.take(1) }.take(panjang - 1)
    return inisial + akhir.take(panjang - inisial.length)
}

fun kodeDasar(
    namaModel: String,
    namaWarna: String?,
    hijab: Boolean,
    detail: List<DetailUkuran>,
    tanggal: Date
): String {
    val kalender = Calendar.getInstance().apply { time = tanggal }
    val tgl = String.format(
        Locale.ROOT, "%02d%02d%02d",
        kalender.get(Calendar.DAY_OF_MONTH),
        kalender.get(Calendar.MONTH) + 1,
        kalender.get(Calendar.YEAR) % 100
    )
    val ukuran = if (hijab) "" else detail
        .filter { it.jumlah_pcs > 0 }
        .joinToString("+") { canonicalUkuran(it.ukuran).replace("/", "") }
    return listOf(singkat(namaModel, 4).ifEmpty { "BATCH" }, tgl, singkat(namaWarna.orEmpty(), 3), ukuran)
        .filter { it.isNotEmpty() }
        .joinToString("-")
}

/** Batch lama tanpa `kode_batch` memakai tanggal dibuat + 4 huruf id dokumen. */
fun BatchProduksi.kode(): String =
    kode_batch?.takeIf { it.isNotBlank() }
        ?: (kodeDasar(nama_model, nama_warna, jenis_produk == "hijab", detail_ukuran, createdAt?.toDate() ?: Date()) +
            "-" + id.take(4).uppercase(Locale.ROOT))
