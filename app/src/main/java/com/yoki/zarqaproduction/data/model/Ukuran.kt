package com.yoki.zarqaproduction.data.model

/** Ukuran kanonis yang dipakai kontrak Firestore web dan Android. */
val UKURAN_ORDER = listOf("XS", "S/M", "L/XL", "XXL")

fun canonicalUkuran(value: String): String = when (value.trim().uppercase()) {
    // M/S is retained as a legacy alias because older Firestore documents use it.
    "S", "M", "M/S", "S/M" -> "S/M"
    "L", "XL", "L/XL" -> "L/XL"
    "XS" -> "XS"
    "XXL" -> "XXL"
    else -> value.trim()
}

fun ukuranAliases(value: String): List<String> = when (canonicalUkuran(value)) {
    "S/M" -> listOf("S/M", "M/S", "M", "S")
    "L/XL" -> listOf("L/XL", "L", "XL")
    else -> listOf(canonicalUkuran(value))
}

fun ukuranOrderIndex(value: String): Int = UKURAN_ORDER.indexOf(canonicalUkuran(value)).let {
    if (it < 0) UKURAN_ORDER.size else it
}
