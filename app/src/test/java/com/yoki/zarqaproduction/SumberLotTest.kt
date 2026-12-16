package com.yoki.zarqaproduction

import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.Penugasan
import com.yoki.zarqaproduction.data.model.PenugasanWorker
import com.yoki.zarqaproduction.data.model.SumberCutting
import com.yoki.zarqaproduction.data.model.lotProduksi
import org.junit.Assert.assertEquals
import org.junit.Test

class SumberLotTest {
    private val andi = Penugasan(cutting = PenugasanWorker(uid = "a", nama = "Andi"))
    private val budi = Penugasan(cutting = PenugasanWorker(uid = "b", nama = "Budi"))
    private val batch = BatchProduksi(
        id = "x",
        penugasan = budi,
        sumber_cutting = listOf(
            SumberCutting(batch_id = "c1", ukuran = "XS", jumlah_pcs = 1, penugasan = budi),
            SumberCutting(batch_id = "c2", ukuran = "XS", jumlah_pcs = 2, penugasan = andi)
        )
    )

    private fun ringkas(jumlah: Int, sisa: Int) = lotProduksi(batch, "XS", jumlah, sisa)
        .map { "${it.penugasan?.cutting?.nama}:${it.jumlah_pcs}" }

    @Test
    fun pcsDibagiKeTukangCuttingAsalnya() {
        assertEquals(listOf("Budi:1", "Andi:2"), ringkas(3, 3))
    }

    @Test
    fun setoranParsialMelanjutkanAntrean() {
        assertEquals(listOf("Budi:1"), ringkas(1, 3))
        assertEquals(listOf("Andi:2"), ringkas(2, 2))
    }
}
