package com.yoki.zarqaproduction.data.repository

import com.yoki.zarqaproduction.data.LiveCache
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.ModelHijab
import com.yoki.zarqaproduction.data.model.KomponenVarianPenjualan
import com.yoki.zarqaproduction.data.model.VarianPenjualan
import com.yoki.zarqaproduction.data.model.MasterKain
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.Warna
import com.yoki.zarqaproduction.data.model.WarnaTersedia
import com.yoki.zarqaproduction.data.model.canonicalUkuran
import com.yoki.zarqaproduction.data.model.ukuranOrderIndex
import kotlinx.coroutines.tasks.await
import timber.log.Timber

/**
 * Repository untuk master data yang dipakai oleh halaman admin:
 * - Warna (katalog warna)
 * - ModelBaju (katalog model)
 * - Karyawan (untuk pilih penugasan cutting/jahit)
 */
class MasterDataRepository {

    private val firestore = Firebase.firestore

    private fun Map<String, Any?>.numberOrNull(key: String): Double? {
        return when (val value = this[key]) {
            is Double -> value
            is Long -> value.toDouble()
            is Int -> value.toDouble()
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull()
            else -> null
        }
    }

    // ─── WARNA ──────────────────────────────────────────────────────────

    suspend fun listWarna(): Result<List<Warna>> = try {
        val snap = firestore.collection("warna").orderBy("nama_warna").let { LiveCache.get(it) }
        val list = snap.documents.map { doc ->
            Warna(
                id = doc.id,
                nama_warna = doc.getString("nama_warna") ?: "",
                kode_hex = doc.getString("kode_hex") ?: ""
            )
        }
        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar warna")
        Result.failure(e)
    }

    suspend fun listMasterKain(): Result<List<MasterKain>> = try {
        val snap = firestore.collection("master_kain").orderBy("nama_kain").let { LiveCache.get(it) }
        val list = snap.documents.map { doc ->
            MasterKain(
                id = doc.id,
                nama_kain = doc.getString("nama_kain") ?: "",
                nama_lower = doc.getString("nama_lower")
            )
        }.filter { it.nama_kain.isNotBlank() }
        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar master kain")
        Result.failure(e)
    }

    // ─── MODEL BAJU ─────────────────────────────────────────────────────

    suspend fun listModelBaju(aktifOnly: Boolean = true): Result<List<ModelBaju>> = try {
        // Keep the active filter index-free; sort after reading because Firestore
        // may require a composite index for whereEqualTo + orderBy.
        val ref = firestore.collection("model_baju")
        val snap = LiveCache.get(if (aktifOnly) ref.whereEqualTo("aktif", true) else ref)
        val list = snap.documents.map { doc ->
            val data = doc.data ?: emptyMap<String, Any?>()
            @Suppress("UNCHECKED_CAST")
            val ukuran = ((data["ukuran_tersedia"] as? List<*>) ?: emptyList<Any>())
                .filterIsInstance<String>()
                .map(::canonicalUkuran)
                .distinct()
                .sortedBy(::ukuranOrderIndex)
            @Suppress("UNCHECKED_CAST")
            val warnaRaw = (data["warna_tersedia"] as? List<Map<String, Any?>>) ?: emptyList()
            val warnas = warnaRaw.mapNotNull { w ->
                val id = w["warna_id"] as? String ?: return@mapNotNull null
                WarnaTersedia(
                    warna_id = id,
                    nama_warna = w["nama_warna"] as? String ?: "",
                    kode_hex = w["kode_hex"] as? String ?: ""
                )
            }
            @Suppress("UNCHECKED_CAST")
            val kebutuhanYardRaw = (data["kebutuhan_yard_per_pcs"] as? Map<String, Any?>) ?: emptyMap()
            val kebutuhanYard = kebutuhanYardRaw.mapNotNull { (ukuranKey, value) ->
                val number = when (value) {
                    is Double -> value
                    is Long -> value.toDouble()
                    is Int -> value.toDouble()
                    is Number -> value.toDouble()
                    is String -> value.toDoubleOrNull()
                    else -> null
                }
                if (number != null && number > 0.0) canonicalUkuran(ukuranKey) to number else null
            }.toMap()
            @Suppress("UNCHECKED_CAST")
            val hargaJualPerUkuranRaw = (data["harga_jual_per_ukuran"] as? Map<String, Any?>) ?: emptyMap()
            val hargaJualPerUkuran = hargaJualPerUkuranRaw.mapNotNull { (key, value) ->
                data.numberOrNullValue(value)?.let { canonicalUkuran(key) to it }
            }.toMap()
            @Suppress("UNCHECKED_CAST")
            val hargaJualPerKanal = parseChannelSizeMaps(data["harga_jual_per_kanal"])
            @Suppress("UNCHECKED_CAST")
            val hargaProduksiPerUkuranRaw = (data["harga_produksi_per_ukuran"] as? Map<String, Any?>) ?: emptyMap()
            val hargaProduksiPerUkuran = hargaProduksiPerUkuranRaw.mapNotNull { (key, value) ->
                data.numberOrNullValue(value)?.let { canonicalUkuran(key) to it }
            }.toMap()
            val variants = parseVariants(data["varian_penjualan"])
            ModelBaju(
                id = doc.id,
                nama_model = data["nama_model"] as? String ?: "",
                stok_model_id = data["stok_model_id"] as? String,
                foto_url = data["foto_url"] as? String,
                deskripsi = data["deskripsi"] as? String,
                ukuran_tersedia = ukuran,
                warna_tersedia = warnas,
                kebutuhan_yard_per_pcs = kebutuhanYard,
                harga_jual = data.numberOrNull("harga_jual"),
                harga_jual_per_ukuran = hargaJualPerUkuran,
                harga_jual_per_kanal = hargaJualPerKanal,
                harga_produksi = data.numberOrNull("harga_produksi"),
                harga_produksi_per_ukuran = hargaProduksiPerUkuran,
                tarif_cutting = data.numberOrNull("tarif_cutting"),
                tarif_jahit = data.numberOrNull("tarif_jahit"),
                tarif_steam = data.numberOrNull("tarif_steam"),
                varian_penjualan = variants,
                aktif = data["aktif"] as? Boolean ?: true
            )
        }.sortedBy { it.nama_model }
        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar model baju")
        Result.failure(e)
    }

