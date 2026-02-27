# Play Store Release Guide (Zarqa Production)

## 1) Siapkan keystore release (sekali saja)

Jalankan di PowerShell:

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair `
  -v `
  -keystore "C:\Dev\Android\zarqa-erp-app\app\upload-keystore.jks" `
  -alias "upload" `
  -keyalg RSA `
  -keysize 2048 `
  -validity 10000
```

Simpan file `upload-keystore.jks` dengan aman (backup di tempat terpisah).

## 2) Isi `local.properties`

Tambahkan konfigurasi berikut:

```properties
ADMOB_APP_ID=ca-app-pub-xxxxxxxxxxxxxxxx~yyyyyyyyyy
ADMOB_BANNER_WORKER_ID=ca-app-pub-xxxxxxxxxxxxxxxx/zzzzzzzzzz

RELEASE_STORE_FILE=upload-keystore.jks
RELEASE_STORE_PASSWORD=your_store_password
RELEASE_KEY_ALIAS=upload
RELEASE_KEY_PASSWORD=your_key_password
```

## 3) Naikkan versi aplikasi

Edit file `app/build.gradle.kts`:
- `versionCode` harus naik setiap rilis.
- `versionName` isi versi yang ditampilkan ke user.

Contoh:
- `versionCode = 2`
- `versionName = "1.0.1"`

## 4) Build AAB release

```powershell
.\gradlew.bat :app:bundleRelease
```

Output AAB:

`app/build/outputs/bundle/release/app-release.aab`

## 5) Upload ke Play Console

1. Masuk ke Play Console.
2. Buat app baru (atau pilih app yang sudah ada).
3. Buka `Testing > Internal testing` (disarankan untuk rilis pertama).
4. `Create new release` lalu upload `app-release.aab`.
5. Isi release notes.
6. Lengkapi bagian wajib:
   - App access (karena aplikasi login)
   - Data safety
   - Ads declaration (`Contains ads = Yes`)
   - Privacy policy URL
7. Submit ke review.

## 6) Fingerprint untuk Firebase/Auth (opsional tapi sering dibutuhkan)

Ambil SHA-1/SHA-256:

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -list -v `
  -keystore "C:\Dev\Android\zarqa-erp-app\app\upload-keystore.jks" `
  -alias "upload"
```

Tambahkan fingerprint ke Firebase Console jika fitur auth/provider membutuhkannya.
Catatan: untuk keystore default PKCS12, gunakan password yang sama untuk
`RELEASE_STORE_PASSWORD` dan `RELEASE_KEY_PASSWORD`.
