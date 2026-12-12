package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp

data class RiwayatProses(
    val id: String = "",
    val tipe: String? = null,
    val status_dari: String = "",
    val status_ke: String = "",
    val updated_by_uid: String = "",
    val updated_by_nama: String = "",
    val pcs_berhasil: Int = 0,
    val pcs_reject: Int = 0,
    val detail_ukuran: List<DetailUkuran> = emptyList(),
    val detail_reject: List<DetailUkuran> = emptyList(),
    val detail_reject_ukuran: List<DetailUkuran> = emptyList(),
    val catatan: String? = null,
    val timestamp: Timestamp? = null,
    val reject_attribusi: RejectAttribusi? = null
)
