package com.yoki.zarqaproduction

import com.yoki.zarqaproduction.data.model.KanalPenjualan
import com.yoki.zarqaproduction.data.scan.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kasus yang sama dengan `src/lib/scan/scan.test.ts` di repo web. */
class ScanKeluarTest {
    private val komponen = listOf(
        dok("tipe" to "model_baju", "ref_id" to "luna", "nama" to "Luna", "jumlah" to 1L, "kelola_stok" to true),
        dok("tipe" to "aksesori", "nama" to "Pashmina", "model_hijab_id" to "pas", "jumlah" to 1L, "kelola_stok" to true,
            "stok_hijab_per_warna" to mapOf("w1" to "pas-hitam"))
    )
    private val varianSet = dok("id" to "set", "nama_varian" to "Luna Set", "aktif" to true, "komponen" to komponen)
    private val luna = dok("id" to "luna", "nama_model" to "Luna", "aktif" to true, "harga_jual" to 100L, "harga_produksi" to 50L,
        "varian_penjualan" to listOf(varianSet))
    private val pashmina = dok("id" to "pas", "nama_hijab" to "Pashmina", "harga_jual" to 30L, "harga_produksi" to 20L)
    private val kodeBaju = KodeBarang("LUNA-HIT-SM", "baju", "luna", "Luna", "w1", "Hitam", "#000", "S/M")
    private val kodeHijab = KodeBarang("HJB-PASH-MER", "hijab", "pas", "Pashmina", nama_warna = "Merah", stok_hijab_id = "pas-merah")
    private val baju = itemBaju(kodeBaju, luna)
    private val set = itemSet(kodeBaju, kodeHijab, luna, emptyList(), pashmina)
    private val shopee = listOf(KanalPenjualan("shopee", "Shopee", 10.0))

    private fun baris(id: String = "1", status: StatusScan = StatusScan.OK, jenis: String? = "baju", hijab: KodeBarang? = null) =
        BarisScan(id, 0, status, "", jenis = jenis, tujuan = "Shopee", keluar = DataKeluar("d", kodeBaju, hijab, baju))

    private fun pcs(items: List<Dok>) = items.map { it.bulat("total_pcs") }
    private fun hargaJual(item: Dok) = item.daftar("detail_keluar")[0].angka("harga_jual")

    @Test
    fun hijabHanyaMenempelKeBajuTepatSebelumnya() {
        assertEquals("a", bajuUntukHijab(listOf(baris("a")), "Shopee")?.id)
        assertNull(bajuUntukHijab(listOf(baris()), "TikTok"))
        assertNull(bajuUntukHijab(listOf(baris(hijab = kodeHijab)), "Shopee"))
        assertNull(bajuUntukHijab(listOf(baris(jenis = "hijab"), baris()), "Shopee"))
        assertNull(bajuUntukHijab(emptyList(), "Shopee"))
    }

    @Test
    fun scanGagalMemutusPasanganKecualiHijab() {
        assertEquals("a", bajuUntukHijab(listOf(baris(status = StatusScan.GAGAL, jenis = "hijab"), baris("a")), "Shopee")?.id)
        assertNull(bajuUntukHijab(listOf(baris(status = StatusScan.GAGAL), baris()), "Shopee"))
        assertNull(bajuUntukHijab(listOf(baris(status = StatusScan.GAGAL, jenis = null), baris()), "Shopee"))
        assertEquals("a", bajuUntukHijab(listOf(baris(status = StatusScan.BATAL), baris("a")), "Shopee")?.id)
    }

    @Test
    fun setMemakaiHijabYangDiScan() {
        val aksesori = set.daftar("komponen_varian").first { it["tipe"] == "aksesori" }
        assertEquals("pas-merah", aksesori["stok_hijab_id"])
        assertFalse("stok_hijab_per_warna" in aksesori)
        assertEquals(70.0, set.daftar("detail_keluar")[0].angka("harga_produksi"))
        val tanpaSet = assertThrows(IllegalStateException::class.java) {
            itemSet(kodeBaju, kodeHijab, luna - "varian_penjualan", emptyList(), pashmina)
        }
        assertTrue(tanpaSet.message!!.contains("tidak punya varian set"))
    }

