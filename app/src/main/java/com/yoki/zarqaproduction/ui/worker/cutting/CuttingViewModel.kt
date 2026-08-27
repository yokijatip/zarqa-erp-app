package com.yoki.zarqaproduction.ui.worker.cutting

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.yoki.zarqaproduction.data.model.*
import com.yoki.zarqaproduction.data.repository.BatchRepository
import com.yoki.zarqaproduction.util.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

class CuttingViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = BatchRepository()
    private var currentUid: String = ""
    private var listener: ListenerRegistration? = null
    private var knownIds = emptySet<String>()

    private val _batches = MutableStateFlow<List<BatchProduksi>>(emptyList())
    val batches: StateFlow<List<BatchProduksi>> = _batches

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _processingBatchIds = MutableStateFlow<Set<String>>(emptySet())
    val processingBatchIds: StateFlow<Set<String>> = _processingBatchIds

    private fun markProcessing(batchId: String): Boolean {
        if (batchId in _processingBatchIds.value) return false
        _processingBatchIds.value = _processingBatchIds.value + batchId
        return true
    }

    private fun unmarkProcessing(batchId: String) {
        _processingBatchIds.value = _processingBatchIds.value - batchId
    }

    /** Dipanggil dari Screen saat pertama kali compose. */
    fun initialize(uid: String) {
        if (currentUid == uid) return
        currentUid = uid
        startListening()
    }

    /** Pull-to-refresh: restart listener agar sinkron ulang dari Firestore. */
    fun loadBatches() = startListening()

    private fun startListening() {
        if (currentUid.isEmpty()) return
        _isLoading.value = true
        _error.value = null
        listener?.remove()
        listener = repository.listenToBatchByStatuses(
            statuses = listOf("PENDING_CUTTING", "CUTTING_IN_PROGRESS"),
            onError = { e ->
                Timber.e(e, "Gagal listener cutting")
                _error.value = e.message
                _isLoading.value = false
            }
        ) { all ->
            val filtered = all.filter { batch ->
                when (batch.status) {
                    "PENDING_CUTTING"     -> batch.penugasan?.cutting?.uid == currentUid
                    "CUTTING_IN_PROGRESS" -> batch.penugasan?.cutting?.uid == currentUid
                    else -> false
                }
            }
            // Notifikasi batch baru masuk antrian (skip load pertama saat knownIds masih kosong)
            if (knownIds.isNotEmpty()) {
                filtered
                    .filter { it.id !in knownIds && it.status == "PENDING_CUTTING" }
                    .forEach { batch ->
                        NotificationHelper.showBatchNotification(
                            context = appContext,
                            title   = "Batch Baru – ${batch.nama_model}",
                            body    = "Ada order cutting baru untuk Anda. Total: ${batch.total_pcs} pcs."
                        )
                    }
            }
            knownIds = filtered.map { it.id }.toSet()
            _batches.value = filtered
            _isLoading.value = false
        }
    }

    fun startCutting(batchId: String, uid: String, nama: String, totalPcs: Int, onResult: (Boolean) -> Unit) {
        if (!markProcessing(batchId)) return
        viewModelScope.launch {
            try {
                repository.startProcess(
                    batchId            = batchId,
                    statusDari         = "PENDING_CUTTING",
                    statusBaru         = "CUTTING_IN_PROGRESS",
                    penugasanKey       = "cutting",
                    uid                = uid,
                    nama               = nama,
                    initialPcsSaatIni  = totalPcs
                ).onSuccess { onResult(true) } // listener update UI otomatis
                 .onFailure { Timber.e(it, "Gagal mulai cutting"); onResult(false) }
            } finally {
                unmarkProcessing(batchId)
            }
        }
    }

    private val _stokKain = MutableStateFlow<List<StokKain>>(emptyList())
    val stokKain: StateFlow<List<StokKain>> = _stokKain

    fun loadStokKain() {
        viewModelScope.launch {
            repository.listStokKain()
                .onSuccess { _stokKain.value = it }
                .onFailure { Timber.e(it, "Gagal load stok_kain") }
        }
    }

    fun finishCutting(
        batchId: String, uid: String, nama: String,
        pcsKeJahit: Int, pcsReject: Int,
        detailRejectUkuran: List<DetailUkuran>,
        detailKeJahit: List<DetailUkuran>,
        detailDisimpan: List<DetailUkuran>,
        catatan: String?,
        kainDipakai: List<KainDigunakan>?,
        onResult: (Boolean) -> Unit
    ) {
        if (!markProcessing(batchId)) return
        viewModelScope.launch {
            try {
                repository.finishCuttingProcess(
                    batchId            = batchId,
                    uid                = uid,
                    nama               = nama,
                    pcsKeJahit         = pcsKeJahit,
                    pcsReject          = pcsReject,
                    detailRejectUkuran = detailRejectUkuran,
                    detailKeJahit      = detailKeJahit,
                    detailDisimpan     = detailDisimpan,
                    catatan            = catatan,
                    kainDipakai        = kainDipakai
                ).onSuccess { onResult(true) }
                 .onFailure { Timber.e(it, "Gagal selesai cutting"); onResult(false) }
            } finally {
                unmarkProcessing(batchId)
            }
        }
    }

    fun clearError() { _error.value = null }

    override fun onCleared() {
        super.onCleared()
        listener?.remove()
    }
}
