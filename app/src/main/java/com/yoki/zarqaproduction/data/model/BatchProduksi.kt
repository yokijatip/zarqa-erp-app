package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp

data class BatchProduksi(
    val id: String = "",
    val kode_batch: String? = null,
    val jenis_produk: String = "baju",
    val model_id: String = "",
    val model_hijab_id: String? = null,
    val stok_hijab_id: String? = null,
    val nama_model: String = "",
    val warna_id: String? = null,
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val kode_hex_list: String? = null,
    val detail_ukuran: List<DetailUkuran> = emptyList(),
    val jumlah_target: Int? = null,
    val harga_produksi_per_pcs: Double? = null,
    val total_pcs: Int = 0,
    val pcs_saat_ini: Int? = null,
    val kain_digunakan: List<KainDigunakan> = emptyList(),
    val dari_potongan: Boolean = false,
    val stok_kain_dipotong: Boolean = false,
    val stok_potongan_synced: Boolean = false,
    val sumber_cutting: List<SumberCutting> = emptyList(),
    val sumber_batch_id: String? = null,
    val status: String = "",
    val dibuat_oleh: String = "",
    val catatan_admin: String? = null,
    val penugasan: Penugasan? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class SumberCutting(
    val batch_id: String = "",
    val nama_model: String = "",
    val nama_warna: String? = null,
    val ukuran: String? = null,
    val jumlah_pcs: Int? = null,
    val penugasan: Penugasan? = null
)

data class DetailUkuran(
    val ukuran: String = "",
    val jumlah_pcs: Int = 0
)

data class KainDigunakan(
    val kain_id: String = "",
    val nama_kain: String = "",
    val satuan: String = "",
    val jumlah_dipakai: Double = 0.0
)

data class Penugasan(
    val cutting: PenugasanWorker? = null,
    val jahit: PenugasanWorker? = null,
    val steam: PenugasanWorker? = null
)

data class PenugasanWorker(
    val uid: String = "",
    val nama: String = ""
)

data class MasterKain(
    val id: String = "",
    val nama_kain: String = "",
    val nama_lower: String? = null
)

data class StokKain(
    val id: String = "",
    val master_kain_id: String? = null,
    val nama_kain: String = "",
    val warna_id: String? = null,
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val satuan: String = "",
    val stok_tersedia: Double = 0.0,
    val stok_terpakai: Double = 0.0,
    val harga_per_unit: Double? = null,
    val catatan: String? = null
)

/** Bentuk `nama_kain` di `kain_digunakan`, sama dengan web: "Toyobo (Hitam)". */
fun StokKain.namaDenganWarna(): String =
    if (nama_warna.isNullOrBlank()) nama_kain else "$nama_kain ($nama_warna)"

data class RiwayatStokKain(
    val id: String = "",
    val tipe: String = "",
    val jumlah: Double = 0.0,
    val stok_sebelum: Double = 0.0,
    val stok_sesudah: Double = 0.0,
    val catatan: String? = null,
    val supplier: String? = null,
    val tanggal_beli: String? = null,
    val harga_per_unit: Double? = null,
    val timestamp: Timestamp? = null
)

/**
 * Reject yang ditemukan saat proses — dibuat satu dokumen per (batch, ukuran, event setoran).
 * Statusnya independen dari status batch — reject bisa "menggantung" (pending) walau
 * batch induknya sudah COMPLETED, sampai admin memutuskan nasibnya (diperbaiki / dibuang).
 */
data class RejectItem(
    val id: String = "",
    val batch_id: String = "",
    val model_id: String = "",
    val nama_model: String = "",
    val nama_warna: String? = null,
    val kode_hex_warna: String? = null,
    val ukuran: String = "",
    val jenis_produk: String? = null,
    val model_hijab_id: String? = null,
    val stok_hijab_id: String? = null,
    val warna_id: String? = null,
    val jumlah: Int = 0,
    val jumlah_diperbaiki: Int = 0,
    val jumlah_gagal: Int = 0,
    val status: String = "pending", // pending | selesai
    val asal_proses: String = "",
    val attribusi_penyebab: RejectAttribusi? = null,
    val dicatat_oleh_uid: String = "",
    val dicatat_oleh_nama: String = "",
    val catatan: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

/**
 * Penanda bahwa reject sebenarnya adalah tanggung jawab tahap sebelumnya.
 * Misal reject saat Steam sebenarnya cacat jahit, jadi attribusinya ke penjahit.
 */
data class RejectAttribusi(
    val divisi: String = "",
    val uid: String = "",
    val nama: String = ""
)

data class RiwayatResolusiReject(
    val id: String = "",
    val aksi: String = "",
    val jumlah: Int = 0,
    val catatan: String? = null,
    val dicatat_oleh_uid: String = "",
    val dicatat_oleh_nama: String = "",
    val timestamp: Timestamp? = null
)
