package com.yoki.zarqaproduction.ui.worker.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoki.zarqaproduction.data.model.NotificationItem
import com.yoki.zarqaproduction.data.repository.NotificationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class NotificationViewModel : ViewModel() {

    private val repo = NotificationRepository()

    private val _notifikasi = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifikasi: StateFlow<List<NotificationItem>> = _notifikasi.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    fun muat(uid: String) {
        viewModelScope.launch {
            _isLoading.value = true
            repo.getNotifikasi(uid).onSuccess { list ->
                _notifikasi.value = list
                _unreadCount.value = list.count { !it.dibaca }
            }
            _isLoading.value = false
        }
    }

    fun tandaiSemuaDibaca(uid: String) {
        viewModelScope.launch {
            repo.tandaiSemuaDibaca(uid).onSuccess {
                // Update local state tanpa reload
                _notifikasi.value = _notifikasi.value.map { it.copy(dibaca = true) }
                _unreadCount.value = 0
            }
        }
    }

    fun tandaiSatuDibaca(uid: String, notifId: String) {
        viewModelScope.launch {
            repo.tandaiDibaca(uid, notifId).onSuccess {
                _notifikasi.value = _notifikasi.value.map {
                    if (it.id == notifId) it.copy(dibaca = true) else it
                }
                _unreadCount.value = _notifikasi.value.count { !it.dibaca }
            }
        }
    }
}
