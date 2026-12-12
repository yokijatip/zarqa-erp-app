package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp

data class  StokPotongan(
    val id: String = "",
    val jenis_produk: String = "baju",
    val model_id: String = "",
    val model_hijab_id: String? = null,
    val nama_model: String = "",
    val warna_id: String? = null,
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val ukuran: String = "",
    val stok_tersedia: Int = 0,
    val total_masuk: Int = 0,
    val total_terpakai: Int = 0,
    val sumber_cutting: List<SumberCutting> = emptyList(),
    val updatedAt: Timestamp? = null
)