    @Test
    fun setDariModelPenumpang() {
        val paket = luna + mapOf("id" to "paket", "nama_model" to "Luna Paket", "stok_model_id" to "luna")
        val item = itemSet(kodeBaju, kodeHijab, luna - "varian_penjualan", listOf(paket), pashmina)
        assertEquals(listOf("paket", "luna"), listOf(item["model_id"], item["stok_model_id"]))
        assertThrows(IllegalStateException::class.java) { itemSet(kodeBaju, kodeHijab, luna - "varian_penjualan", listOf(paket, paket), pashmina) }
    }

    @Test
    fun hargaMengikutiKanalDanVarian() {
        val detail = hargaiItem(baju, "Shopee", shopee, luna, luna, null).daftar("detail_keluar")[0]
        assertEquals(listOf(100.0, 90.0, 10.0), listOf("harga_jual", "harga_jual_bersih", "biaya_admin_persen").map { detail.angka(it) })
        assertEquals(130.0, hargaJual(hargaiItem(set, "Shopee", shopee, luna, luna, pashmina)))

        val perKanal = luna + ("harga_jual_per_kanal" to mapOf("shopee" to mapOf("M" to 120L)))
        assertEquals(120.0, hargaJual(hargaiItem(baju, "Shopee", shopee, perKanal, perKanal, null)))
        val custom = luna + ("varian_penjualan" to listOf(varianSet + ("harga_jual" to 200L)))
        assertEquals(200.0, hargaJual(hargaiItem(set, "Shopee", shopee, custom, custom, pashmina)))

        val hijab = hargaiItem(itemHijab(kodeHijab, pashmina), "Shopee", shopee, null, null, pashmina + ("harga_jual_per_kanal" to mapOf("shopee" to 40L)))
        assertEquals(listOf(40.0, 36.0), listOf(hijab.angka("harga_jual_per_pcs"), hijab.angka("harga_jual_bersih_per_pcs")))
    }

    @Test
    fun selisihStokBajuDanHijab() {
        assertEquals(-1 to emptyMap<String, Int>(), selisihStok(null, baju))
        assertEquals(0 to mapOf("pas-merah" to -1), selisihStok(baju, set))
        assertEquals(1 to mapOf("pas-merah" to 1), selisihStok(set, null))
        assertEquals(0 to mapOf("pas-merah" to -1), selisihStok(null, itemHijab(kodeHijab, pashmina)))
    }

    @Test
    fun barangSamaDigabungHargaBedaDipisah() {
        val lain = itemBaju(kodeBaju.copy(ukuran = "L/XL"), luna)
        var items = listOf(baju, baju, lain, set).fold(emptyList(), ::tambahPcs)
        assertEquals(listOf(3, 1), pcs(items))
        val mahal = baju + ("detail_keluar" to listOf(baju.daftar("detail_keluar")[0] + ("harga_jual" to 999)))
        items = tambahPcs(items, mahal)
        assertEquals(3, items.size)
        items = kurangiPcs(items, mahal).first
        items = kurangiPcs(items, baju).first
        assertEquals(listOf(2, 1), pcs(items))
    }

    @Test
    fun batalTidakBisaDuaKali() {
        val kosong = kurangiPcs(listOf(baju), baju).first
        assertTrue(kosong.isEmpty())
        assertThrows(IllegalStateException::class.java) { kurangiPcs(kosong, baju) }
    }

    @Test
    fun lotKembaliHanyaKalauPcsItuBerlot() {
        val lot = dok("batch_id" to "b1", "jumlah_pcs" to 1)
        val berlot = baju + ("detail_keluar" to listOf(baju.daftar("detail_keluar")[0] + ("sumber" to listOf(lot))))
        val (sisa, pertama) = kurangiPcs(tambahPcs(listOf(berlot), baju), baju)
        assertNull(pertama)
        assertEquals(lot, kurangiPcs(sisa, baju).second)
    }

    @Test
    fun lotDiambilDariYangTertua() {
        val a = dok("batch_id" to "a", "jumlah_pcs" to 2)
        val b = dok("batch_id" to "b", "jumlah_pcs" to 1)
        val (diambil, sisa) = ambilSatuLot(listOf(a, b))
        assertEquals("a", diambil!!["batch_id"])
        assertEquals(listOf(1, 1), sisa.map { it.bulat("jumlah_pcs") })
        assertEquals(listOf(b), ambilSatuLot(sisa).second)
        assertNull(ambilSatuLot(emptyList()).first)
        assertEquals(listOf(a + ("jumlah_pcs" to 3)), gabungLot(listOf(a), a + ("jumlah_pcs" to 1)))
    }
}
