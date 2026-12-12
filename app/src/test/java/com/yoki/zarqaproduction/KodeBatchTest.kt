package com.yoki.zarqaproduction

import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.kodeDasar
import java.util.GregorianCalendar
import org.junit.Assert.assertEquals
import org.junit.Test

/** Kasus yang sama dengan `kode-batch.test.ts` di repo web. */
class KodeBatchTest {
    private val tanggal = GregorianCalendar(2026, 11, 13).time

    @Test
    fun samaDenganWeb() {
        assertEquals(
            "GAIS-131226-HIT-SM",
            kodeDasar("Gamis Aisyah", "Hitam", false, listOf(DetailUkuran("S/M", 5)), tanggal)
        )
        assertEquals(
            "AMIR-131226-BDO-SM+LXL",
            kodeDasar(
                "Amira", "Biru Dongker", false,
                listOf(DetailUkuran("XS", 0), DetailUkuran("M", 2), DetailUkuran("L/XL", 3)), tanggal
            )
        )
        assertEquals("GAIS-131226-HIT", kodeDasar("Gamis Aisyah", "Hitam", true, emptyList(), tanggal))
    }
}
