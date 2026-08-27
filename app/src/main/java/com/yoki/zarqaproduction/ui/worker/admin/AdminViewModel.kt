package com.yoki.zarqaproduction.ui.worker.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.yoki.zarqaproduction.data.model.BarangKeluar
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.model.KainDigunakan
import com.yoki.zarqaproduction.data.model.ModelBaju
import com.yoki.zarqaproduction.data.model.MasterKain
import com.yoki.zarqaproduction.data.model.PenugasanWorker
import com.yoki.zarqaproduction.data.model.RiwayatStokKain
import com.yoki.zarqaproduction.data.model.StokBarangJadi
import com.yoki.zarqaproduction.data.model.StokKain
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

    private val _masterKainList = MutableStateFlow<List<MasterKain>>(emptyList())
    val masterKainList: StateFlow<List<MasterKain>> = _masterKainList

    private val _karyawanCutting = MutableStateFlow<List<UserProfile>>(emptyList())
    val karyawanCutting: StateFlow<List<UserProfile>> = _karyawanCutting

    private val _karyawanJahit = MutableStateFlow<List<UserProfile>>(emptyList())
    val karyawanJahit: StateFlow<List<UserProfile>> = _karyawanJahit

    private val _karyawanSteam = MutableStateFlow<List<UserProfile>>(emptyList())
    val karyawanSteam: StateFlow<List<UserProfile>> = _karyawanSteam

    private val _stokKainList = MutableStateFlow<List<StokKain>>(emptyList())
    val stokKainList: StateFlow<List<StokKain>> = _stokKainList

    private val _riwayatStokKain = MutableStateFlow<List<RiwayatStokKain>>(emptyList())
    val riwayatStokKain: StateFlow<List<RiwayatStokKain>> = _riwayatStokKain

    // ── Loading flags ──────────────────────────────────────────────────
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting

    private val _isBatchLoading = MutableStateFlow(false)
    val isBatchLoading: StateFlow<Boolean> = _isBatchLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init {
        startListening()
        loadMasterData()
    }

    fun loadStok() = startListening()

    fun loadStokKain() {
        viewModelScope.launch {
            batchRepo.listStokKain()
                .onSuccess { _stokKainList.value = it }
                .onFailure { Timber.e(it, "Gagal load stok kain") }
        }
    }

    fun loadBatchSelesai() {
        _isBatchLoading.value = true
        batchSelesaiListener?.remove()
        batchSelesaiListener = batchRepo.listenToBatchSelesai(
            onError = { e ->
                Timber.e(e, "Gagal listener batch selesai")
                _error.value = e.message
                _isBatchLoading.value = false
            }
        ) { list ->
            _batchSelesai.value = list.distinctBy { it.id }
            _isBatchLoading.value = false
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
            masterRepo.listMasterKain()
                .onSuccess { _masterKainList.value = it }
                .onFailure { Timber.e(it, "Gagal load master kain") }
            masterRepo.listKaryawanByRole("kepala_cutting")
                .onSuccess { _karyawanCutting.value = it }
                .onFailure { Timber.e(it, "Gagal load karyawan cutting") }
            masterRepo.listKaryawanByRole("kepala_jahit")
                .onSuccess { _karyawanJahit.value = it }
                .onFailure { Timber.e(it, "Gagal load karyawan jahit") }
            masterRepo.listKaryawanByRole("kepala_steam")
                .onSuccess { _karyawanSteam.value = it }
                .onFailure { Timber.e(it, "Gagal load karyawan steam") }
            batchRepo.listStokKain()
                .onSuccess { _stokKainList.value = it }
                .onFailure { Timber.e(it, "Gagal load stok kain") }
        }
    }

    private fun startListening() {
        _isLoading.value = true
        _error.value = null
        stokListener?.remove()
        stokListener = barangJadiRepo.listenToStokBarangJadi(
            onError = { e ->
                Timber.e(e, "Gagal listener stok barang jadi")
                _error.value = e.message
                _isLoading.value = false
            }
        ) { stok ->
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
        kainDigunakan: List<KainDigunakan>,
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
                kainDigunakan = kainDigunakan,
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

    fun tambahStokKain(
        masterKainId: String?,
        namaKain: String,
        warna: Warna?,
        satuan: String,
        stokAwal: Double,
        hargaPerUnit: Double?,
        catatan: String?,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            batchRepo.tambahStokKain(masterKainId, namaKain, warna, satuan, stokAwal, hargaPerUnit, catatan)
                .onSuccess {
                    loadStokKain()
                    onResult(true)
                }
                .onFailure {
                    Timber.e(it, "Gagal tambah stok kain")
                    _error.value = it.message
                    onResult(false)
                }
            _isSubmitting.value = false
        }
    }

    fun restockKain(
        id: String,
        jumlah: Double,
        catatan: String?,
        supplier: String?,
        hargaPerUnit: Double?,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            batchRepo.restockKain(id, jumlah, catatan, supplier, hargaPerUnit)
                .onSuccess {
                    loadStokKain()
                    onResult(true)
                }
                .onFailure {
                    Timber.e(it, "Gagal restock kain")
                    _error.value = it.message
                    onResult(false)
                }
            _isSubmitting.value = false
        }
    }

    fun kurangiStokKain(
        id: String,
        jumlah: Double,
        catatan: String?,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            batchRepo.kurangiStokKainManual(id, jumlah, catatan)
                .onSuccess {
                    loadStokKain()
                    onResult(true)
                }
                .onFailure {
                    Timber.e(it, "Gagal kurangi stok kain")
                    _error.value = it.message
                    onResult(false)
                }
            _isSubmitting.value = false
        }
    }

    fun loadRiwayatStokKain(kainId: String) {
        viewModelScope.launch {
            batchRepo.listRiwayatStokKain(kainId)
                .onSuccess { _riwayatStokKain.value = it }
                .onFailure {
                    Timber.e(it, "Gagal load riwayat stok kain")
                    _riwayatStokKain.value = emptyList()
                }
        }
    }

    fun prosesKeJahit(
        batchId: String,
        pekerjaJahit: PenugasanWorker,
        dibuatOlehUid: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            batchRepo.createBatchJahitDariPotongan(
                cuttingBatchId = batchId,
                pekerjaJahit = pekerjaJahit,
                dibuatOlehUid = dibuatOlehUid
            )
                .onSuccess {
                    loadBatchSelesai()
                    onResult(true)
                }
                .onFailure { e ->
                    Timber.e(e, "Gagal proses ke jahit")
                    _error.value = e.message
                    onResult(false)
                }
            _isSubmitting.value = false
        }
    }

    fun batalkanCutting(
        batchId: String,
        dibatalkanOlehUid: String,
        dibatalkanOlehNama: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            batchRepo.batalkanBatchCutting(batchId, dibatalkanOlehUid, dibatalkanOlehNama)
                .onSuccess {
                    loadBatchSelesai()
                    loadStokKain()
                    onResult(true)
                }
                .onFailure { e ->
                    Timber.e(e, "Gagal batalkan cutting")
                    _error.value = e.message
                    onResult(false)
                }
            _isSubmitting.value = false
        }
    }

    fun prosesKeSteam(
        batchId: String,
        pekerjaSteam: PenugasanWorker,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            batchRepo.startProcess(
                batchId = batchId,
                statusDari = "JAHIT_DONE",
                statusBaru = "STEAM_IN_PROGRESS",
                penugasanKey = "steam",
                uid = pekerjaSteam.uid,
                nama = pekerjaSteam.nama
            )
                .onSuccess {
                    loadBatchSelesai()
                    onResult(true)
                }
                .onFailure { e ->
                    Timber.e(e, "Gagal proses ke steam")
                    _error.value = e.message
                    onResult(false)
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
