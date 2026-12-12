# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Karyawan produksi Zarqa (kepala cutting, jahit, steam) dan admin gudang, memakai HP di tempat kerja untuk mencatat hasil kerja dan melihat upah.

## Product Purpose

Pasangan aplikasi web Zarqa ERP: pekerja mencatat produksi langsung dari HP ke Firebase yang sama. Berhasil bila pekerja bisa mencatat dengan cepat dan tahu pendapatannya hari ini, minggu ini, bulan ini, dan totalnya.

## Capabilities and Constraints

- Kotlin + Jetpack Compose, Material 3.
- Kontrak data Firestore harus sama dengan repo web `zarqa-erp-web`.
- Steam mencatat baju (model, warna, ukuran) dan hijab (model, warna; satu ukuran).
- Ada banner iklan di bawah layar pekerja; navigasi tidak ditaruh menempel di atasnya.

## Brand Commitments

Tampilan mengikuti web: dunia "Batik Indigo" (lihat `DESIGN.md` di repo web). Bahasa Indonesia sehari-hari.

## Product Principles

- Satu layar satu pekerjaan; jangan membuat pekerja kewalahan.
- Upah terlihat jelas dengan bahasa awam.
- Target sentuh besar untuk dipakai sambil bekerja.

## Accessibility & Inclusion

Kontras cukup, target sentuh minimal 48dp, informasi tidak hanya lewat warna.