    private fun Map<String, Any?>.numberOrNullValue(value: Any?): Double? = when (value) {
        is Double -> value
        is Long -> value.toDouble()
        is Int -> value.toDouble()
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    }

    private fun parseVariants(raw: Any?): List<VarianPenjualan> {
        return (raw as? List<*>)?.mapNotNull { value ->
            val variant = value as? Map<*, *> ?: return@mapNotNull null
            val components = (variant["komponen"] as? List<*>)?.mapNotNull { componentValue ->
                val component = componentValue as? Map<*, *> ?: return@mapNotNull null
                @Suppress("UNCHECKED_CAST")
                val mapping = (component["stok_hijab_per_warna"] as? Map<*, *>)
                    ?.mapNotNull { (key, item) ->
                        if (key is String && item is String) key to item else null
                    }?.toMap().orEmpty()
                KomponenVarianPenjualan(
                    tipe = component["tipe"] as? String ?: "model_baju",
                    ref_id = component["ref_id"] as? String,
                    model_hijab_id = component["model_hijab_id"] as? String,
                    stok_hijab_id = component["stok_hijab_id"] as? String,
                    nama = component["nama"] as? String ?: "",
                    jumlah = numberOrInt(component["jumlah"]).coerceAtLeast(1),
                    kelola_stok = component["kelola_stok"] as? Boolean ?: true,
                    stok_hijab_per_warna = mapping
                )
            }.orEmpty()
            VarianPenjualan(
                id = variant["id"] as? String ?: return@mapNotNull null,
                nama_varian = variant["nama_varian"] as? String ?: "",
                sku = variant["sku"] as? String,
                harga_jual_mode = variant["harga_jual_mode"] as? String,
                harga_jual_per_ukuran = parseSizeMap(variant["harga_jual_per_ukuran"]),
                harga_jual_per_kanal = parseChannelSizeMaps(variant["harga_jual_per_kanal"]),
                harga_produksi_mode = variant["harga_produksi_mode"] as? String,
                harga_produksi_per_ukuran = parseSizeMap(variant["harga_produksi_per_ukuran"]),
                harga_jual = numberOrDouble(variant["harga_jual"]),
                harga_produksi = numberOrDouble(variant["harga_produksi"]),
                komponen = components,
                aktif = variant["aktif"] as? Boolean ?: true
            )
        }.orEmpty().filter { it.aktif }
    }

