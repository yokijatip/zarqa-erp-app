package com.yoki.zarqaproduction.data.repository

import com.google.firebase.firestore.DocumentSnapshot
import com.yoki.zarqaproduction.data.LiveCache
import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.Timestamp
import com.google.firebase.firestore.firestore
import com.yoki.zarqaproduction.data.model.PekerjaanSteam
import com.yoki.zarqaproduction.data.model.PembayaranPeriode
import com.yoki.zarqaproduction.data.model.SteamDashboard
import com.yoki.zarqaproduction.data.model.SteamDay
import com.yoki.zarqaproduction.data.model.tercakupPembayaran
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Date

class PekerjaanSteamRepository {

    private val firestore = Firebase.firestore

    suspend fun listByUser(uid: String): Result<List<PekerjaanSteam>> = try {
        val snapshot = LiveCache.get(firestore.collection("pekerjaan_steam").whereEqualTo("uid", uid))

        Result.success(snapshot.documents.mapNotNull { document ->
            val data = document.data ?: return@mapNotNull null
            PekerjaanSteam(
                id = document.id,
                uid = data["uid"] as? String ?: uid,
                nama = data["nama"] as? String ?: "",
                jenis_produk = data["jenis_produk"] as? String ?: "baju",
                model_id = data["model_id"] as? String ?: "",
                nama_model = data["nama_model"] as? String ?: "",
                warna_id = data["warna_id"] as? String,
                nama_warna = data["nama_warna"] as? String,
                kode_hex_warna = data["kode_hex_warna"] as? String,
                ukuran = data["ukuran"] as? String ?: "All Size",
                pcs = numberAsInt(data["pcs"]),
                tarif_steam_snapshot = numberAsDouble(data["tarif_steam_snapshot"]),
                catatan = data["catatan"] as? String,
                timestamp = document.getTimestamp("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }.sortedByDescending { it.timestamp?.seconds ?: 0L })
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengambil pekerjaan Steam")
        Result.failure(e)
    }

    suspend fun add(
        isHijab: Boolean,
        modelId: String,
        modelName: String,
        warnaId: String?,
        warnaName: String?,
        warnaHex: String?,
        ukuran: String,
        pcs: Int,
        tarifSteam: Double?,
        catatan: String?,
        uid: String,
        nama: String
    ): Result<Unit> = try {
        require(modelId.isNotBlank()) { "Model wajib dipilih" }
        require(pcs > 0) { "Jumlah pcs harus lebih dari 0" }

        val values = hashMapOf<String, Any?>(
            "uid" to uid,
            "nama" to nama,
            "jenis_produk" to if (isHijab) "hijab" else "baju",
            "model_id" to modelId,
            "nama_model" to modelName,
            "ukuran" to ukuran.ifBlank { "All Size" },
            "pcs" to pcs,
            "timestamp" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (isHijab) values["model_hijab_id"] = modelId
        if (!warnaId.isNullOrBlank()) values["warna_id"] = warnaId
        if (!warnaName.isNullOrBlank()) values["nama_warna"] = warnaName
        if (!warnaHex.isNullOrBlank()) values["kode_hex_warna"] = warnaHex
        if (tarifSteam != null && tarifSteam > 0) values["tarif_steam_snapshot"] = tarifSteam
        if (!catatan.isNullOrBlank()) values["catatan"] = catatan.trim()

        firestore.collection("pekerjaan_steam").add(values).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Timber.e(e, "Gagal menyimpan pekerjaan Steam")
        Result.failure(e)
    }

    suspend fun update(
        jobId: String,
        isHijab: Boolean,
        modelId: String,
        modelName: String,
        warnaId: String?,
        warnaName: String?,
        warnaHex: String?,
        ukuran: String,
        pcs: Int,
        tarifSteam: Double?,
        catatan: String?
    ): Result<Unit> = try {
        require(jobId.isNotBlank()) { "Pekerjaan tidak valid" }
        require(modelId.isNotBlank()) { "Model wajib dipilih" }
        require(pcs > 0) { "Jumlah pcs harus lebih dari 0" }

        val values = hashMapOf<String, Any>(
            "jenis_produk" to if (isHijab) "hijab" else "baju",
            "model_hijab_id" to if (isHijab) modelId else FieldValue.delete(),
            "model_id" to modelId,
            "nama_model" to modelName,
            "ukuran" to ukuran.ifBlank { "All Size" },
            "pcs" to pcs,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        values["warna_id"] = warnaId?.takeIf { it.isNotBlank() }?.let { it } ?: FieldValue.delete()
        values["nama_warna"] = warnaName?.takeIf { it.isNotBlank() }?.let { it } ?: FieldValue.delete()
        values["kode_hex_warna"] = warnaHex?.takeIf { it.isNotBlank() }?.let { it } ?: FieldValue.delete()
        values["catatan"] = catatan?.trim()?.takeIf { it.isNotBlank() }?.let { it } ?: FieldValue.delete()
        values["tarif_steam_snapshot"] = if (tarifSteam != null && tarifSteam > 0) tarifSteam else FieldValue.delete()

        firestore.collection("pekerjaan_steam").document(jobId).update(values).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Timber.e(e, "Gagal mengubah pekerjaan Steam")
        Result.failure(e)
    }

    suspend fun dashboardByUser(uid: String, now: Instant = Instant.now()): Result<SteamDashboard> = try {
        val jobs = isiTarifKosong(listByUser(uid).getOrThrow())
        val payments = LiveCache.get(firestore.collection("pembayaran_gaji").whereEqualTo("karyawan_uid", uid))
            .documents
            .filter { document ->
                val divisi = document.getString("divisi").orEmpty()
                divisi.isBlank() || divisi.contains("steam", ignoreCase = true)
            }
            .mapNotNull { document ->
                val start = parseInstant(document.get("periode_start")) ?: return@mapNotNull null
                val end = parseInstant(document.get("periode_end")) ?: return@mapNotNull null
                PembayaranPeriode(
                    start, end, document.getTimestamp("created_at")?.toDate()?.toInstant(),
                    parseInstant(document.get("dihitung_sampai"))
                )
            }

        val zone = ZoneId.systemDefault()
        val today = now.atZone(zone).toLocalDate()
        // Samakan dengan periode web: minggu berjalan dimulai hari Minggu.
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).atStartOfDay(zone).toInstant()
        val monthStart = today.withDayOfMonth(1).atStartOfDay(zone).toInstant()
        val nextWeek = weekStart.plusSeconds(7 * 24 * 60 * 60)
        val nextMonth = monthStart.atZone(zone).toLocalDate().plusMonths(1).atStartOfDay(zone).toInstant()

        fun instant(job: PekerjaanSteam): Instant? = job.timestamp?.toDate()?.toInstant()
        fun earnings(items: List<PekerjaanSteam>): Double = items.sumOf {
            it.pcs * (it.tarif_steam_snapshot ?: 0.0)
        }
        fun inRange(job: PekerjaanSteam, start: Instant, endExclusive: Instant): Boolean {
            val time = instant(job) ?: return false
            return !time.isBefore(start) && time.isBefore(endExclusive)
        }
        fun isPaid(job: PekerjaanSteam): Boolean {
            val time = instant(job) ?: return false
            return payments.any { tercakupPembayaran(time, it) }
        }

        val todayJobs = jobs.filter { instant(it)?.atZone(zone)?.toLocalDate() == today }
        val days = jobs.mapNotNull { job -> instant(job)?.let { it.atZone(zone).toLocalDate() to job } }
            .groupBy({ it.first }, { it.second })
            .map { (date, list) -> SteamDay(date, list.sumOf { it.pcs }, earnings(list)) }
            .sortedByDescending { it.date }

        val weekJobs = jobs.filter { inRange(it, weekStart, nextWeek) }
        val monthJobs = jobs.filter { inRange(it, monthStart, nextMonth) }
        val unpaidJobs = jobs.filterNot(::isPaid)

        Result.success(
            SteamDashboard(
                todayPcs = todayJobs.sumOf { it.pcs },
                todayEarnings = earnings(todayJobs),
                totalPcs = jobs.sumOf { it.pcs },
                totalEarnings = earnings(jobs),
                unpricedPcs = jobs.filter { (it.tarif_steam_snapshot ?: 0.0) <= 0.0 }.sumOf { it.pcs },
                days = days,
                weekJobs = weekJobs,
                monthJobs = monthJobs,
                unpaidJobs = unpaidJobs,
                weekEarnings = earnings(weekJobs),
                monthEarnings = earnings(monthJobs),
                unpaidEarnings = earnings(unpaidJobs),
                weekPcs = weekJobs.sumOf { it.pcs },
                monthPcs = monthJobs.sumOf { it.pcs },
                unpaidPcs = unpaidJobs.sumOf { it.pcs }
            )
        )
    } catch (e: Exception) {
        Timber.e(e, "Gagal menghitung ringkasan pekerjaan Steam")
        Result.failure(e)
    }

    /** Dicatat saat model belum punya tarif: pakai tarif model sekarang, sama dengan web. */
    private suspend fun isiTarifKosong(jobs: List<PekerjaanSteam>): List<PekerjaanSteam> {
        fun kosong(job: PekerjaanSteam) = (job.tarif_steam_snapshot ?: 0.0) <= 0.0
        if (jobs.none(::kosong)) return jobs
        val tarif = listOf("model_baju", "model_hijab")
            .flatMap { LiveCache.get(firestore.collection(it)).documents }
            .associate { it.id to numberAsDouble(it.get("tarif_steam")) }
        return jobs.map { if (kosong(it)) it.copy(tarif_steam_snapshot = tarif[it.model_id]) else it }
    }

    private fun parseInstant(value: Any?): Instant? = when (value) {
        is String -> runCatching { Instant.parse(value) }.getOrNull()
        is Timestamp -> value.toDate().toInstant()
        is Date -> value.toInstant()
        else -> null
    }

    private fun numberAsInt(value: Any?): Int = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: 0
        else -> 0
    }

    private fun numberAsDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    }
}
