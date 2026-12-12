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
    val stok_model_id: String? = null,
    val foto_url: String? = null,
    val deskripsi: String? = null,
    val ukuran_tersedia: List<String> = emptyList(),
    val warna_tersedia: List<WarnaTersedia> = emptyList(),
    val kebutuhan_yard_per_pcs: Map<String, Double> = emptyMap(),
    val harga_jual: Double? = null,
    val harga_jual_per_ukuran: Map<String, Double> = emptyMap(),
    val harga_jual_per_kanal: Map<String, Map<String, Double>> = emptyMap(),
    val harga_produksi: Double? = null,
    val harga_produksi_per_ukuran: Map<String, Double> = emptyMap(),
    val tarif_cutting: Double? = null,
    val tarif_jahit: Double? = null,
    val tarif_steam: Double? = null,
    val varian_penjualan: List<VarianPenjualan> = emptyList(),
    val aktif: Boolean = true
)

data class WarnaTersedia(
    val warna_id: String = "",
    val nama_warna: String = "",
    val kode_hex: String = ""
)

data class VarianPenjualan(
    val id: String = "",
    val nama_varian: String = "",
    val sku: String? = null,
    val harga_jual_mode: String? = null,
    val harga_jual_per_ukuran: Map<String, Double> = emptyMap(),
    val harga_jual_per_kanal: Map<String, Map<String, Double>> = emptyMap(),
    val harga_produksi_mode: String? = null,
    val harga_produksi_per_ukuran: Map<String, Double> = emptyMap(),
    val harga_jual: Double? = null,
    val harga_produksi: Double? = null,
    val komponen: List<KomponenVarianPenjualan> = emptyList(),
    val aktif: Boolean = true
)

data class KomponenVarianPenjualan(
    val tipe: String = "model_baju",
    val ref_id: String? = null,
    val model_hijab_id: String? = null,
    val stok_hijab_id: String? = null,
    val nama: String = "",
    val jumlah: Int = 1,
    val kelola_stok: Boolean = true,
    val stok_hijab_per_warna: Map<String, String> = emptyMap()
)

fun stokHijabIdUntukWarna(
    component: KomponenVarianPenjualan,
    warnaId: String? = null,
    namaWarna: String? = null
): String? {
    val mapping = component.stok_hijab_per_warna
    if (mapping.isNotEmpty()) {
        val normalizedName = namaWarna?.trim()?.lowercase()?.replace(Regex("[^a-z0-9]+"), "_")?.trim('_')
        listOf(warnaId, namaWarna?.trim(), normalizedName, "__tanpa_warna__", "*")
            .filterNotNull()
            .firstNotNullOfOrNull { mapping[it]?.takeIf(String::isNotBlank) }
            ?.let { return it }
    }
    return component.stok_hijab_id ?: component.ref_id
}

/** Resolve stok add-on mengikuti warna baju saat mapping eksplisit tidak diisi. */
fun resolveStokHijabIdUntukWarna(
    component: KomponenVarianPenjualan,
    warnaId: String? = null,
    namaWarna: String? = null,
    stokList: List<StokHijab>
): String? {
    if (!component.stok_hijab_per_warna.isNullOrEmpty()) {
        return stokHijabIdUntukWarna(component, warnaId, namaWarna)
    }
    component.stok_hijab_id?.takeIf(String::isNotBlank)?.let { return it }

    val candidates = if (!component.model_hijab_id.isNullOrBlank()) {
        stokList.filter { it.model_hijab_id == component.model_hijab_id }
    } else {
        stokList.filter { it.nama_hijab.equals(component.nama, ignoreCase = true) }
    }
    if (warnaId.isNullOrBlank() && namaWarna.isNullOrBlank()) {
        return candidates.singleOrNull()?.id
    }
    val normalizedColor = namaWarna.orEmpty().trim().lowercase()
    return candidates.firstOrNull { stock ->
        (!warnaId.isNullOrBlank() && stock.warna_id == warnaId) ||
            (normalizedColor.isNotBlank() && stock.nama_warna.orEmpty().trim().lowercase() == normalizedColor)
    }?.id ?: if (component.model_hijab_id.isNullOrBlank()) component.ref_id else null
}

fun getVarianPenjualan(model: ModelBaju): List<VarianPenjualan> {
    val regular = VarianPenjualan(
        id = "reguler_${model.id}",
        nama_varian = model.nama_model,
        komponen = listOf(
            KomponenVarianPenjualan(
                tipe = "model_baju",
                ref_id = model.stok_model_id ?: model.id,
                nama = model.nama_model,
                jumlah = 1,
                kelola_stok = true
            )
        ),
        aktif = true
    )
    val addOns = model.varian_penjualan.filter { variant ->
        variant.aktif && variant.komponen.any { it.tipe == "aksesori" }
    }
    return listOf(regular) + addOns
}

data class ModelHijab(
    val id: String = "",
    val nama_hijab: String = "",
    val foto_url: String? = null,
    val deskripsi: String? = null,
    val warna_tersedia: List<WarnaTersedia> = emptyList(),
    val harga_jual: Double? = null,
    val harga_jual_per_kanal: Map<String, Double> = emptyMap(),
    val harga_produksi: Double? = null,
    val tarif_steam: Double? = null,
    val aktif: Boolean = true
)
