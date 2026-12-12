package com.yoki.zarqaproduction.ui.worker.hasilkerja

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoki.zarqaproduction.data.repository.HasilKerjaEntry
import com.yoki.zarqaproduction.data.repository.HasilKerjaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

enum class PeriodFilter { HARI_INI, MINGGU_INI, BULAN_INI, CUSTOM }

class HasilKerjaViewModel : ViewModel() {

    private val repository = HasilKerjaRepository()

    private val _entries = MutableStateFlow<List<HasilKerjaEntry>>(emptyList())
    val entries: StateFlow<List<HasilKerjaEntry>> = _entries

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _period = MutableStateFlow(PeriodFilter.HARI_INI)
    val period: StateFlow<PeriodFilter> = _period

    private val _customDari = MutableStateFlow<LocalDate?>(null)
    val customDari: StateFlow<LocalDate?> = _customDari

    private val _customSampai = MutableStateFlow<LocalDate?>(null)
    val customSampai: StateFlow<LocalDate?> = _customSampai

    private var currentUid: String = ""

    fun initialize(uid: String) {
        if (currentUid == uid) return
        currentUid = uid
        load()
    }

    fun setPeriod(p: PeriodFilter) {
        _period.value = p
        if (p != PeriodFilter.CUSTOM) load()
    }

    fun setCustomRange(dari: LocalDate, sampai: LocalDate) {
        _customDari.value = dari
        _customSampai.value = sampai
        _period.value = PeriodFilter.CUSTOM
        load()
    }

    fun load() {
        if (currentUid.isEmpty()) return
        val (dari, sampai) = resolveRange() ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            repository.getHasilKerja(currentUid, dari, sampai)
                .onSuccess { _entries.value = it }
                .onFailure { _error.value = it.message ?: "Gagal memuat data." }
            _isLoading.value = false
        }
    }

    private fun resolveRange(): Pair<Date, Date>? {
        val today = LocalDate.now()
        val zone  = ZoneId.systemDefault()
        return when (_period.value) {
            PeriodFilter.HARI_INI   -> today to today
            PeriodFilter.MINGGU_INI -> today.minusDays((today.dayOfWeek.value % 7).toLong()) to today
            PeriodFilter.BULAN_INI  -> today.withDayOfMonth(1) to today
            PeriodFilter.CUSTOM -> {
                val d = _customDari.value ?: return null
                val s = _customSampai.value ?: return null
                d to s
            }
        }.let { (d, s) ->
            Date.from(d.atStartOfDay(zone).toInstant()) to Date.from(s.atStartOfDay(zone).toInstant())
        }
    }

    fun clearError() { _error.value = null }
}