    private fun numberOrInt(value: Any?): Int = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: 0
        else -> 0
    }

    private fun numberOrDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    }

    private fun parseSizeMap(raw: Any?): Map<String, Double> =
        (raw as? Map<*, *>).orEmpty().mapNotNull { (key, value) ->
            if (key !is String) return@mapNotNull null
            numberOrDouble(value)?.let { canonicalUkuran(key) to it }
        }.toMap()

    private fun parseChannelSizeMaps(raw: Any?): Map<String, Map<String, Double>> =
        (raw as? Map<*, *>).orEmpty().mapNotNull { (channelKey, value) ->
            if (channelKey !is String) return@mapNotNull null
            val sizes = parseSizeMap(value)
            channelKey to sizes
        }.toMap()

    suspend fun listModelHijab(aktifOnly: Boolean = true): Result<List<ModelHijab>> = try {
        val ref = firestore.collection("model_hijab")
        val snap = LiveCache.get(if (aktifOnly) ref.whereEqualTo("aktif", true) else ref)
        val list = snap.documents.map { doc ->
            val data = doc.data ?: emptyMap<String, Any?>()
            @Suppress("UNCHECKED_CAST")
            val warnaRaw = (data["warna_tersedia"] as? List<Map<String, Any?>>).orEmpty()
            ModelHijab(
                id = doc.id,
                nama_hijab = data["nama_hijab"] as? String ?: "",
                foto_url = data["foto_url"] as? String,
                deskripsi = data["deskripsi"] as? String,
                warna_tersedia = warnaRaw.mapNotNull { warna ->
                    val warnaId = warna["warna_id"] as? String ?: return@mapNotNull null
                    WarnaTersedia(
                        warna_id = warnaId,
                        nama_warna = warna["nama_warna"] as? String ?: "",
                        kode_hex = warna["kode_hex"] as? String ?: ""
                    )
                },
                harga_jual = data.numberOrNull("harga_jual"),
                harga_jual_per_kanal = parseNumberMap(data["harga_jual_per_kanal"]),
                harga_produksi = data.numberOrNull("harga_produksi"),
                tarif_steam = data.numberOrNull("tarif_steam"),
                aktif = data["aktif"] as? Boolean ?: true
            )
        }.filter { it.nama_hijab.isNotBlank() }.sortedBy { it.nama_hijab }
        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar model hijab")
        Result.failure(e)
    }

    private fun parseNumberMap(raw: Any?): Map<String, Double> =
        (raw as? Map<*, *>).orEmpty().mapNotNull { (key, value) ->
            if (key !is String) return@mapNotNull null
            numberOrDouble(value)?.let { key to it }
        }.toMap()

    // ─── KARYAWAN ───────────────────────────────────────────────────────

    // ─── KARYAWAN ───────────────────────────────────────────────────────

    suspend fun listKaryawanByRole(role: String): Result<List<UserProfile>> = try {
        // Query tanpa orderBy untuk menghindari error 'requires an index' di Firestore
        val snap = LiveCache.get(firestore.collection("users").whereEqualTo("role", role))

        val docs = if (snap.isEmpty && role == "kepala_cutting") {
            // Fallback jika query role 'kepala_cutting' kosong, cari role 'cutting' atau 'operator_cutting'
            val allSnap = LiveCache.get(firestore.collection("users"))
            allSnap.documents.filter { doc ->
                val r = (doc.getString("role") ?: "").lowercase()
                r == "kepala_cutting" || r == "cutting" || r == "operator_cutting"
            }
        } else {
            snap.documents
        }

        val list = docs.map { doc ->
            UserProfile(
                uid = doc.id,
                name = doc.getString("name") ?: doc.getString("nama") ?: doc.getString("username") ?: doc.id,
                email = doc.getString("email") ?: "",
                role = doc.getString("role") ?: "",
                tipe_akun = doc.getString("tipe_akun") ?: "permanent"
            )
        }.sortedBy { it.name }

        Result.success(list)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil daftar karyawan role=$role, mencoba fallback fetch all users")
        try {
            val allSnap = LiveCache.get(firestore.collection("users"))
            val list = allSnap.documents.mapNotNull { doc ->
                val r = (doc.getString("role") ?: "").lowercase()
                val targetRole = role.lowercase()
                if (r == targetRole || (targetRole == "kepala_cutting" && (r == "cutting" || r == "operator_cutting"))) {
                    UserProfile(
                        uid = doc.id,
                        name = doc.getString("name") ?: doc.getString("nama") ?: doc.getString("username") ?: doc.id,
                        email = doc.getString("email") ?: "",
                        role = doc.getString("role") ?: "",
                        tipe_akun = doc.getString("tipe_akun") ?: "permanent"
                    )
                } else null
            }.sortedBy { it.name }
            Result.success(list)
        } catch (err: Exception) {
            Timber.e(err, "Fallback fetch all users juga gagal")
            Result.failure(err)
        }
    }
}
