# CLAUDE.md

Panduan untuk Claude Code (claude.ai/code) saat bekerja di repo ini.

## Gambaran Proyek

**Zarqa Production** (`com.yoki.zarqaproduction`) — aplikasi Android untuk **karyawan** pabrik busana Muslim Zarqa: kepala cutting, jahit, steam, dan admin gudang. Dibangun dengan Kotlin + Jetpack Compose (Material 3), MVVM, Firebase.

Ini adalah pasangan dari **Zarqa ERP Web** di `C:\Dev\Web\zarqa-erp-web` (SvelteKit, dipakai admin/owner/HR/keuangan). Keduanya memakai **satu Firebase project yang sama** (Auth + Firestore + FCM). Tidak ada backend sendiri; app menulis langsung ke Firestore.

**Aturan utama:** kontrak data (nama koleksi, nama field, bentuk dokumen, string status) harus identik dengan web. Logika bisnis yang sama (sync stok potongan, FIFO `sumber_cutting` / `sumber_produksi`, setor parsial jahit, reject, barang keluar) ada di dua tempat: repository Kotlin di sini dan `src/lib/firebase/*.ts` di web. Ubah salah satu → periksa yang lain. Tipe web ada di `src/lib/types/index.ts`.

## Perintah

```powershell
.\gradlew.bat assembleDebug      # build debug ("Zarqa UJI", database development)
.\gradlew.bat installDebug       # pasang ke device/emulator
.\gradlew.bat test               # unit test (app/src/test) — baru berisi contoh bawaan
.\gradlew.bat connectedAndroidTest  # instrumented test — baru berisi contoh bawaan
.\gradlew.bat bundleRelease      # AAB untuk Play Store (lihat RELEASE_PLAYSTORE.md)
```

- Build **release** gagal bila `local.properties` belum berisi `ADMOB_APP_ID`, `ADMOB_BANNER_WORKER_ID`, `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`. `local.properties` tidak di-commit. Jangan mencetak atau meng-commit nilainya.
- Build **debug** = aplikasi "Zarqa UJI" (`com.yoki.zarqaproduction.uji`, `app/src/debug/google-services.json`) dan memakai database development. Build **release** memakai database production.
- Build debug memakai ID iklan sampel Google kecuali `ADMOB_USE_REAL_ADS_IN_DEBUG=true`.
- `minSdk 28`, `targetSdk/compileSdk 36`, ABI hanya `arm64-v8a`, release memakai `isMinifyEnabled = true` (cek `proguard-rules.pro` bila menambah model/refleksi).
- `app/` berisi `google-services.json` dan `google-services-development.json` (Firebase project yang sama dengan web). `upload-keystore.jks` juga ada di `app/` — jangan di-commit.

## Tech Stack

Kotlin, Jetpack Compose + Material 3, Navigation Compose, ViewModel + StateFlow + Coroutines, Firebase (Auth, Firestore, Messaging/FCM, Analytics, Performance), Lottie, Timber, SplashScreen API, Google AdMob (banner di bawah layar worker) dan Amazon Appstore SDK. Tidak memakai DI framework — ViewModel membuat repository langsung.

## Struktur (`app/src/main/java/com/yoki/zarqaproduction/`)

```
MainActivity.kt, ZarqaApp.kt
ZarqaMessagingService.kt     FCM: simpan token, tampilkan notifikasi, simpan ke users/{uid}/notifikasi
ui/auth/                     AuthActivity (launcher), SplashScreen, LoginScreen, LoginViewModel
ui/worker/
  WorkerActivity.kt          menerima USER_UID / USER_NAME / USER_ROLE via Intent, minta izin notifikasi, simpan token FCM
  WorkerRouter.kt            memilih screen berdasarkan role + overlay Notifikasi & Hasil Kerja + banner iklan
  RoleHomeScreen.kt          fallback untuk role tanpa screen kerja
  cutting/ jahit/ steam/     Screen + ViewModel per divisi
  admin/                     AdminScreen (6 tab), AdminViewModel, PembagianKainCuttingTab, RejectTab
  scan/                      tab Scan (scanner OTG = keyboard, ditangkap di WorkerActivity.dispatchKeyEvent). Logika di data/scan + ScanRepository, harus sama dengan `src/lib/scan` + `scan-barang.ts` di web
  hasilkerja/                riwayat & rekap pekerjaan per karyawan
  notification/              inbox notifikasi + badge belum dibaca
ui/common/                   BatchCard, StatusChip, WarnaChip, EmptyScreen
ui/theme/                    Color, Theme, Type
data/model/                  data class (cermin dokumen Firestore) + RoleSupport (normalisasi role)
data/repository/             semua akses Firestore (lihat di bawah)
util/                        AppAnalytics, DateFormatter, NotificationHelper, StatusHelper
```

### Alur & routing role

`AuthActivity` (splash → login) → baca `users/{uid}` → `WorkerActivity` → `WorkerRouter`. Role dinormalisasi lewat `normalizeUserRole()` (`cutting`/`operator_cutting` → `kepala_cutting`, dst.).

