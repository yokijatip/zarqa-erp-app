# PRD — Zarqa Production (Android Worker App)

## 1. Ringkasan

Zarqa Production adalah aplikasi Android untuk karyawan lantai produksi dan admin gudang. Aplikasi ini pendamping dari **Zarqa ERP Web** (dipakai admin, owner, HR, keuangan). Keduanya berbagi satu Firebase project (Auth, Firestore, FCM), sehingga update dari Android langsung terlihat di web dan sebaliknya.

Tujuan: karyawan mencatat hasil kerja langsung dari ponsel — tanpa laporan manual ke admin — dan data itu menjadi dasar stok, performa, serta penggajian di web.

## 2. Pengguna & Role

| Role | Akses di Android | Catatan |
|------|------------------|---------|
| `kepala_cutting` | Cutting | Hanya bisa memakai Android; login web ditolak |
| `kepala_jahit` | Jahit | idem |
| `kepala_steam` | Steam (pekerjaan mandiri) | idem |
| `admin_gudang`, `owner`, `developer` | Admin (stok, barang keluar, hijab, kain, produksi) | Juga punya web |
| `admin_hr`, `admin_keuangan`, `staff` | Halaman akun aktif + notifikasi + hasil kerja | Tidak ada fitur kerja |

Role dibaca dari `users/{uid}.role` dan dinormalisasi (`normalizeUserRole`).

## 3. Fitur

### 3.1 Autentikasi
Splash → login email/password (Firebase Auth) → baca profil `users/{uid}` → buka screen sesuai role. Pesan error berbahasa Indonesia. Token FCM disimpan setelah login.

### 3.2 Cutting (`kepala_cutting`)
- Lihat antrean batch cutting (`PENDING_CUTTING`) dan yang sedang dikerjakan.
- Mulai cutting → status `CUTTING_IN_PROGRESS`, `penugasan.cutting` = user.
- Setor hasil: pcs berhasil/reject per ukuran → `CUTTING_DONE`, riwayat di `riwayat_proses`, hasil masuk `stok_potongan` (lot `sumber_cutting`).

### 3.3 Jahit (`kepala_jahit`)
- Order jahit dibuat dari **stok potongan** (konsumsi FIFO), untuk baju maupun hijab.
- Mulai jahit → `JAHIT_IN_PROGRESS`, `penugasan.jahit` = user.
- **Setor parsial**: sebagian pcs diteruskan ke steam (child batch), batch induk tetap berjalan. **Setor final**: menutup proses jahit → `JAHIT_DONE`.
- Reject dicatat ke `reject_items`.

### 3.4 Steam (`kepala_steam`)
- Mencatat pekerjaan Steam **mandiri** di `pekerjaan_steam` (model, warna, ukuran, pcs) — tidak menunggu batch dan tidak mengubah stok.
- Melihat/mengedit pekerjaan serta total yang belum dibayar (dibandingkan dengan `pembayaran_gaji`).
- Reject yang ditemukan saat steam dapat diatribusikan ke penjahit asal untuk performa.

### 3.5 Admin gudang (`admin_gudang`, `owner`, `developer`)
Lima tab:
1. **Stok Jadi** — stok barang jadi per model/warna/ukuran.
2. **Barang Keluar** — catat pengiriman/penjualan per kanal, konsumsi FIFO `sumber_produksi`, pengurangan stok hijab/aksesori bila varian memakainya.
3. **Stok Hijab** — stok hijab/aksesori.
4. **Stok Kain** — lihat, tambah, restock, kurangi manual (dengan riwayat).
5. **Produksi** — buat order cutting, pembagian/kelengkapan kain cutting, batalkan batch cutting, reject (resolusi diperbaiki / tidak bisa diperbaiki).

### 3.6 Hasil Kerja Saya
Riwayat dan rekap pekerjaan per karyawan dari `collectionGroup("riwayat_proses")` berdasarkan rentang tanggal (dasar yang sama dengan penggajian web).

### 3.7 Notifikasi
Push FCM → notifikasi sistem + disimpan di `users/{uid}/notifikasi` (inbox dengan badge belum dibaca).
Pengirim push **belum ada** di repo web maupun Android; saat ini hanya sisi penerima yang terimplementasi.

### 3.8 Monetisasi
Banner AdMob di bawah layar worker (ID dari `local.properties` pada release; ID sampel pada debug).

## 4. Alur Status Batch

`PENDING_KAIN → PENDING_CUTTING → CUTTING_IN_PROGRESS → CUTTING_DONE → JAHIT_IN_PROGRESS → JAHIT_DONE → STEAM_IN_PROGRESS → STEAM_DONE → COMPLETED`

Penyelesaian ke `COMPLETED` menambah `stok_barang_jadi` (web dan Android sama-sama bisa melakukannya). Setiap setoran menulis `riwayat_proses` dengan `pcs_berhasil`, `pcs_reject`, `detail_ukuran`, `detail_reject`, `reject_attribusi`.

## 5. Kontrak Data

Android dan web harus sepakat pada nama koleksi, nama field, dan string status. Referensi tipe: `C:\Dev\Web\zarqa-erp-web\src\lib\types\index.ts`. Hal yang sering menyebabkan drift:

- Ukuran baku: `XS`, `S/M`, `L/XL`, `XXL`; data lama memakai `S`, `M`, `L`, `XL`, `M/S`.
- `jenis_produk` (`baju` | `hijab`; kosong = baju); hijab tanpa ukuran.
- `detail_reject`, `reject_attribusi`, `pcs_saat_ini`, `sumber_cutting`, `sumber_produksi`.

## 6. Non-Fungsional

- Platform: Android 9+ (`minSdk 28`), arm64.
- Realtime via snapshot listener; operasi multi-dokumen memakai transaksi Firestore.
- Error umum: tidak ada koneksi, izin ditolak, data tidak ditemukan — tampil di Snackbar.
- Keamanan: app menulis langsung ke Firestore, sehingga **Firestore Security Rules per role wajib** di Firebase Console (belum disimpan di repo mana pun).

## 7. Di Luar Lingkup Android

Manajemen model/warna, penggajian, data karyawan, keuangan, laporan, penjualan multi-kanal, dashboard analitik, dan flushing database hanya di web.

## 8. Backlog

- Pengirim notifikasi push (Cloud Functions / admin web) untuk batch siap proses dan stok menipis.
- Security rules berbasis role + audit log.
- Unit/instrumented test (saat ini hanya contoh bawaan).
- Konsolidasi logika bisnis yang diduplikasi dengan web.
