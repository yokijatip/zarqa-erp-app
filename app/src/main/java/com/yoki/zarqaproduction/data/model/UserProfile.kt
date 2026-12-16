package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp
import java.util.Calendar
import java.util.Date

data class UserProfile(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "",
    val photoURL: String? = null,
    val kode_karyawan: String? = null,
    val no_hp: String? = null,
    val alamat: String? = null,
    val jabatan: String? = null,
    val divisi: String? = null,
    val tanggal_masuk: String? = null,
    val status_kerja: String? = null,
    val kontak_darurat: String? = null,
    val tipe_akun: String = "permanent",
    val tanggal_expired: Timestamp? = null,
    val tipe_penggajian: String? = null,
    val gaji_pokok: Double? = null,
    val tarif_per_pcs: Double? = null,
    val fcm_token: String? = null
)

/** Alasan akun tidak boleh masuk; aturannya sama dengan `akses-akun.ts` di web. */
fun UserProfile.alasanAksesDitolak(sekarang: Date = Date()): String? {
    // Developer selalu bisa masuk supaya akun yang salah dinonaktifkan masih bisa dipulihkan.
    if (role == "developer") return null
    if (status_kerja == "nonaktif") return "Akun ini sudah dinonaktifkan. Hubungi admin."
    if (tipe_akun == "temporary" && tanggal_expired != null) {
        // Berlaku sampai akhir tanggal expired.
        val batas = Calendar.getInstance().apply {
            time = tanggal_expired.toDate()
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        if (sekarang.after(batas.time)) return "Masa berlaku akun ini sudah habis. Hubungi admin."
    }
    return null
}
