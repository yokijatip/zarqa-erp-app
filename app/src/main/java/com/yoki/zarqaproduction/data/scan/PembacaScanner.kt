package com.yoki.zarqaproduction.data.scan

import android.view.KeyEvent

/**
 * Scanner OTG/Bluetooth terbaca sebagai keyboard: mengetik kode lalu Enter.
 * Tombolnya ditangkap sebelum sampai ke layar, supaya Enter tidak menekan tombol yang sedang fokus.
 */
class PembacaScanner(private val onKode: (String) -> Unit) {
    private val ketikan = StringBuilder()

    /** `true` = tombol ini milik scanner, jangan diteruskan. */
    fun terima(event: KeyEvent): Boolean {
        if (event.flags and KeyEvent.FLAG_SOFT_KEYBOARD != 0) return false
        val akhir = event.keyCode == KeyEvent.KEYCODE_ENTER || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        val huruf = event.unicodeChar
        if (!akhir && huruf < 32) return false
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return true
        if (!akhir) {
            ketikan.append(huruf.toChar())
        } else if (ketikan.isNotBlank()) {
            onKode(ketikan.toString())
            ketikan.clear()
        }
        return true
    }
}
