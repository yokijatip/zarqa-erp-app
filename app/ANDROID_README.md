# Zarqa Production — Android (Aplikasi Karyawan)

Aplikasi Android untuk karyawan pabrik busana Muslim **Zarqa**: kepala cutting, jahit, steam, dan admin gudang. Kotlin + Jetpack Compose (Material 3), MVVM, terhubung ke Firebase project yang **sama** dengan ERP web.

Panduan teknis lengkap untuk developer/AI agent ada di [`../CLAUDE.md`](../CLAUDE.md). Ruang lingkup produk ada di [`ANDROID_PRD.md`](ANDROID_PRD.md). Langkah rilis ada di [`../RELEASE_PLAYSTORE.md`](../RELEASE_PLAYSTORE.md).

## Konteks Sistem

| Bagian | Tech | Pengguna |
|--------|------|----------|
| ERP Web (`C:\Dev\Web\zarqa-erp-web`) | SvelteKit + Firebase | admin_gudang, admin_hr, admin_keuangan, owner, developer |
| Aplikasi ini | Android Kotlin Compose | kepala_cutting, kepala_jahit, kepala_steam, admin_gudang (+ owner/developer) |

Data ditulis langsung ke Firestore dari app, dan langsung terlihat di web (dan sebaliknya).

## Setup

1. Android Studio (pakai JBR bawaan untuk JDK).
2. `app/google-services.json` (production) dan `app/google-services-development.json` harus ada. Keduanya dari Firebase project Zarqa yang sama dengan web.
3. Buat `local.properties` (tidak di-commit). Untuk debug cukup `sdk.dir`. Untuk **release** isi juga:

   ```properties
   ADMOB_APP_ID=
   ADMOB_BANNER_WORKER_ID=
   RELEASE_STORE_FILE=upload-keystore.jks
   RELEASE_STORE_PASSWORD=
   RELEASE_KEY_ALIAS=
   RELEASE_KEY_PASSWORD=
   # opsional: pakai iklan asli di debug
   ADMOB_USE_REAL_ADS_IN_DEBUG=false
   ```

4. Jalankan:

   ```powershell
   .\gradlew.bat assembleDebug
   .\gradlew.bat installDebug
   ```

Spesifikasi: `applicationId com.yoki.zarqaproduction`, `minSdk 28`, `targetSdk 36`, ABI `arm64-v8a`.

## Tech Stack

Kotlin · Jetpack Compose + Material 3 · Navigation Compose · ViewModel + StateFlow + Coroutines · Firebase Auth / Firestore / Messaging (FCM) / Analytics / Performance · Lottie · Timber · SplashScreen API · AdMob (banner) · Amazon Appstore SDK.

## Fitur per Role

| Role | Fitur |
|------|-------|
| `kepala_cutting` | Daftar batch cutting, mulai cutting, setor hasil (pcs berhasil/reject per ukuran) → hasil masuk `stok_potongan` |
| `kepala_jahit` | Order jahit dari stok potongan, mulai jahit, setor parsial / final, reject |
| `kepala_steam` | Catat pekerjaan Steam mandiri, lihat/edit pekerjaan, total belum dibayar |
| `admin_gudang` / `owner` / `developer` | Tab Stok Jadi, Barang Keluar, Stok Hijab, Stok Kain, Produksi (pembagian kain cutting, reject) |
| Semua pekerja | Hasil Kerja Saya (riwayat & rekap), inbox notifikasi (FCM) |
| Role lain | Halaman "Akun aktif" (`RoleHomeScreen`) |

## Koleksi Firestore

`users`, `batch_produksi` (+ sub `riwayat_proses`), `stok_kain`, `master_kain`, `model_baju`, `model_hijab`, `stok_hijab`, `stok_potongan`, `stok_barang_jadi`, `riwayat_barang_jadi`, `barang_keluar`, `reject_items`, `pekerjaan_steam`, `pembayaran_gaji`, `pengaturan_penjualan`, `transaksi_keuangan`, `users/{uid}/notifikasi`.

Bentuk dokumen mengikuti tipe di web: `C:\Dev\Web\zarqa-erp-web\src\lib\types\index.ts`.

## Status Batch

`PENDING_KAIN → PENDING_CUTTING → CUTTING_IN_PROGRESS → CUTTING_DONE → JAHIT_IN_PROGRESS → JAHIT_DONE → STEAM_IN_PROGRESS → STEAM_DONE → COMPLETED`
