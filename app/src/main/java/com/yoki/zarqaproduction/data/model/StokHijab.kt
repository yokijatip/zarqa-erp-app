package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp

data class StokHijab(
    val id: String = "",
    val model_hijab_id: String? = null,
    val nama_hijab: String = "",
    val warna_id: String? = null,
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val satuan: String = "pcs",
    val stok_tersedia: Int = 0,
    val total_masuk: Int = 0,
    val total_keluar: Int = 0,
    val stok_minimum: Int = 0,
    val harga_per_unit: Double? = null,
    val catatan: String? = null,
    val updatedAt: Timestamp? = null
)
