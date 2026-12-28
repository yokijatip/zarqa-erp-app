package com.yoki.zarqaproduction.data.model

// Membagi hasil produksi ke tukang cutting asalnya. Aturannya harus identik
// dengan `src/lib/sumber-lot.ts` di repo web.

/**
 * Lot cutting untuk `jumlah` pcs satu ukuran yang baru keluar dari batch.
 * `sisa` = pcs ukuran itu yang masih ada di batch sebelum dikeluarkan, supaya
 * setoran parsial melanjutkan antrean, bukan mengulang dari lot pertama.
 * shortcut: reject dianggap memakai lot terdepan karena pemilik potongannya
 * tidak dicatat; butuh input per tukang cutting kalau harus akurat.
 */
fun potongLot(lots: List<SumberCutting>, ukuran: String, jumlah: Int, sisa: Int): List<SumberCutting> {
    val antrean = lots.filter { it.ukuran == ukuran }
    var lewati = (antrean.sumOf { it.jumlah_pcs ?: 0 } - sisa).coerceAtLeast(0)
    var butuh = jumlah
    return antrean.mapNotNull { lot ->
        val dilewati = minOf(lewati, lot.jumlah_pcs ?: 0)
        lewati -= dilewati
        val diambil = minOf(butuh, (lot.jumlah_pcs ?: 0) - dilewati)
        if (diambil <= 0) return@mapNotNull null
        butuh -= diambil
        lot.copy(jumlah_pcs = diambil)
    }
}
