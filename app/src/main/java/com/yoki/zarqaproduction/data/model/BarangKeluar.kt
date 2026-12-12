package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp

data class BarangKeluar(
    val id: String = "",
    val model_id: String = "",
    val jenis_produk: String = "baju",
    val stok_model_id: String? = null,
    val model_hijab_id: String? = null,
    val stok_hijab_id: String? = null,
    val nama_model: String = "",
    val nama_varian: String? = null,
    val varian_id: String? = null,
    val nama_warna: String? = null,
    val warna_id: String? = null,
    val kode_hex_warna: String? = null,
    val harga_jual_per_pcs: Double? = null,
    val harga_jual_bersih_per_pcs: Double? = null,
    val harga_produksi_per_pcs: Double? = null,
    val kanal_penjualan_id: String? = null,
    val biaya_admin_persen: Double? = null,
    val komponen_varian: List<KomponenVarianPenjualan> = emptyList(),
    val detail_keluar: List<DetailKeluar> = emptyList(),
    val model_ids: List<String> = emptyList(),
    val items: List<BarangKeluarItem> = emptyList(),
    val status: String? = null,
    val total_pending_pcs: Int = 0,
    val total_pcs: Int = 0,
    val tujuan: String = "",
    val keterangan: String? = null,
    val dicatat_oleh: String = "",
    val tanggal_keluar: Timestamp? = null
)

data class DetailKeluar(
    val ukuran: String = "",
    val jumlah_pcs: Int = 0,
    val harga_jual: Double? = null,
    val harga_jual_bersih: Double? = null,
    val harga_produksi: Double? = null,
    val biaya_admin_persen: Double? = null,
    val sumber: List<SumberProduksi> = emptyList()
)

data class BarangKeluarItem(
    val model_id: String = "",
    val jenis_produk: String = "baju",
    val stok_model_id: String? = null,
    val model_hijab_id: String? = null,
    val stok_hijab_id: String? = null,
    val nama_model: String = "",
    val nama_varian: String? = null,
    val varian_id: String? = null,
    val nama_warna: String? = null,
    val warna_id: String? = null,
    val kode_hex_warna: String? = null,
    val harga_jual_per_pcs: Double? = null,
    val harga_jual_bersih_per_pcs: Double? = null,
    val harga_produksi_per_pcs: Double? = null,
    val kanal_penjualan_id: String? = null,
    val biaya_admin_persen: Double? = null,
    val komponen_varian: List<KomponenVarianPenjualan> = emptyList(),
    val detail_keluar: List<DetailKeluar> = emptyList(),
    val total_pcs: Int = 0,
    val status: String = "keluar",
    val tujuan: String? = null,
    val nama_reseller: String? = null,
    val keterangan: String? = null,
    val alasan_pending: String? = null
)
