# Kasaku

**Aplikasi Android pencatat keuangan pribadi & usaha kecil (local-first) dengan scan struk & screenshot mutasi otomatis berbasis Gemini AI.**

---

## Kenapa Saya Membuat Kasaku?

Aplikasi ini lahir dari keresahan yang sangat dekat dengan keseharian saya:

1. **Tampilan aplikasi keuangan kebanyakan standar atau kurang menarik — dan yang bagus sering berbayar.**  
   Banyak aplikasi pencatat pengeluaran punya UI yang kaku/jadul, penuh iklan, atau mengunci fitur-fitur penting di balik langganan bulanan. Saya ingin aplikasi yang enak dilihat, responsif di 120Hz, dan punya karakter visual yang jelas (Memphis neo-brutalist, Dark & Light mode).
2. **Uang di rekening berkurang, tapi sering lupa dipakai belanja apa.**  
   Pemasukan dan pengeluaran jalan terus, tapi di akhir bulan bingung ke mana perginya uang karena tidak tercatat rapi.
3. **Malas mengetik belanjaan satu per satu ke aplikasi.**  
   Jujur, hambatan terbesar mencatat keuangan adalah rasa malas input manual setiap habis beli sesuatu. Karena itu Kasaku dirancang supaya cukup **foto struk belanja** atau **screenshot mutasi BCA / QRIS / e-wallet**, lalu **Gemini AI** (pakai API Key pribadi yang gratis dari Google AI Studio) langsung menganalisa gambar, memecah daftar item, memilih kategori, dan membuat draft transaksi otomatis.
4. **Kenapa Open Source?**  
   Proyek ini dibuat dengan banyak bantuan AI. Karena itu saya ingin membagikannya secara **gratis dan open-source (MIT License)** supaya siapa pun yang punya keresahan sama bisa langsung memakai, belajar, atau memodifikasinya sesuai kebutuhan.

---

## Fitur Utama (Public Open-Source Edition)

- **100% Local-First & Privat**: Semua data tersimpan lokal di HP kamu (SQLite / Room). Tidak ada server pihak ketiga yang mengintip data keuanganmu.
- **Scan Struk & Screenshot Mutasi dengan Gemini AI (BYOK)**:
  - Masukkan Gemini API Key milikmu sendiri (tersimpan terenkripsi di Android Keystore).
  - Tidak punya API key? Tetap bisa scan secara **offline** memakai on-device ML Kit OCR.
- **Auto-Capture Notifikasi (Opsional)**: Menangkap notifikasi mutasi bank/e-wallet sebagai draft yang bisa kamu konfirmasi sebelum masuk pembukuan.
- **Dua Buku Terpisah (Pribadi & Usaha)**:
  - **Buku Pribadi**: grafik harian 7 hari, pie chart kategori, arsip bulanan otomatis setiap tanggal 1.
  - **Buku Usaha**: pencatatan pesanan pelanggan, status lunas/belum bayar, kalkulator **HPP (COGS)**, stok bahan/kemasan, dan pembagian modal + bagi hasil mitra.
- **Pencarian, Filter Rentang Tanggal, & Urutkan**: Cari transaksi/pesanan berdasarkan nama, filter dari tanggal berapa sampai tanggal berapa, dan urutkan Terbaru / Terlama.
- **Backup & Restore JSON**: Ekspor seluruh data lokal ke 1 file `.json` untuk cadangan saat ganti HP, dan pulihkan kapan saja.
- **Bilingual (Indonesia & English)** + **Dark / Light / Auto Theme** + **Android Home Screen Widgets**.

---

## Cara Pakai Cepat

1. Download APK terbaru dari halaman **Releases** (`kasaku-oss-v*.apk`) dan pasang di HP Android (Android 8.0+ / API 26+).
2. (Opsional tapi sangat disarankan) Ambil **Gemini API Key gratis** di [Google AI Studio](https://aistudio.google.com/apikey).
3. Buka **Setelan → Gemini AI OCR** → tempel API Key → klik **Fetch Models** → pilih model Flash → **Simpan**.
4. Mulai catat transaksi lewat tombol **`+`**, **Foto Struk**, atau **Screenshot Mutasi**.

---

## Cara Build dari Source

### Prasyarat
- JDK 17 atau 21
- Android SDK (compileSdk 35, minSdk 26)

### Build Open-Source Edition (`oss`)
```bash
./gradlew testOssDebugUnitTest assembleOssRelease
```
APK hasil build berada di:
`app/build/outputs/apk/oss/release/app-oss-release.apk`

---

## English Summary

**Kasaku** is an open-source, local-first Android personal & small-business expense tracker built with Kotlin, Jetpack Compose, Room, and a bold Memphis neo-brutalist UI.

I built Kasaku out of everyday frustration: most finance apps either look generic or lock basic features behind paywalls, and manually typing every purchase is tedious enough that we stop tracking altogether. With Kasaku, you simply snap a receipt or screenshot a bank/QRIS mutation and let **Gemini AI** (using your own free API key, with on-device OCR fallback) extract, categorize, and draft the transaction for you. Because this project was heavily built with AI assistance, I'm releasing it open-source under the MIT license for anyone to use and adapt freely.

---

## Lisensi

Dirilis di bawah lisensi [MIT](LICENSE).
