package com.yoki.zarqaproduction.ui.worker.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.yoki.zarqaproduction.data.model.BarangKeluar
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.PenugasanWorker
import com.yoki.zarqaproduction.data.model.StokBarangJadi
import com.yoki.zarqaproduction.data.model.UserProfile
import com.yoki.zarqaproduction.data.model.Warna
import com.yoki.zarqaproduction.data.repository.BarangJadiRepository
import com.yoki.zarqaproduction.data.repository.BatchRepository
import com.yoki.zarqaproduction.data.repository.MasterDataRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

class AdminViewModel : ViewModel() {

    private val barangJadiRepo = BarangJadiRepository()
    private val batchRepo = BatchRepository()
    private val masterRepo = MasterDataRepository()

    private var stokListener: ListenerRegistration? = null
    private var batchSelesaiListener: ListenerRegistration? = null

    // ── Stok barang jadi ───────────────────────────────────────────────
    private val _stokList = MutableStateFlow<List<StokBarangJadi>>(emptyList())
    val stokList: StateFlow<List<StokBarangJadi>> = _stokList

    // ── Hasil cutting (batch yang sudah selesai) ──────────────────────
    private val _batchSelesai = MutableStateFlow<List<BatchProduksi>>(emptyList())
    val batchSelesai: StateFlow<List<BatchProduksi>> = _batchSelesai

    // ── Master data untuk form order cutting ──────────────────────────
    private val _modelList = MutableStateFlow<List<ModelBaju>>(emptyList())
    val modelList: StateFlow<List<ModelBaju>> = _modelList

    private val _warnaList = MutableStateFlow<List<Warna>>(emptyList())
    val warnaList: StateFlow<List<Warna>> = _warnaList

    private val _karyawanCutting = MutableStateFlow<List<UserProfile>>(emptyList())
    val karyawanCutting: StateFlow<List<UserProfile>> = _karyawanCutting

    // ── Loading flags ──────────────────────────────────────────────────
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        startListening()
        loadMasterData()
    }

    fun loadStok() = startListening()

    fun loadBatchSelesai() {
        batchSelesaiListener?.remove()
        batchSelesaiListener = batchRepo.listenToBatchSelesai { list ->
            _batchSelesai.value = list
        }
    }

    fun loadMasterData() {
        viewModelScope.launch {
            masterRepo.listModelBaju(aktifOnly = true)
                .onSuccess { _modelList.value = it }
                .onFailure { Timber.e(it, "Gagal load model") }
            masterRepo.listWarna()
                .onSuccess { _warnaList.value = it }
                .onFailure { Timber.e(it, "Gagal load warna") }
            masterRepo.listKaryawanByRole("kepala_cutting")
                .onSuccess { _karyawanCutting.value = it }
                .onFailure { Timber.e(it, "Gagal load karyawan cutting") }
        }
    }

    private fun startListening() {
        _isLoading.value = true
        _error.value = null
        stokListener?.remove()
        stokListener = barangJadiRepo.listenToStokBarangJadi { stok ->
            _stokList.value = stok
            _isLoading.value = false
        }
    }

    fun catatKeluar(
        barangKeluar: BarangKeluar,
        stokIdPerUkuran: Map<String, Int>,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            barangJadiRepo.catatBarangKeluar(barangKeluar, stokIdPerUkuran)
                .onSuccess { onResult(true) }
                .onFailure { Timber.e(it, "Gagal catat barang keluar"); onResult(false) }
            _isSubmitting.value = false
        }
    }

    fun buatOrderCutting(
        model: ModelBaju,
        warnaId: String?,
        warnaNama: String?,
        warnaHex: String?,
        detailUkuran: List<DetailUkuran>,
        penugasanCutting: PenugasanWorker?,
        catatan: String?,
        dibuatOlehUid: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            batchRepo.createBatchCutting(
                model = model,
                warnaId = warnaId,
                warnaNama = warnaNama,
                warnaHex = warnaHex,
                detailUkuran = detailUkuran,
                penugasanCutting = penugasanCutting,
                catatanAdmin = catatan,
                dibuatOlehUid = dibuatOlehUid
            )
                .onSuccess { batchId -> onResult(true, batchId) }
                .onFailure { e ->
                    Timber.e(e, "Gagal buat order cutting")
                    _error.value = e.message
                    onResult(false, null)
                }
            _isSubmitting.value = false
        }
    }

    fun clearError() { _error.value = null }

    override fun onCleared() {
        super.onCleared()
        stokListener?.remove()
        batchSelesaiListener?.remove()
    }
}
