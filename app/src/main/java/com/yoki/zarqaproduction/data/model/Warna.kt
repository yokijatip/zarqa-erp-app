package com.yoki.zarqaproduction.data.model

/** Master data warna produk (dipakai untuk model & stok kain). */
data class Warna(
    val id: String = "",
    val nama_warna: String = "",
    val kode_hex: String = ""
)

/** Master data model baju (katalog). */
data class ModelBaju(
    val id: String = "",
    val nama_model: String = "",
    val deskripsi: String? = null,
    val ukuran_tersedia: List<String> = emptyList(),
    val warna_tersedia: List<WarnaTersedia> = emptyList(),
    val kebutuhan_yard_per_pcs: Map<String, Double> = emptyMap(),
    val tarif_cutting: Double? = null,
    val tarif_jahit: Double? = null,
    val tarif_steam: Double? = null,
    val aktif: Boolean = true
)

data class WarnaTersedia(
    val warna_id: String = "",
    val nama_warna: String = "",
    val kode_hex: String = ""
)
