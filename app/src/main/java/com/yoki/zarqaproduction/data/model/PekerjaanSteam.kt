package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp
import java.time.LocalDate

/** Catatan Steam mandiri; tidak mengubah status batch atau stok barang jadi. */
data class PekerjaanSteam(
    val id: String = "",
    val uid: String = "",
    val nama: String = "",
    /** "baju" atau "hijab". Data lama tanpa field ini = baju. */
    val jenis_produk: String = "baju",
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

/** Pilihan produk di form Steam; baju dan hijab diperlakukan seragam. */
data class SteamProduct(
    val id: String,
    val nama: String,
    val isHijab: Boolean,
    val warna: List<WarnaTersedia>,
    /** Kosong untuk hijab: semua hijab satu ukuran. */
    val ukuran: List<String>,
    val tarifSteam: Double?
)

data class SteamDay(val date: LocalDate, val pcs: Int, val earnings: Double)

data class SteamDashboard(
    val todayPcs: Int = 0,
    val todayEarnings: Double = 0.0,
    val totalPcs: Int = 0,
    val totalEarnings: Double = 0.0,
    /** Pcs tanpa tarif: rupiahnya belum ikut terhitung. */
    val unpricedPcs: Int = 0,
    /** Hanya hari yang ada pekerjaan, terbaru dulu. */
    val days: List<SteamDay> = emptyList(),
    val weekJobs: List<PekerjaanSteam> = emptyList(),
    val monthJobs: List<PekerjaanSteam> = emptyList(),
    val unpaidJobs: List<PekerjaanSteam> = emptyList(),
    val weekEarnings: Double = 0.0,
    val monthEarnings: Double = 0.0,
    val unpaidEarnings: Double = 0.0,
    val weekPcs: Int = 0,
    val monthPcs: Int = 0,
    val unpaidPcs: Int = 0
)
