package com.yoki.zarqaproduction.data.model

import java.time.Instant

// Aturan gaji yang harus sama dengan web: `gaji-tercakup.ts` dan `penggajian.ts`.

/** [dihitungSampai] = waktu pekerjaan terakhir yang ada di slip; kosong pada slip lama. */
data class PembayaranPeriode(val awal: Instant, val akhir: Instant, val dibuat: Instant?, val dihitungSampai: Instant? = null)

/** Pekerjaan yang dicatat setelah pembayaran belum ikut dibayar, walau periodenya belum berakhir. */
fun tercakupPembayaran(waktu: Instant, p: PembayaranPeriode): Boolean {
    // Data lama periode "Semua" disimpan dengan awal = akhir = saat dibayar.
    if (p.awal != p.akhir && waktu.isBefore(p.awal)) return false
    val batas = p.dihitungSampai ?: p.dibuat
    return !waktu.isAfter(p.akhir) && (batas == null || !waktu.isAfter(batas))
}

/** Tahap yang dikerjakan (CUTTING_DONE, JAHIT_DONE, STEAM_DONE), atau null bila bukan pekerjaan berbayar. */
fun tahapKerja(tipe: String?, statusDari: String, statusKe: String): String? = when {
    // Koreksi jumlah bukan pekerjaan baru.
    tipe == "edit_kuantitas" -> null
    // Dicatat saat order jahit dibuat dari stok potongan, bukan hasil cutting.
    statusKe == "CUTTING_DONE" && statusDari == "CUTTING_DONE" -> null
    // Upah jahit sudah dicatat saat JAHIT_DONE, yang bisa berbulan-bulan sebelum batch ditutup.
    statusKe == "COMPLETED" && statusDari == "JAHIT_DONE" -> null
    statusKe == "CUTTING_DONE" || statusKe == "JAHIT_DONE" || statusKe == "STEAM_DONE" -> statusKe
    // Setoran parsial Steam. Mulai steam juga mencatat pcs, tetapi belum dikerjakan.
    statusKe == "STEAM_IN_PROGRESS" -> if (statusDari == "STEAM_IN_PROGRESS") "STEAM_DONE" else null
    statusKe == "COMPLETED" && statusDari.startsWith("JAHIT") -> "JAHIT_DONE"
    statusKe == "COMPLETED" && statusDari.startsWith("STEAM") -> "STEAM_DONE"
    else -> null
}

data class KejadianKerja(
    val batchId: String,
    val statusDari: String,
    val statusKe: String,
    val pencatatUid: String,
    val pcsBerhasil: Int
)

/** Buang COMPLETED yang mencatat ulang pcs dari JAHIT_DONE / STEAM_DONE batch yang sama. */
fun <T> buangPencatatanGanda(items: List<T>, kejadian: (T) -> KejadianKerja): List<T> {
    val selesai = items.map(kejadian).filter { it.pcsBerhasil > 0 }
    val jahitSelesai = selesai.filter { it.statusKe == "JAHIT_DONE" }.map { it.batchId }.toSet()
    val steamSelesai = selesai.filter { it.statusKe == "STEAM_DONE" }.map { it.batchId to it.pencatatUid }.toSet()
    return items.filterNot { item ->
        val k = kejadian(item)
        k.statusKe == "COMPLETED" && (
            (k.statusDari == "JAHIT_DONE" && k.batchId in jahitSelesai) ||
                (k.statusDari.startsWith("STEAM") && (k.batchId to k.pencatatUid) in steamSelesai)
            )
    }
}
