package com.yoki.zarqaproduction.ui.worker.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.ListenerRegistration
import com.yoki.zarqaproduction.data.model.BarangKeluar
import com.yoki.zarqaproduction.data.model.StokBarangJadi
import com.yoki.zarqaproduction.data.repository.BarangJadiRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

class AdminViewModel : ViewModel() {

    private val repository = BarangJadiRepository()
    private var listener: ListenerRegistration? = null

    private val _stokList = MutableStateFlow<List<StokBarangJadi>>(emptyList())
    val stokList: StateFlow<List<StokBarangJadi>> = _stokList

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    init { startListening() }

    /** Pull-to-refresh: restart listener agar sinkron ulang dari Firestore. */
    fun loadStok() = startListening()

    private fun startListening() {
        _isLoading.value = true
        _error.value = null
        listener?.remove()
        listener = repository.listenToStokBarangJadi { stok ->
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
            repository.catatBarangKeluar(barangKeluar, stokIdPerUkuran)
                .onSuccess {
                    // listener otomatis update stokList setelah Firestore write
                    onResult(true)
                }.onFailure {
                    Timber.e(it, "Gagal catat barang keluar")
                    onResult(false)
                }
            _isSubmitting.value = false
        }
    }

    fun clearError() { _error.value = null }

    override fun onCleared() {
        super.onCleared()
        listener?.remove()
    }
}
