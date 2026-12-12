package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp

data class StokBarangJadi(
    val id: String = "",
    /** ID dokumen sumber saat data lama S/M, M/S, atau L/XL digabung untuk tampilan. */
    val source_ids: List<String> = emptyList(),
    val model_id: String = "",
    val nama_model: String = "",
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val ukuran: String = "",
    val stok_tersedia: Int = 0,
    val total_masuk: Int = 0,
    val total_keluar: Int = 0,
    val sumber_produksi: List<SumberProduksi> = emptyList(),
    val updatedAt: Timestamp? = null
)

data class SumberProduksi(
    val batch_id: String = "",
    val jumlah_pcs: Int = 0,
    val penugasan: Penugasan? = null
)
