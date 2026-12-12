package com.yoki.zarqaproduction.data

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Pengganti `get()` untuk data yang hanya DITAMPILKAN, supaya kuota baca hemat.
 *
 * Satu listener per query dipasang sekali selama aplikasi hidup. Panggilan berikutnya
 * dijawab dari memori tanpa membaca server, dan Firestore hanya menagih dokumen
 * yang benar-benar berubah. Jangan dipakai di dalam logika simpan atau transaksi:
 * di sana tetap pakai `get()`.
 */
object LiveCache {

    private const val BATAS_TUNGGU_MS = 5_000L

    private data class State<T>(val data: T? = null, val dariServer: Boolean = false, val error: Exception? = null)

    private class Entry<T> {
        val state = MutableStateFlow(State<T>())
        var registration: ListenerRegistration? = null

        fun terima(data: T?, fromCache: Boolean, error: Exception?) {
            val lama = state.value
            // Sekali sudah cocok dengan server, snapshot offline berikutnya tetap dipercaya.
            state.value = if (error != null) State(error = error)
            else State(data, lama.dariServer || !fromCache)
        }
    }

    private val entries = ConcurrentHashMap<Any, Entry<*>>()

    init {
        // Ganti akun: listener lama akan ditolak aturan Firestore, jadi buang.
        Firebase.auth.addAuthStateListener { if (it.currentUser == null) clear() }
    }

    suspend fun get(query: Query): QuerySnapshot = ambil(query) { entry: Entry<QuerySnapshot> ->
        query.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            entry.terima(snap, snap?.metadata?.isFromCache ?: true, error)
        }
    }

    suspend fun get(ref: DocumentReference): DocumentSnapshot = ambil(ref) { entry: Entry<DocumentSnapshot> ->
        ref.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            entry.terima(snap, snap?.metadata?.isFromCache ?: true, error)
        }
    }

    /** Buang listener supaya panggilan berikutnya menunggu konfirmasi server lagi. */
    fun segarkan(key: Any) {
        entries.remove(key)?.registration?.remove()
    }

    fun clear() {
        entries.keys.toList().forEach(::segarkan)
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> ambil(key: Any, pasang: (Entry<T>) -> ListenerRegistration): T {
        val entry = entries.getOrPut(key) {
            Entry<T>().also { it.registration = pasang(it) }
        } as Entry<T>

        val hasil = withTimeoutOrNull(BATAS_TUNGGU_MS) {
            entry.state.first { it.error != null || it.dariServer }
        } ?: entry.state.value // Offline: pakai cache disk.

        hasil.error?.let {
            segarkan(key)
            throw it
        }
        return hasil.data ?: throw IllegalStateException("Tidak ada koneksi dan belum ada data tersimpan.")
    }
}
