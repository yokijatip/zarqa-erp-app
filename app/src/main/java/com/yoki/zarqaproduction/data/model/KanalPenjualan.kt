package com.yoki.zarqaproduction.data.model

data class KanalPenjualan(
    val id: String = "",
    val nama: String = "",
    val biaya_admin_persen: Double = 0.0,
    val aktif: Boolean = true,
    val bawaan: Boolean = false
)

val DEFAULT_KANAL_PENJUALAN = listOf(
    KanalPenjualan("gudang_central", "Gudang Central", bawaan = true),
    KanalPenjualan("shopee", "Shopee", bawaan = true),
    KanalPenjualan("tiktok", "TikTok", bawaan = true),
    KanalPenjualan("lazada", "Lazada", bawaan = true),
    KanalPenjualan("tokopedia", "Tokopedia", bawaan = true),
    KanalPenjualan("web_ecommerce", "Web E-Commerce", bawaan = true)
)

fun normalizeChannelKey(value: String): String = value.trim()
    .lowercase()
    .replace(Regex("[^a-z0-9]+"), "_")
    .trim('_')

fun channelIdForName(value: String?, channels: List<KanalPenjualan>): String? {
    if (value.isNullOrBlank()) return null
    val key = normalizeChannelKey(value)
    return channels.firstOrNull { it.id == value || normalizeChannelKey(it.nama) == key }?.id
}

fun adminFeeForChannel(channels: List<KanalPenjualan>, value: String?): Double {
    val id = channelIdForName(value, channels)
    return channels.firstOrNull { it.id == id }?.biaya_admin_persen ?: 0.0
}

fun netSalesValue(gross: Double, feePercent: Double): Double =
    (gross * (1.0 - feePercent.coerceIn(0.0, 100.0) / 100.0)).coerceAtLeast(0.0)
