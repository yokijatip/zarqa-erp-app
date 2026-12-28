package com.yoki.zarqaproduction.ui.worker.scan

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.yoki.zarqaproduction.data.model.DEFAULT_KANAL_PENJUALAN
import com.yoki.zarqaproduction.data.repository.PenjualanRepository
import com.yoki.zarqaproduction.data.repository.ScanRepository
import com.yoki.zarqaproduction.data.scan.BarisScan
import com.yoki.zarqaproduction.data.scan.RiwayatScan
import com.yoki.zarqaproduction.data.scan.StatusScan
import com.yoki.zarqaproduction.data.scan.angka
import com.yoki.zarqaproduction.data.scan.bajuUntukHijab
import com.yoki.zarqaproduction.data.scan.daftar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import java.util.UUID

enum class ModeScan(val label: String) { MASUK("Barang Masuk"), KELUAR("Barang Keluar") }

data class ScanUiState(
    val mode: ModeScan = ModeScan.MASUK,
    val masuk: List<BarisScan> = emptyList(),
    val keluar: List<BarisScan> = emptyList(),
    val kanal: List<String> = DEFAULT_KANAL_PENJUALAN.map { it.nama },
    val tujuan: String? = null,
    val hijabSatuan: Boolean = false,
    val menunggu: Int = 0,
    val lambat: Boolean = false,
    val galatBatal: String? = null
) {
    val rows get() = if (mode == ModeScan.MASUK) masuk else keluar
    val jumlah get() = rows.count { it.status == StatusScan.OK && (mode == ModeScan.MASUK || tujuan == null || it.tujuan == tujuan) }
}

class ScanViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ScanRepository()
    private val kanalRepo = PenjualanRepository()
    private val uid = Firebase.auth.currentUser?.uid.orEmpty()
    private val riwayat = ModeScan.entries.associateWith { RiwayatScan(app, it.name, uid) }
    private val _state = MutableStateFlow(
        ScanUiState(masuk = riwayat.getValue(ModeScan.MASUK).baca(), keluar = riwayat.getValue(ModeScan.KELUAR).baca())
    )
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    // Scanner lebih cepat dari server, jadi scan diantrekan supaya tidak ada yang terlewat.
    private val antrean = Mutex()

    // Bukan viewModelScope: scan yang masih antre tetap harus tersimpan walau layar ditutup.
    private val scopeAntrean = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val nada = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME) }.getOrNull()

    init {
        viewModelScope.launch {
            kanalRepo.getChannels().onSuccess { list -> _state.update { it.copy(kanal = list.map { k -> k.nama }) } }
        }
    }

    override fun onCleared() {
        nada?.release()
    }

    fun pilihMode(mode: ModeScan) = _state.update { it.copy(mode = mode, galatBatal = null) }
    fun pilihTujuan(tujuan: String) = _state.update { it.copy(tujuan = tujuan, hijabSatuan = false) }
    fun ubahHijabSatuan(nyala: Boolean) = _state.update { it.copy(hijabSatuan = nyala) }

    fun scan(teks: String, namaPetugas: String) {
        val kode = teks.trim().uppercase()
        if (kode.isEmpty()) return
        // Disalin di awal: mode dan tujuan bisa diganti selagi scan ini masih menunggu.
        val (mode, tujuan) = _state.value.let { it.mode to it.tujuan }
        antre {
            val dasar = BarisScan(UUID.randomUUID().toString(), System.currentTimeMillis(), StatusScan.GAGAL, kode, tujuan = tujuan)
            var jenis: String? = null
            try {
                pastikanOnline()
                val barang = repo.cariKode(kode)
                jenis = barang.jenis
                if (mode == ModeScan.MASUK) {
                    val (data, stok) = repo.scanMasuk(barang, uid, namaPetugas)
                    simpan(mode) {
                        listOf(dasar.copy(status = StatusScan.OK, judul = barang.nama, jenis = jenis, masuk = data,
                            detail = "+1 pcs · stok ${stok.sebelum} → ${stok.sesudah}")) + it
                    }
                } else {
                    checkNotNull(tujuan) { "Pilih tujuan dulu, lalu scan ulang." }
                    if (!barang.hijab) ubahHijabSatuan(false)
                    val satuan = barang.hijab && _state.value.hijabSatuan
                    val pasangan = if (barang.hijab && !satuan) bajuUntukHijab(_state.value.keluar, tujuan) else null
                    check(!barang.hijab || satuan || pasangan != null) {
                        "Scan bajunya dulu, atau nyalakan Hijab satuan kalau dijual tanpa baju."
                    }
                    val kanal = kanalRepo.getChannels().getOrThrow()
                    val (data, stok) = repo.scanKeluar(barang, pasangan, tujuan, kanal, uid, namaPetugas)
                    val harga = data.item.daftar("detail_keluar").firstOrNull()?.angka("harga_jual") ?: data.item.angka("harga_jual_per_pcs") ?: 0.0
                    val detail = listOfNotNull(
                        tujuan,
                        if (pasangan != null) "SET" else if (satuan) "Hijab satuan" else "Baju saja",
                        stok?.let { "stok ${if (pasangan != null) "hijab " else ""}${it.sebelum} → ${it.sesudah}" },
                        "harga jual belum diisi".takeIf { harga <= 0 }
                    ).joinToString(" · ")
                    simpan(mode) { rows ->
                        listOf(dasar.copy(status = StatusScan.OK, judul = data.nama, detail = detail, keluar = data,
                            jenis = if (pasangan != null) "baju" else jenis)) + rows.filter { it.id != pasangan?.id }
                    }
                }
                bunyi(true)
            } catch (e: Exception) {
                Timber.e(e, "Scan $kode gagal")
                simpan(mode) { listOf(dasar.copy(jenis = jenis, detail = pesan(e))) + it }
                bunyi(false)
            }
        }
    }

    fun batalkan(baris: BarisScan, namaPetugas: String) {
        val mode = _state.value.mode
        _state.update { it.copy(galatBatal = null) }
        antre {
            try {
                // Baris bisa sudah berubah jadi set atau dibatalkan selagi menunggu antrean.
                if (_state.value.let { if (mode == ModeScan.MASUK) it.masuk else it.keluar }.none { it == baris }) return@antre
                pastikanOnline()
                if (baris.masuk != null) repo.batalMasuk(baris.jenis == "hijab", baris.masuk, uid, namaPetugas)
                else if (baris.keluar != null) repo.batalKeluar(baris.keluar, baris.tujuan.orEmpty(), uid, namaPetugas)
                simpan(mode) { rows -> rows.map { if (it.id == baris.id) it.copy(status = StatusScan.BATAL) else it } }
            } catch (e: Exception) {
                Timber.e(e, "Batal scan gagal")
                _state.update { it.copy(galatBatal = "${baris.judul}: ${pesan(e)}") }
                bunyi(false)
            }
        }
    }

    private fun antre(kerja: suspend () -> Unit) {
        _state.update { it.copy(menunggu = it.menunggu + 1) }
        scopeAntrean.launch {
            antrean.withLock {
                val pengingat = launch {
                    delay(BATAS_LAMBAT_MS)
                    _state.update { it.copy(lambat = true) }
                    bunyi(false)
                }
                try {
                    kerja()
                } finally {
                    pengingat.cancel()
                    _state.update { it.copy(menunggu = it.menunggu - 1, lambat = false) }
                }
            }
        }
    }

    private fun simpan(mode: ModeScan, ubah: (List<BarisScan>) -> List<BarisScan>) {
        // Dibaca ulang dari HP: daftar kemarin otomatis kosong saat hari berganti.
        val rows = ubah(riwayat.getValue(mode).baca())
        riwayat.getValue(mode).simpan(rows)
        _state.update { if (mode == ModeScan.MASUK) it.copy(masuk = rows) else it.copy(keluar = rows) }
    }

    // Firestore menunggu lama saat offline, jadi ditolak di depan.
    private fun pastikanOnline() {
        val manager = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
        val online = manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        check(online) { "Internet terputus. Scan ini TIDAK tercatat, ulangi setelah tersambung." }
    }

    private fun pesan(e: Exception): String =
        if (e is IllegalStateException) e.message.orEmpty() else "Gagal menyimpan. Cek koneksi, lalu lihat stoknya sebelum scan ulang."

    // Petugas melihat barang, bukan layar: gagal harus terdengar beda dari berhasil.
    private fun bunyi(ok: Boolean) {
        runCatching { nada?.startTone(if (ok) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_SUP_ERROR, if (ok) 120 else 700) }
    }

    private companion object {
        const val BATAS_LAMBAT_MS = 6_000L
    }
}
