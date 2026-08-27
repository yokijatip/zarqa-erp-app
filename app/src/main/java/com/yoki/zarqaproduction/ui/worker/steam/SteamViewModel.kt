package com.yoki.zarqaproduction.ui.worker.steam

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.yoki.zarqaproduction.data.model.BatchProduksi
import com.yoki.zarqaproduction.data.model.DetailUkuran
import com.yoki.zarqaproduction.data.repository.BatchRepository
import com.yoki.zarqaproduction.util.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

class SteamViewModel(application: Application) : AndroidViewModel(application) {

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

    fun initialize(uid: String) {
        if (currentUid == uid) return
        currentUid = uid
        startListening()
    }

    fun loadBatches() = startListening()

    private fun startListening() {
        if (currentUid.isEmpty()) return
        _isLoading.value = true
        _error.value = null
        listener?.remove()
        listener = repository.listenToBatchByStatuses(
            statuses = listOf("JAHIT_DONE", "STEAM_IN_PROGRESS", "STEAM_DONE"),
            onError = { e ->
                Timber.e(e, "Gagal listener steam")
                _error.value = e.message
                _isLoading.value = false
            }
        ) { all ->
            val filtered = all.filter { batch ->
                when (batch.status) {
                    "JAHIT_DONE"        -> batch.penugasan?.steam?.uid == currentUid
                    "STEAM_IN_PROGRESS" -> batch.penugasan?.steam?.uid == currentUid
                    "STEAM_DONE"        -> batch.penugasan?.steam?.uid == currentUid
                    else -> false
                }
            }
            // Notifikasi saat batch baru siap disteam
            if (knownIds.isNotEmpty()) {
                filtered
                    .filter { it.id !in knownIds && it.status == "JAHIT_DONE" }
                    .forEach { batch ->
                        NotificationHelper.showBatchNotification(
                            context = appContext,
                            title   = "Batch Siap Disteam – ${batch.nama_model}",
                            body    = "Jahit selesai. Siap untuk proses steam. Total: ${batch.total_pcs} pcs."
                        )
                    }
            }
            knownIds = filtered.map { it.id }.toSet()
            _batches.value = filtered
            _isLoading.value = false
        }
    }

    fun startSteam(batchId: String, uid: String, nama: String, onResult: (Boolean) -> Unit) {
        if (!markProcessing(batchId)) return
        viewModelScope.launch {
            try {
                repository.startProcess(
                    batchId      = batchId,
                    statusDari   = "JAHIT_DONE",
                    statusBaru   = "STEAM_IN_PROGRESS",
                    penugasanKey = "steam",
                    uid          = uid,
                    nama         = nama
                ).onSuccess { onResult(true) }
                 .onFailure { Timber.e(it, "Gagal mulai steam"); onResult(false) }
            } finally {
                unmarkProcessing(batchId)
            }
        }
    }

    /**
     * Setor steam — pcs berhasil ke STEAM_DONE, reject dicatat dengan attribusi ke jahit.
     */
    fun submitSteam(
        batchId: String, uid: String, nama: String,
        pcsBerhasil: Int,
        detailUkuran: List<DetailUkuran>,
        detailReject: List<DetailUkuran>,
        catatan: String?,
        onResult: (Boolean) -> Unit
    ) {
        if (!markProcessing(batchId)) return
        viewModelScope.launch {
            try {
                repository.submitSteam(batchId, uid, nama, pcsBerhasil, detailUkuran, detailReject, catatan)
                    .onSuccess { onResult(true) }
                    .onFailure { Timber.e(it, "Gagal submit steam"); onResult(false) }
            } finally {
                unmarkProcessing(batchId)
            }
        }
    }

    /**
     * Selesaikan batch (STEAM_DONE → COMPLETED) + tambah stok_barang_jadi.
     */
    fun completeSteam(
        batchId: String, uid: String, nama: String,
        detailBerhasil: List<DetailUkuran>,
        catatan: String?,
        onResult: (Boolean) -> Unit
    ) {
        if (!markProcessing(batchId)) return
        viewModelScope.launch {
            try {
                repository.completeSteamBatch(batchId, uid, nama, detailBerhasil, catatan)
                    .onSuccess { onResult(true) }
                    .onFailure { Timber.e(it, "Gagal selesaikan steam"); onResult(false) }
            } finally {
                unmarkProcessing(batchId)
            }
        }
    }

    @Deprecated("Gunakan submitSteam / completeSteam.")
    fun finishSteam(
        batchId: String, uid: String, nama: String,
        pcsBerhasil: Int, pcsReject: Int,
        detailRejectUkuran: List<DetailUkuran>,
        catatan: String?,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            repository.finishProcess(
                batchId            = batchId,
                statusDari         = "STEAM_IN_PROGRESS",
                statusBaru         = "STEAM_DONE",
                uid                = uid,
                nama               = nama,
                pcsBerhasil        = pcsBerhasil,
                pcsReject          = pcsReject,
                detailRejectUkuran = detailRejectUkuran,
                catatan            = catatan
            ).onSuccess { onResult(true) }
             .onFailure { Timber.e(it, "Gagal selesai steam"); onResult(false) }
        }
    }

    fun clearError() { _error.value = null }

    override fun onCleared() {
        super.onCleared()
        listener?.remove()
    }
}
