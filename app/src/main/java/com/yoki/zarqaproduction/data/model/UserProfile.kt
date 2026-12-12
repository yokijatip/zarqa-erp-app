package com.yoki.zarqaproduction.data.model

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
    val tipe_penggajian: String? = null,
    val gaji_pokok: Double? = null,
    val tarif_per_pcs: Double? = null,
    val fcm_token: String? = null
)
