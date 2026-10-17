package com.yoki.zarqaproduction.ui.worker.steam

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.PekerjaanSteam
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

    private val _models = MutableStateFlow<List<ModelBaju>>(emptyList())
    val models: StateFlow<List<ModelBaju>> = _models

    private val _jobs = MutableStateFlow<List<PekerjaanSteam>>(emptyList())
    val jobs: StateFlow<List<PekerjaanSteam>> = _jobs

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    fun initialize(uid: String) {
        if (currentUid == uid && _models.value.isNotEmpty()) return
        currentUid = uid
        load()
    }

    fun load() {
        if (currentUid.isBlank()) return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            val modelResult = masterRepository.listModelBaju(aktifOnly = true)
            val jobResult = steamRepository.listByUser(currentUid)
            modelResult.onSuccess { _models.value = it }
            jobResult.onSuccess { _jobs.value = it }
            val failure = modelResult.exceptionOrNull() ?: jobResult.exceptionOrNull()
            if (failure != null) _error.value = failure.message ?: "Gagal memuat pekerjaan Steam."
            _isLoading.value = false
        }
    }

    fun save(
        model: ModelBaju,
        warnaId: String?,
        warnaName: String?,
        warnaHex: String?,
        ukuran: String,
        pcsText: String,
        catatan: String,
        nama: String,
        onResult: (Boolean) -> Unit
    ) {
        val pcs = pcsText.trim().toIntOrNull() ?: 0
        if (pcs <= 0) {
            _error.value = "Jumlah pcs harus lebih dari 0."
            onResult(false)
            return
        }
        if (currentUid.isBlank()) return

        viewModelScope.launch {
            _isSaving.value = true
            _error.value = null
            val result = steamRepository.add(
                modelId = model.id,
                modelName = model.nama_model,
                warnaId = warnaId,
                warnaName = warnaName,
                warnaHex = warnaHex,
                ukuran = ukuran,
                pcs = pcs,
                tarifSteam = model.tarif_steam,
                catatan = catatan,
                uid = currentUid,
                nama = nama
            )
            result.onSuccess {
                load()
                onResult(true)
            }.onFailure {
                Timber.e(it, "Gagal menyimpan pekerjaan Steam")
                _error.value = it.message ?: "Gagal menyimpan pekerjaan Steam."
                onResult(false)
            }
            _isSaving.value = false
        }
    }

    fun clearError() {
        _error.value = null
    }
}
