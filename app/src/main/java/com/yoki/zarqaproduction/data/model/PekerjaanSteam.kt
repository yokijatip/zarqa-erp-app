package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp

/** Catatan Steam mandiri; tidak mengubah status batch atau stok barang jadi. */
data class PekerjaanSteam(
    val id: String = "",
    val uid: String = "",
    val nama: String = "",
    val model_id: String = "",
    val nama_model: String = "",
    val warna_id: String? = null,
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val ukuran: String = "All Size",
    val pcs: Int = 0,
    val tarif_steam_snapshot: Double? = null,
    val catatan: String? = null,
    val timestamp: Timestamp? = null
)