| Role | Screen |
|------|--------|
| `kepala_cutting` | `CuttingScreen` — mulai cutting, setor hasil (`finishCuttingProcess` menulis `stok_potongan`) |
| `kepala_jahit` | `JahitScreen` — mulai jahit, setor parsial (`submitJahitPartial`) atau final (`submitJahitFinal`) |
| `kepala_steam` | `SteamScreen` — **pekerjaan Steam mandiri** (`pekerjaan_steam`, tidak menunggu batch), ringkasan belum dibayar, edit pekerjaan |
| `admin_gudang`, `owner`, `developer` | `AdminScreen` — tab: Stok Jadi, Scan, Barang Keluar, Stok Hijab, Stok Kain, Produksi (+ pembagian kain cutting, reject) |
| lainnya (`admin_hr`, `admin_keuangan`, `staff`) | `RoleHomeScreen` |

Semua screen divisi punya ikon notifikasi (badge) dan akses ke Hasil Kerja. Role `kepala_*` **hanya** bisa memakai app ini — web menolak login mereka.

### Repository (`data/repository/`)

| File | Tanggung jawab |
|------|----------------|
| `AuthRepository` | login, profil `users/{uid}`, simpan token FCM |
| `BatchRepository` (±2000 baris) | seluruh siklus `batch_produksi`: buat batch cutting/jahit (termasuk dari stok potongan & hijab), mulai/selesai proses, sync `stok_potongan`, stok kain (restock, kurangi), setor jahit parsial/final, steam, `completeSteamBatch` → `stok_barang_jadi`, pembuatan `reject_items` |
| `BarangJadiRepository` | stok barang jadi, `catatBarangKeluar` (FIFO, pengurangan stok hijab/aksesori) |
| `RejectRepository` | antrean & resolusi reject |
| `StokPotonganRepository`, `StokHijabRepository` | stok potongan, stok hijab |
| `PekerjaanSteamRepository` | CRUD pekerjaan Steam + dashboard belum dibayar (dibandingkan dengan `pembayaran_gaji`) |
| `HasilKerjaRepository` | `collectionGroup("riwayat_proses")` per uid + rentang tanggal |
| `MasterDataRepository`, `PenjualanRepository` | `model_baju`, `model_hijab`, `master_kain`, `pengaturan_penjualan` |
| `NotificationRepository` | `users/{uid}/notifikasi` |

Koleksi Firestore yang disentuh: `users`, `batch_produksi` (+ `riwayat_proses`), `stok_kain` (+ `riwayat`), `master_kain`, `model_baju`, `model_hijab`, `stok_hijab`, `stok_potongan`, `stok_barang_jadi`, `riwayat_barang_jadi`, `barang_keluar`, `reject_items` (+ `riwayat_resolusi`), `pekerjaan_steam`, `pembayaran_gaji`, `pengaturan_penjualan`, `transaksi_keuangan`, `users/{uid}/notifikasi`.

## Status Batch

`PENDING_KAIN → PENDING_CUTTING → CUTTING_IN_PROGRESS → CUTTING_DONE → JAHIT_IN_PROGRESS → JAHIT_DONE → STEAM_IN_PROGRESS → STEAM_DONE → COMPLETED` (lihat `StatusBatch.kt` dan `STATUS_LABEL` di web).

- Saat "mulai": simpan `penugasan.{cutting|jahit|steam}` = `{uid, nama}` pada batch.
- Saat "selesai"/setor: tulis dokumen di `batch_produksi/{id}/riwayat_proses` (`pcs_berhasil`, `pcs_reject`, `detail_ukuran`, `detail_reject`, `reject_attribusi`) — dibaca web untuk **penggajian dan performa**, jadi bentuknya tidak boleh berubah sepihak.
- Reject → `reject_items` (satu dokumen per batch+ukuran+event). Reject yang ditemukan di Steam dapat diatribusikan ke Jahit (`resolveRejectAttribusi`).
- Batch punya `jenis_produk` (`baju`/`hijab`; kosong = baju), `dari_potongan`, `pcs_saat_ini`, `sumber_cutting`. Hijab tidak punya ukuran.
- Operasi multi-dokumen harus memakai transaksi/batch Firestore, dan setiap perubahan stok mencatat riwayat (stok sebelum/sesudah).

## Konvensi

- UI berbahasa Indonesia. Nama field Firestore **snake_case** persis seperti di web (properti Kotlin ikut snake_case: `nama_model`, `jumlah_pcs`).
- Data class model punya nilai default untuk semua field agar `toObject()` Firestore bekerja.
- **Ukuran**: web memakai `XS`, `S/M`, `L/XL`, `XXL` (alias lama `S`, `M`, `L`, `XL`, `M/S` masih ada di data lama; `BarangJadiRepository.mergeLegacySizes` menggabungkannya). Samakan dengan `canonicalUkuran()` di web.
- Satu ViewModel per screen, state lewat `StateFlow`, listener realtime dengan `listenTo…` di repository.
- Fungsi repository mengembalikan `Result<T>`; ViewModel menampilkan error lewat Snackbar.
- Analytics lewat `util/AppAnalytics`; logging lewat Timber.

## Catatan & Peringatan

- **Tidak ada security rules di repo.** Karena app menulis langsung ke Firestore, rules di Firebase Console adalah satu-satunya pembatas akses; jangan menganggap guard role di UI sebagai keamanan.
- Repo ini sering punya perubahan yang belum di-commit; cek `git status` sebelum mengedit file model/repository.
- `RELEASE_PLAYSTORE.md` memuat langkah keystore & rilis. Jangan menulis password keystore ke file yang di-commit.
- Dokumen `app/ANDROID_PRD.md` dan `app/ANDROID_README.md` adalah ringkasan produk/setup; bila bertentangan dengan kode, kode yang benar.
