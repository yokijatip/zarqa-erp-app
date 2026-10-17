package com.yoki.zarqaproduction.data.model

/** Menyamakan role lama/varian penulisan dengan role yang dipakai aplikasi. */
fun normalizeUserRole(raw: String): String {
    val role = raw.trim().lowercase().replace('-', '_').replace(' ', '_')
    return when (role) {
        "cutting", "operator_cutting" -> "kepala_cutting"
        "jahit", "operator_jahit" -> "kepala_jahit"
        "steam", "operator_steam" -> "kepala_steam"
        "gudang", "warehouse", "admin" -> "admin_gudang"
        else -> role
    }
}

fun userRoleLabel(role: String): String = when (normalizeUserRole(role)) {
    "kepala_cutting" -> "Kepala Cutting"
    "kepala_jahit" -> "Kepala Jahit"
    "kepala_steam" -> "Kepala Steam"
    "admin_gudang" -> "Admin Gudang"
    "admin_hr" -> "Admin HR"
    "admin_keuangan" -> "Admin Keuangan"
    "owner" -> "Owner"
    "developer" -> "Developer"
    "staff" -> "Staff"
    else -> role.trim().ifBlank { "Pengguna" }
}
