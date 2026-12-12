package com.yoki.zarqaproduction.ui.worker.steam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoki.zarqaproduction.data.model.PekerjaanSteam
import com.yoki.zarqaproduction.data.model.SteamDashboard
import com.yoki.zarqaproduction.data.model.SteamProduct
import com.yoki.zarqaproduction.data.model.WarnaTersedia
import com.yoki.zarqaproduction.data.repository.MasterDataRepository
import com.yoki.zarqaproduction.data.repository.PekerjaanSteamRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

class SteamViewModel : ViewModel() {

    private val masterRepository = MasterDataRepository()
    private val steamRepository = PekerjaanSteamRepository()
    private var currentUid = ""

    private val _products = MutableStateFlow<List<SteamProduct>>(emptyList())
    val products: StateFlow<List<SteamProduct>> = _products

    private val _jobs = MutableStateFlow<List<PekerjaanSteam>>(emptyList())
    val jobs: StateFlow<List<PekerjaanSteam>> = _jobs

    private val _dashboard = MutableStateFlow(SteamDashboard())
    val dashboard: StateFlow<SteamDashboard> = _dashboard

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun initialize(uid: String) {
        if (currentUid == uid && _products.value.isNotEmpty()) return
        currentUid = uid
        load()
    }

    fun load() {
        if (currentUid.isBlank()) return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            val bajuResult = masterRepository.listModelBaju(aktifOnly = true)
            val hijabResult = masterRepository.listModelHijab(aktifOnly = true)
            val jobResult = steamRepository.dashboardByUser(currentUid)
            val baju = bajuResult.getOrNull().orEmpty().map {
                SteamProduct(it.id, it.nama_model, false, it.warna_tersedia, it.ukuran_tersedia.ifEmpty { listOf("All Size") }, it.tarif_steam)
            }
            val hijab = hijabResult.getOrNull().orEmpty().map {
                SteamProduct(it.id, it.nama_hijab, true, it.warna_tersedia, emptyList(), it.tarif_steam)
            }
            if (bajuResult.isSuccess || hijabResult.isSuccess) _products.value = baju + hijab
            jobResult.onSuccess {
                _dashboard.value = it
                _jobs.value = it.unpaidJobs
            }
            val failure = bajuResult.exceptionOrNull() ?: hijabResult.exceptionOrNull() ?: jobResult.exceptionOrNull()
            if (failure != null) _error.value = "Gagal memuat data. Periksa koneksi lalu muat ulang."
            _isLoading.value = false
        }
    }

    /** Simpan catatan baru, atau ubah [editing] bila diisi. */
    fun save(input: SteamInput, nama: String, editing: PekerjaanSteam? = null, onResult: (Boolean) -> Unit) {
        if (currentUid.isBlank() || _isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            _error.value = null
            val product = input.product
            val result = if (editing == null) {
                steamRepository.add(
                    isHijab = product.isHijab,
                    modelId = product.id,
                    modelName = product.nama,
                    warnaId = input.warna?.warna_id,
                    warnaName = input.warna?.nama_warna,
                    warnaHex = input.warna?.kode_hex,
                    ukuran = input.ukuran,
                    pcs = input.pcs,
                    tarifSteam = product.tarifSteam,
                    catatan = input.catatan,
                    uid = currentUid,
                    nama = nama
                )
            } else {
                // Model tidak diganti: tarif saat pekerjaan dicatat tetap dipakai.
                val tarif = if (product.id == editing.model_id) editing.tarif_steam_snapshot ?: product.tarifSteam else product.tarifSteam
                steamRepository.update(
                    jobId = editing.id,
                    isHijab = product.isHijab,
                    modelId = product.id,
                    modelName = product.nama,
                    warnaId = input.warna?.warna_id,
                    warnaName = input.warna?.nama_warna,
                    warnaHex = input.warna?.kode_hex,
                    ukuran = input.ukuran,
                    pcs = input.pcs,
                    tarifSteam = tarif,
                    catatan = input.catatan
                )
            }
            result.onSuccess {
                load()
                onResult(true)
            }.onFailure {
                Timber.e(it, "Gagal menyimpan pekerjaan Steam")
                _error.value = "Gagal menyimpan. Periksa koneksi lalu coba lagi."
                onResult(false)
            }
            _isSaving.value = false
        }
    }

    fun clearError() {
        _error.value = null
    }
}

data class SteamInput(
    val product: SteamProduct,
    val warna: WarnaTersedia?,
    val ukuran: String,
    val pcs: Int,
    val catatan: String
)
