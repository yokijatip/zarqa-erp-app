package com.yoki.zarqaproduction

import com.yoki.zarqaproduction.data.model.KejadianKerja
import com.yoki.zarqaproduction.data.model.PembayaranPeriode
import com.yoki.zarqaproduction.data.model.buangPencatatanGanda
import com.yoki.zarqaproduction.data.model.tahapKerja
import com.yoki.zarqaproduction.data.model.tercakupPembayaran
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GajiTest {
    private fun tgl(hari: Int) = Instant.parse("2026-12-%02dT05:00:00Z".format(hari))

    @Test
    fun pekerjaanSetelahGajianBelumDibayar() {
        val bulanIni = PembayaranPeriode(tgl(1), tgl(31), dibuat = tgl(15))
        assertTrue(tercakupPembayaran(tgl(14), bulanIni))
        assertTrue(tercakupPembayaran(tgl(15), bulanIni))
        assertFalse(tercakupPembayaran(tgl(16), bulanIni))
    }

    @Test
    fun pekerjaanSaatHalamanGajiTerbukaBelumDibayar() {
        val slip = PembayaranPeriode(tgl(1), tgl(31), dibuat = tgl(15), dihitungSampai = tgl(13))
        assertTrue(tercakupPembayaran(tgl(13), slip))
        assertFalse(tercakupPembayaran(tgl(14), slip))
    }

    @Test
    fun batasPeriodeTetapBerlaku() {
        val p = PembayaranPeriode(tgl(5), tgl(10), dibuat = tgl(20))
        assertFalse(tercakupPembayaran(tgl(4), p))
        assertFalse(tercakupPembayaran(tgl(11), p))
        assertTrue(tercakupPembayaran(tgl(7), p.copy(dibuat = null)))
    }

    @Test
    fun periodeSemuaVersiLamaMencakupPekerjaanSebelumnya() {
        val semua = PembayaranPeriode(tgl(10), tgl(10), dibuat = tgl(10))
        assertTrue(tercakupPembayaran(tgl(2), semua))
        assertFalse(tercakupPembayaran(tgl(11), semua))
    }

    @Test
    fun tahapDariStatus() {
        assertEquals("JAHIT_DONE", tahapKerja("status_update", "JAHIT_IN_PROGRESS", "COMPLETED"))
        assertEquals("STEAM_DONE", tahapKerja("setor_proses", "STEAM_IN_PROGRESS", "STEAM_IN_PROGRESS"))
        assertEquals("CUTTING_DONE", tahapKerja(null, "CUTTING_IN_PROGRESS", "CUTTING_DONE"))
        assertNull(tahapKerja("edit_kuantitas", "JAHIT_DONE", "JAHIT_DONE"))
        assertNull(tahapKerja("status_update", "CUTTING_DONE", "CUTTING_DONE"))
        assertNull(tahapKerja("status_update", "JAHIT_DONE", "COMPLETED"))
        assertNull(tahapKerja("status_update", "JAHIT_DONE", "STEAM_IN_PROGRESS"))
        assertNull(tahapKerja("setor_proses", "JAHIT_IN_PROGRESS", "JAHIT_IN_PROGRESS"))
    }

    @Test
    fun completedTidakDihitungDuaKali() {
        val jahit = KejadianKerja("a", "JAHIT_IN_PROGRESS", "JAHIT_DONE", "u", 5)
        val ulang = KejadianKerja("a", "JAHIT_DONE", "COMPLETED", "admin", 5)
        val langsung = KejadianKerja("b", "JAHIT_IN_PROGRESS", "COMPLETED", "u", 3)
        val steam = KejadianKerja("c", "STEAM_IN_PROGRESS", "STEAM_DONE", "s", 4)
        val steamUlang = KejadianKerja("c", "STEAM_DONE", "COMPLETED", "s", 4)
        assertEquals(
            listOf(jahit, langsung, steam),
            buangPencatatanGanda(listOf(jahit, ulang, langsung, steam, steamUlang)) { it }
        )
    }
}
