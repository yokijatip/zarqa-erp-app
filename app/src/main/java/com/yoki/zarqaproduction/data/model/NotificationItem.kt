package com.yoki.zarqaproduction.data.model

import com.google.firebase.Timestamp

data class NotificationItem(
    val id: String = "",
    val judul: String = "",
    val pesan: String = "",
    val dibaca: Boolean = false,
    val createdAt: Timestamp? = null,
)
