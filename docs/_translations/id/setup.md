---
title: Memasang dan menjalankan Porter
lang: id
translation_key: setup
language_name: Bahasa Indonesia
description: Unduh Porter dari GitHub Releases, lalu ikuti langkah berikut.
---
# Memasang dan menjalankan Porter
{: #install-and-start-porter }

Unduh Porter dari [GitHub Releases](https://github.com/d4rken-org/porter/releases), lalu ikuti langkah berikut.

## Pemasangan
{: #install }

1. Unduh APK Porter dari bagian **Assets** pada rilis. Arsip kode sumber ZIP dan TAR bukan aplikasi Android.
2. Buka APK di perangkat. Jika diminta Android, izinkan browser atau pengelola file memasang aplikasi dari sumber tersebut.
3. Buka Porter.

Untuk aplikasi yang mendukung Porter secara langsung, Porter saja sudah cukup. Jika hanya mendukung Shizuku, buka **Kompatibilitas Shizuku** pada build FOSS untuk memasang pendamping yang disertakan dan meninjau penggantian beserta impornya sebelum Shizuku dihapus. APK **Porter Compatibility** terpisah dari rilis yang sama juga tetap tersedia. Untuk pemasangan manual, hapus Shizuku terlebih dahulu: pendamping tidak dapat dipasang bersamaan dengannya. Biarkan pendamping terpasang selama menggunakan aplikasi tersebut dengan Porter. Lihat [panduan kompatibilitas](/compatibility).

## Memilih cara menjalankan
{: #choose-how-to-start }

Metode menjalankan muncul langsung di layar beranda selama layanan berhenti.

| Perangkat Anda | Metode |
| --- | --- |
| Android 11 atau lebih baru dengan proses debug nirkabel | [Proses debug nirkabel](#wireless-debugging) |
| Android 7.0 atau lebih baru dan komputer | [Proses debug USB](#with-a-computer) |
| Sudah di-root | [Root](#root) |

## Proses debug nirkabel
{: #wireless-debugging }

Anda memerlukan Wi-Fi dan Android 11 atau lebih baru. Beberapa produsen membatasi proses debug nirkabel; gunakan komputer jika fitur ini tidak tersedia.

1. Aktifkan **Opsi developer** di Setelan Android. Biasanya, buka **Tentang ponsel** dan ketuk **Nomor build** tujuh kali. Letaknya berbeda menurut perangkat.
2. Di Opsi developer, aktifkan **Proses debug USB** dan **Proses debug nirkabel**. Setujui permintaan otorisasi jaringan Android jika muncul.
3. Di Porter, ketuk **Penyambungan** pada bagian memulai melalui proses debug nirkabel. Izinkan notifikasi dan, jika diminta, akses perangkat di sekitar atau jaringan lokal.
4. Buka setelan **Proses debug nirkabel** Android, lalu ketuk **Sambungkan perangkat dengan kode penyambungan**. Biarkan dialog tetap terbuka.
5. Perluas notifikasi penyambungan Porter dan masukkan kode dari Android. Tunggu hingga penyambungan berhasil.
6. Kembali ke Porter dan ketuk **Mulai** pada bagian proses debug nirkabel.
7. Pastikan Porter menunjukkan bahwa layanan sedang berjalan.

Porter membiarkan setelan proses debug Android aktif saat berhenti. Anda dapat menonaktifkannya di Opsi developer ketika akses tersebut tidak lagi diperlukan. Agar proses debug USB dinonaktifkan setiap kali Anda menghentikan Porter, aktifkan opsi **Nonaktifkan proses debug USB saat dihentikan** di **Setelan**, **Memulai Porter**. Opsi ini berlaku untuk **Hentikan Porter**, [aksi STOP](#start-and-stop-from-other-apps), serta saat Porter berhenti sendiri setelah mulai saat boot, dan hanya jika Porter dimulai melalui ADB. Ini memutuskan komputer dan aplikasi yang menggunakan ADB, dan apa pun yang dijalankan melalui ADB akan berhenti. Porter membiarkan proses debug USB aktif selama layanan Shizuku asli yang dimulai melalui ADB berjalan. **Mulai saat boot**, watchdog, dan [mulai melalui otomatisasi](#start-and-stop-from-other-apps) dapat mengaktifkan kembali proses debug saat mencoba menjalankan Porter tanpa root. Agar proses debug tetap nonaktif, nonaktifkan **Mulai saat boot** dan **Watchdog** di **Setelan**, **Memulai Porter**, lalu nonaktifkan otomatisasi yang menjalankan Porter. Agar proses debug nirkabel dinonaktifkan setiap kali Porter dimulai melaluinya, aktifkan opsi **Nonaktifkan proses debug nirkabel** di **Setelan**, **Memulai Porter**. Ini memutuskan komputer dan aplikasi yang menggunakan proses debug nirkabel, dan Android mungkin meminta izin untuk jaringan lagi saat dimulai berikutnya, termasuk saat dimulai ulang secara otomatis.
{: #keep-debugging-off }

**Pertahankan ADB melalui TCP hingga dimulai ulang** (Setelan, Memulai Porter) memungkinkan Porter dimulai ulang tanpa Wi-Fi hingga perangkat dimulai ulang berikutnya. Setelah dimulai melalui proses debug nirkabel, Porter secara bawaan mengalihkan ADB ke port TCP 5555. Ini memulai ulang ADB: komputer dan aplikasi yang terhubung akan terputus, dan apa pun yang mereka jalankan melalui ADB akan berhenti. Porter menyebutkan apa yang dihentikan oleh peralihan, di output saat memulai atau, untuk memulai di latar belakang, di notifikasi. Porter melewati peralihan ini selama layanan Shizuku asli berjalan dan dimulai melalui ADB; Shizuku yang dimulai dengan root tetap berjalan. Hingga perangkat dimulai ulang, ADB tetap disetel ke port tersebut dan, selama proses debug USB aktif, mendengarkan di port itu tanpa enkripsi pada setiap jaringan yang disambungkan perangkat; koneksi tetap memerlukan otorisasi. Dengan **Nonaktifkan proses debug USB saat dihentikan**, port ditutup selama Porter berhenti dan terbuka lagi saat proses mulai berikutnya mengaktifkan kembali proses debug USB. Di **Port** pada **Status dan detail** setelan ini, pilih **Acak** agar setiap peralihan memakai port baru, yang lebih kecil kemungkinannya ditemukan pemindai jaringan, atau **Kustom** untuk port tetap pilihan Anda sendiri (1024 hingga 65535). Saat setelan ini dinonaktifkan, Porter menawarkan untuk langsung menutup port, yang akan menghentikan Porter. Penutupan memerlukan ADB yang dapat dijangkau: jika proses debug USB nonaktif, aktifkan lalu coba lagi, atau mulai ulang perangkat. Jika Android menanyakan "Izinkan proses debug USB?", izinkan. Jika Android kembali meminta izin proses debug nirkabel di jaringan ini, Porter tetap berjalan apa pun jawaban Anda. **Hentikan Porter setelah mulai saat boot**, di **Status dan detail**, memerlukan **Mulai saat boot**: Porter berhenti lagi tepat setelah dimulai saat boot melalui ADB di TCP, sehingga aplikasi otomatisasi dapat menjalankannya nanti tanpa Wi-Fi hingga perangkat dimulai ulang berikutnya. Porter tetap berjalan jika saat boot itu Porter dimulai melalui proses debug nirkabel, misalnya karena peralihan dilewati, atau jika aplikasi otomatisasi sudah meminta Porter.
{: #keep-adb-on-tcp-until-reboot }

Untuk menggabungkan setelan ini demi tujuan tertentu, seperti dimulai ulang tanpa Wi-Fi atau menjaga proses debug tetap nonaktif, lihat [Contoh penyiapan](/setup-examples).

Penyambungan biasanya cukup dilakukan sekali. Menjalankan layanan adalah langkah terpisah yang harus diulang setelah perangkat dimulai ulang. Jika Android melupakan penyambungan, ulangi langkah-langkah ini. Secara bawaan, Android mencabut otorisasi debug yang tidak digunakan selama 7 hari. Jika terkadang Anda tidak menjalankan Porter lebih lama dari itu, aktifkan **Disable adb authorization timeout** di Opsi developer. Ini menonaktifkan kedaluwarsa otomatis untuk semua otorisasi debug yang tersimpan, bukan hanya milik Porter, sehingga komputer dan aplikasi yang pernah Anda otorisasi tetap terotorisasi meskipun tidak digunakan.
{: #authorization-timeout }

Jika Anda memilih dialog dalam aplikasi di **Setelan**, **Memulai Porter**, **Metode penyambungan**, tunggu sampai dialog Porter menemukan layanan penyambungan, lalu masukkan kode di sana. Jika diminta port, gunakan port penyambungan dari dialog kode Android, bukan port koneksi di layar utama proses debug nirkabel.

### Android TV
{: #android-tv }

Pada TV dengan proses debug nirkabel, pilih **Penyambungan** di Porter dan ikuti petunjuk untuk mengaktifkan layanan aksesibilitas penyambungan. Dalam satu menit, buka **Opsi developer**, **Proses debug nirkabel**, lalu **Sambungkan perangkat dengan kode penyambungan**. Biarkan dialog itu terbuka selagi Porter membaca kode dan menyelesaikan penyambungan.

Porter menampilkan panel progres di atas layar kode penyambungan. Biarkan layar tersebut terbuka sampai hasil penyambungan muncul. Setelah itu Porter membuka layar hasil dan menonaktifkan layanan aksesibilitas penyambungan. Layar hasil memastikan kapan layanan tersebut nonaktif, terpisah dari berhasil atau tidaknya penyambungan. Pilih **Mulai** setelah berhasil, atau **Coba lagi** setelah kegagalan atau waktu habis. Jika Porter tidak terbuka otomatis, buka aplikasinya untuk melihat hasilnya. Untuk kontrol pemasangan yang tidak dapat dipilih dengan remote, lihat [peringatan pemasangan di TV](/troubleshooting#a-tv-installation-warning-cannot-be-selected-with-the-remote).

## Dengan komputer
{: #with-a-computer }

1. Pasang [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) dari Google di komputer.
2. Aktifkan Opsi developer dan **Proses debug USB** di perangkat Android.
3. Hubungkan perangkat dengan kabel USB data. Buka kuncinya dan setujui koneksi debug. Hanya izinkan komputer yang Anda percaya.
4. Buka terminal di folder Platform-Tools dan jalankan `adb devices`. Di Windows PowerShell gunakan `./adb.exe devices`; di macOS atau Linux gunakan `./adb devices` jika ADB tidak ada di PATH.
5. Di Porter, cari bagian memulai dengan komputer dan ketuk **Lihat perintah**. Jalankan perintah itu persis di komputer, dengan menyesuaikan awalan program `adb` seperti di atas jika diperlukan.
6. Pastikan Porter berjalan. Setelah itu kabel dapat dilepas.

Jika beberapa perangkat terhubung, sisipkan `-s DEVICE_SERIAL` tepat setelah `adb` dalam perintah. Gunakan nomor seri dari `adb devices` untuk perangkat yang menjalankan Porter.

Ambil perintah baru dari Porter setelah memperbarui atau memasangnya ulang. Jalur file dapat berubah. Jangan gunakan perintah yang disalin dari Shizuku atau pemasangan lain.

## Root
{: #root }

Metode ini untuk perangkat yang sudah memiliki akses root berfungsi. Memasang Porter tidak melakukan root pada perangkat.

1. Buka Porter dan ketuk **Mulai** pada bagian root.
2. Setujui permintaan Porter di pengelola root.
3. Pastikan Porter berjalan dan menunjukkan root sebagai mode layanan.

Hentikan layanan Porter sebelum beralih antara root dan akses debug.

## Mengizinkan aplikasi
{: #allow-an-app }

Buka aplikasi yang ingin digunakan, aktifkan integrasi Porter atau Shizuku, lalu setujui permintaan akses Porter. Hanya izinkan aplikasi tepercaya: aplikasi tersebut dapat menjalankan tugas dengan hak debug atau root Porter.

Untuk mencabut akses, ketuk **Aplikasi** di Porter dan nonaktifkan izin aplikasi terkait. Porter dan Shizuku menyimpan persetujuan secara terpisah.

Untuk menjeda akses semua aplikasi, nonaktifkan **Izinkan akses aplikasi** di bagian atas layar itu. Izin masing-masing aplikasi tetap tersimpan. Aktifkan kembali untuk melanjutkan akses. Perintah shell yang sudah dimulai dapat tetap berjalan selama jeda.

Jika aplikasi menyediakan pemilih layanan, pilih Porter. Ikuti petunjuk aplikasi tersebut. Jika perubahan memerlukan mulai ulang aplikasi, gunakan **Paksa berhenti** di Setelan aplikasi Android lalu buka kembali.

## Menghentikan Porter
{: #stop-porter }

Ketuk kartu yang menunjukkan Porter sedang berjalan, lalu pilih **Hentikan Porter**. Aplikasi yang terhubung kehilangan akses sampai Anda menjalankan Porter kembali.

## Menjalankan dan menghentikan dari aplikasi lain
{: #start-and-stop-from-other-apps }

Aplikasi otomatisasi dapat menjalankan dan menghentikan Porter dengan mengirim broadcast. Buka **Setelan**, **Kontrol Porter dengan aplikasi otomatisasi** di Porter untuk melihat nilai yang perlu digunakan:

- Aksi: `eu.darken.porter.START` atau `eu.darken.porter.STOP`
- Paket: `eu.darken.porter`
- Target: Broadcast Receiver
- Ekstra: string bernama `auth` yang berisi token yang ditampilkan di Porter

Contohnya, dari komputer:

```sh
adb shell am broadcast -a eu.darken.porter.START -p eu.darken.porter --es auth YOUR_TOKEN
```

Porter mengabaikan broadcast tanpa token yang benar. Token yang salah memunculkan notifikasi; broadcast tanpa ekstra `auth`, atau dengan ekstra kosong, diabaikan tanpa notifikasi. Aplikasi apa pun yang mengetahui token dapat menjalankan atau menghentikan Porter, jadi rahasiakan token tersebut. **Buat ulang token?** menggantinya; perbarui otomatisasi Anda setelahnya.

Menjalankan dengan cara ini sama seperti **Mulai saat boot** di **Setelan**, **Memulai Porter**: dengan root jika terakhir kali Anda menjalankan Porter dengan root, dan jika tidak, melalui akses debug. Jika perangkat sudah menerima ADB melalui port TCP, misalnya setelah dialihkan oleh [**Pertahankan ADB melalui TCP hingga dimulai ulang**](#wireless-debugging), Porter menggunakan port tersebut; cara ini tidak memerlukan Wi-Fi dan juga berfungsi sebelum Android 11, termasuk di Android TV lama. Jika tidak, diperlukan Android 11 atau lebih baru, Wi-Fi, dan Porter yang sudah disambungkan melalui proses debug nirkabel, meskipun biasanya Anda menjalankan Porter dari komputer. Jalankan Porter sendiri sekali hingga berhasil sebelum mengandalkan otomatisasi. Mulai melalui otomatisasi tidak berpengaruh pada pengguna Android sekunder.

## Memperbarui Porter
{: #update-porter }

Pasang APK baru di atas aplikasi yang ada, lalu jalankan Porter kembali. Jika menggunakan Porter Compatibility, perbarui dari rilis yang sama. Android memerlukan tanda tangan yang cocok untuk pembaruan; lihat [masalah pemasangan](/troubleshooting#android-wont-install-an-apk) jika ditolak.
