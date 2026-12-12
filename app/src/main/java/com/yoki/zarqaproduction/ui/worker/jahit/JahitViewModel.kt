package com.yoki.zarqaproduction.ui.worker.jahit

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

class JahitViewModel(application: Application) : AndroidViewModel(application) {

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
            statuses = listOf("CUTTING_DONE", "JAHIT_IN_PROGRESS"),
            onError = { e ->
                Timber.e(e, "Gagal listener jahit")
                _error.value = e.message
                _isLoading.value = false
            }
        ) { all ->
            val filtered = all.filter { batch ->
                when (batch.status) {
                    "CUTTING_DONE"      -> batch.penugasan?.jahit?.uid == currentUid
                    "JAHIT_IN_PROGRESS" -> batch.penugasan?.jahit?.uid == currentUid
                    else -> false
                }
            }
            // Notifikasi saat batch baru siap dijahit
            if (knownIds.isNotEmpty()) {
                filtered
                    .filter { it.id !in knownIds && it.status == "CUTTING_DONE" }
                    .forEach { batch ->
                        NotificationHelper.showBatchNotification(
                            context = appContext,
                            title   = "Batch Siap Dijahit – ${batch.nama_model}",
                            body    = "Cutting selesai. Siap untuk proses jahit. Total: ${batch.total_pcs} pcs."
                        )
                    }
            }
            knownIds = filtered.map { it.id }.toSet()
            _batches.value = filtered
            _isLoading.value = false
        }
    }

    fun startJahit(batchId: String, uid: String, nama: String, onResult: (Boolean) -> Unit) {
        if (!markProcessing(batchId)) return
        viewModelScope.launch {
            try {
                repository.startProcess(
                    batchId      = batchId,
                    statusDari   = "CUTTING_DONE",
                    statusBaru   = "JAHIT_IN_PROGRESS",
                    penugasanKey = "jahit",
                    uid          = uid,
                    nama         = nama
                ).onSuccess { onResult(true) }
                 .onFailure { Timber.e(it, "Gagal mulai jahit"); onResult(false) }
            } finally {
                unmarkProcessing(batchId)
            }
        }
    }

    /**
     * Setor jahit parsial — pcs berhasil pindah ke batch child JAHIT_DONE,
     * sisanya tetap di batch utama (masih JAHIT_IN_PROGRESS).
     */
    fun submitJahitPartial(
        batchId: String, uid: String, nama: String,
        detailBerhasil: List<DetailUkuran>,
        detailReject: List<DetailUkuran>,
        catatan: String?,
        onResult: (Boolean) -> Unit
    ) {
        if (!markProcessing(batchId)) return
        viewModelScope.launch {
            try {
                repository.submitJahitPartial(batchId, uid, nama, detailBerhasil, detailReject, catatan)
                    .onSuccess { onResult(true) }
                    .onFailure { Timber.e(it, "Gagal setor parsial jahit"); onResult(false) }
            } finally {
                unmarkProcessing(batchId)
            }
        }
    }

    /**
     * Selesaikan jahit final — batch utama pindah ke JAHIT_DONE.
     */
    fun submitJahitFinal(
        batchId: String, uid: String, nama: String,
        detailBerhasil: List<DetailUkuran>,
        detailReject: List<DetailUkuran>,
        catatan: String?,
        pcsBerhasil: Int? = null,
        pcsReject: Int? = null,
        onResult: (Boolean) -> Unit
    ) {
        if (!markProcessing(batchId)) return
        viewModelScope.launch {
            try {
                repository.submitJahitFinal(batchId, uid, nama, detailBerhasil, detailReject, catatan, pcsBerhasil, pcsReject)
                    .onSuccess { onResult(true) }
                    .onFailure { Timber.e(it, "Gagal selesai jahit"); onResult(false) }
            } finally {
                unmarkProcessing(batchId)
            }
        }
    }

    @Deprecated("Digunakan untuk fallback. Gunakan submitJahitPartial / submitJahitFinal.")
    fun finishJahit(
        batchId: String, uid: String, nama: String,
        pcsBerhasil: Int, pcsReject: Int,
        detailRejectUkuran: List<DetailUkuran>,
        catatan: String?,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            repository.finishProcess(
                batchId            = batchId,
                statusDari         = "JAHIT_IN_PROGRESS",
                statusBaru         = "JAHIT_DONE",
                uid                = uid,
                nama               = nama,
                pcsBerhasil        = pcsBerhasil,
                pcsReject          = pcsReject,
                detailRejectUkuran = detailRejectUkuran,
                catatan            = catatan
            ).onSuccess { onResult(true) }
             .onFailure { Timber.e(it, "Gagal selesai jahit"); onResult(false) }
        }
    }

    fun clearError() { _error.value = null }

    override fun onCleared() {
        super.onCleared()
        listener?.remove()
    }
}
