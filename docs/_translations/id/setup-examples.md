---
title: Contoh penyiapan
lang: id
translation_key: setup-examples
language_name: Bahasa Indonesia
description: Contoh langkah demi langkah yang menggabungkan setelan memulai Porter untuk tujuan umum.
---
# Contoh penyiapan
{: #setup-examples }

Setiap penyiapan di bawah ini berawal dari Porter yang sudah berfungsi: sudah dipasang dan pernah berhasil dijalankan sekali. Jika belum, ikuti [Memasang dan menjalankan Porter](/setup) terlebih dahulu. Mulai otomatis hanya berfungsi pada pengguna utama perangkat. Mulai otomatis menggunakan root jika terakhir kali Anda menjalankan Porter dengan root. Jika tidak, kecuali perangkat sudah disetel untuk menggunakan ADB melalui port TCP, Porter perlu [disambungkan melalui proses debug nirkabel](/setup#wireless-debugging), meskipun biasanya Anda menjalankannya dari komputer.

| Saya ingin Porter… | Penyiapan |
| --- | --- |
| berjalan sepanjang waktu, juga setelah perangkat dimulai ulang | [Selalu berjalan](#always-running) |
| kembali berjalan saat saya jauh dari Wi-Fi | [Dimulai ulang tanpa Wi-Fi](#restarts-without-wi-fi) |
| hanya berjalan selama aplikasi atau otomatisasi memerlukannya | [Dimulai sesuai permintaan](#started-on-demand) |
| menyisakan akses debug terbuka sesedikit mungkin | [Proses debug nonaktif saat tidak diperlukan](#debugging-off-when-not-needed) |
| dimulai setelah perangkat dimulai ulang tanpa Wi-Fi sama sekali | [Tanpa Wi-Fi setelah perangkat dimulai ulang](#no-wi-fi-after-a-restart) |

## Selalu berjalan
{: #always-running }

Porter dimulai setelah perangkat dimulai ulang dan dimulai lagi jika berhenti secara tak terduga.

Berfungsi dengan: root, atau proses debug nirkabel di Android 11 atau lebih baru (Android TV: 13 atau lebih baru) dengan Wi-Fi setelah perangkat dimulai ulang. Android TV lama juga dapat menggunakan penyiapan ini jika sudah menerima ADB melalui TCP.

1. Di **Setelan**, **Memulai Porter**, aktifkan **Mulai saat boot** dan **Watchdog**. Jika Anda menggunakan **Pertahankan ADB melalui TCP hingga dimulai ulang**, buka **Status dan detail** setelan tersebut dan pastikan **Hentikan Porter setelah mulai saat boot** nonaktif.
2. Jika Porter menampilkan **Operasi latar belakang** atau **Peringatan latar belakang** di **Setelan**, **Memulai Porter**, ketuk item itu dan ikuti langkahnya. Tanpa itu, Android dapat menghentikan Porter di latar belakang, dan Porter tidak dapat memberi tahu Anda saat proses mulai gagal.
3. Tanpa root, jika Porter mungkin tidak dijalankan selama lebih dari 7 hari, aktifkan **Disable adb authorization timeout** di Opsi developer; jika tidak, Android akan melupakan penyambungan. Ini juga membuat setiap komputer dan aplikasi yang pernah Anda otorisasi tetap terotorisasi meskipun tidak digunakan. [Selengkapnya tentang kedaluwarsa otorisasi](/setup#authorization-timeout).

Tanpa root, mulai otomatis memerlukan Wi-Fi kecuali ADB sudah disetel untuk menggunakan port TCP. Untuk proses debug nirkabel, Porter menunggu jaringan yang dianggap Android tidak berkuota. Di Android 11 dan 12, Android meminta Anda mengizinkan jaringan Wi-Fi lagi setiap kali perangkat dimulai ulang; ketuk **Izinkan** saat permintaan muncul. Agar Porter juga dapat dimulai ulang sepanjang hari tanpa Wi-Fi, tambahkan [Dimulai ulang tanpa Wi-Fi](#restarts-without-wi-fi).

## Dimulai ulang tanpa Wi-Fi
{: #restarts-without-wi-fi }

Setiap kali perangkat dimulai ulang, jalankan Porter sekali melalui proses debug nirkabel dengan Wi-Fi. Porter lalu mencoba mengalihkan ADB ke TCP. Setelah peralihan berhasil, watchdog dan aplikasi otomatisasi dapat menjalankan Porter lagi tanpa jaringan apa pun hingga perangkat dimulai ulang berikutnya.

Berfungsi dengan: Android 11 atau lebih baru; di Android TV, Android 13 atau lebih baru.

1. Di **Setelan**, **Memulai Porter**, aktifkan **Pertahankan ADB melalui TCP hingga dimulai ulang** dan konfirmasi.
2. Opsional: sebelum menjalankan Porter, buka **Status dan detail** dan pilih **Acak** di **Port**. Setiap peralihan lalu memilih port baru, yang lebih kecil kemungkinannya ditemukan pemindai jaringan. Mengubah pilihan ini tidak memindahkan port yang sudah terbuka.
3. Setelah mengaktifkan setelan ini, jalankan Porter melalui proses debug nirkabel. Jika Porter sudah berjalan dan ADB belum di TCP, hentikan Porter lalu jalankan lagi. Setiap kali perangkat dimulai ulang, lakukan ini sendiri atau biarkan **Mulai saat boot** melakukannya. Menjalankan dari komputer atau dengan root tidak mengalihkan ADB ke TCP.
4. Buka **Status dan detail** dan pastikan ADB disetel untuk menggunakan port TCP. Porter melewati peralihan selama layanan Shizuku asli berjalan dan dimulai melalui ADB.

Hingga perangkat dimulai ulang berikutnya, ADB tetap disetel untuk menggunakan port tersebut. Selama proses debug USB aktif, ADB menerima koneksi di port itu dari setiap jaringan yang disambungkan perangkat, tanpa enkripsi, bahkan saat Porter berhenti. Dengan **Nonaktifkan proses debug USB saat dihentikan**, Porter mencoba menonaktifkan proses debug USB saat Anda menghentikannya. Port tertutup saat proses debug USB dinonaktifkan dan terbuka lagi saat proses debug USB diaktifkan kembali. Komputer yang belum pernah Anda izinkan tetap memerlukan persetujuan Anda di perangkat. Setiap peralihan memulai ulang ADB, yang memutuskan komputer dan menghentikan apa pun lainnya yang dijalankan melalui ADB. Gunakan ini hanya jika Anda memercayai jaringan yang Anda sambungkan. Untuk menghapus konfigurasi TCP sebelum perangkat dimulai ulang berikutnya, nonaktifkan **Pertahankan ADB melalui TCP hingga dimulai ulang** dan pilih **Tutup sekarang**. Ini memulai ulang ADB, yang menghentikan Porter dan apa pun lainnya yang dijalankan melalui ADB. Pastikan Porter melaporkan bahwa port sudah ditutup. Jika Porter tidak dapat menjangkau ADB karena proses debug USB nonaktif, aktifkan proses debug USB lalu coba lagi, atau mulai ulang perangkat. Mengaktifkan kembali proses debug USB membuka port itu lagi untuk sementara. [Selengkapnya tentang mempertahankan ADB melalui TCP](/setup#keep-adb-on-tcp-until-reboot).

## Dimulai sesuai permintaan
{: #started-on-demand }

Aplikasi otomatisasi atau aplikasi yang mendukungnya menjalankan layanan Porter saat memerlukan akses ADB dan menghentikannya setelah itu. Setelah ADB berada di TCP, cara ini juga berfungsi tanpa Wi-Fi.

Berfungsi dengan: Android 11 atau lebih baru dengan Wi-Fi saat perangkat dimulai; di Android TV, Android 13 atau lebih baru.

1. Siapkan [Dimulai ulang tanpa Wi-Fi](#restarts-without-wi-fi) dengan **Mulai saat boot** aktif. **Watchdog** boleh dibiarkan nonaktif.
2. Di **Pertahankan ADB melalui TCP hingga dimulai ulang**, **Status dan detail**, aktifkan **Hentikan Porter setelah mulai saat boot**.
3. Buka **Setelan**, **Kontrol Porter dengan aplikasi otomatisasi**, lalu masukkan token di aplikasi otomatisasi atau aplikasi yang menjalankan Porter. [Detail broadcast](/setup#start-and-stop-from-other-apps).
4. Opsional: di **Setelan**, **Memulai Porter**, aktifkan **Nonaktifkan proses debug USB saat dihentikan**. Saat aplikasi menghentikan Porter atau Porter berhenti sendiri setelah mulai saat boot, Porter mencoba menonaktifkan proses debug USB. Ini menutup port TCP hingga proses debug USB diaktifkan kembali. Ini juga memutuskan komputer dan aplikasi yang menggunakan ADB dan menghentikan apa pun lainnya yang dijalankan melalui ADB.

Setelah perangkat dimulai ulang, Porter dimulai otomatis dan berhenti lagi jika proses mulai itu melalui ADB di TCP. Porter tetap berjalan jika justru dimulai melalui proses debug nirkabel, atau jika aplikasi otomatisasi sudah memintanya dimulai. Tanpa langkah 4, menghentikan Porter tidak menutup port TCP; port tetap terbuka hingga perangkat dimulai ulang berikutnya kecuali Anda menutupnya lebih awal. Dengan langkah 4, proses mulai tanpa root mengaktifkan kembali proses debug USB jika Porter masih dapat mengubah setelan tersebut. Jika tidak, aktifkan di Opsi developer dan jalankan Porter sendiri sekali. Aplikasi apa pun yang mengetahui token dapat menjalankan dan menghentikan Porter, jadi masukkan token hanya di aplikasi yang Anda percaya.

## Proses debug nonaktif saat tidak diperlukan
{: #debugging-off-when-not-needed }

Porter menonaktifkan proses debug nirkabel setelah dimulai melaluinya dan mencoba menonaktifkan proses debug USB saat Anda menghentikan Porter. Mengaktifkan setelan ini tidak mengubah Porter yang sedang berjalan; setelan berlaku mulai dari proses mulai atau penghentian berikutnya.

Berfungsi dengan: Android 11 atau lebih baru; di Android TV, Android 13 atau lebih baru. Langkah 2 juga berfungsi di ponsel lama.

1. Di **Setelan**, **Memulai Porter**, aktifkan **Nonaktifkan proses debug nirkabel**.
2. Aktifkan **Nonaktifkan proses debug USB saat dihentikan**. Opsi ini berlaku saat Anda menghentikan Porter, saat aplikasi otomatisasi menghentikannya, dan saat Porter berhenti sendiri setelah mulai saat boot, tetapi hanya jika Porter dimulai melalui ADB. Opsi ini tidak mengubah proses debug USB setelah Porter dimulai dengan root. Opsi ini juga membiarkan proses debug USB aktif selama layanan Shizuku asli yang dimulai melalui ADB berjalan, jika Porter tidak dapat memeriksa apa yang berjalan melalui ADB, atau jika proses mulai lain sudah menunggu.
3. Opsional: siapkan juga [Dimulai ulang tanpa Wi-Fi](#restarts-without-wi-fi). Setelah Porter mengalihkan ADB ke TCP, proses mulai berikutnya dapat menggunakan port itu tanpa mengaktifkan kembali proses debug nirkabel. Hingga perangkat dimulai ulang berikutnya, ADB mendengarkan di port itu, tanpa enkripsi, pada setiap jaringan yang disambungkan perangkat selama proses debug USB aktif. Saat langkah 2 menonaktifkan proses debug USB, port tertutup hingga proses debug USB diaktifkan kembali. Jika Android kembali meminta izin proses debug nirkabel di jaringan ini setelah Porter berjalan di TCP, ketuk **Batal**; Porter tetap berjalan.

Menonaktifkan proses debug nirkabel memutuskan komputer dan aplikasi yang menggunakannya. Menonaktifkan proses debug USB memutuskan komputer dan aplikasi yang menggunakan ADB dan menghentikan apa pun yang dijalankan melalui ADB. Tanpa root, **Mulai saat boot**, watchdog, dan mulai melalui otomatisasi dapat mengaktifkan kembali proses debug USB. Jika ADB belum disetel untuk menggunakan port TCP, ketiganya juga dapat mengaktifkan kembali proses debug nirkabel. Android kemudian mungkin meminta Anda mengizinkan jaringan lagi. Proses debug USB tetap aktif selama Porter berjalan melalui akses debug, karena Porter memerlukannya.

Agar proses debug benar-benar tetap nonaktif, nonaktifkan **Mulai saat boot** dan **Watchdog**, nonaktifkan otomatisasi yang menjalankan Porter, lalu hentikan Porter. Jika proses debug masih aktif setelah itu, misalnya tanpa langkah 2 atau setelah Porter dimulai dengan root, nonaktifkan di Opsi developer. [Selengkapnya tentang setelan proses debug](/setup#keep-debugging-off).

## Tanpa Wi-Fi setelah perangkat dimulai ulang
{: #no-wi-fi-after-a-restart }

Dengan root, Porter dimulai setelah perangkat dimulai ulang tanpa menunggu Wi-Fi: jalankan Porter dengan root sekali, lalu aktifkan **Mulai saat boot**.

Tanpa root, mulai otomatis memerlukan Wi-Fi setelah perangkat dimulai ulang kecuali perangkat sudah menerima ADB melalui port TCP. Android menutup port sementara yang dibuka oleh **Pertahankan ADB melalui TCP hingga dimulai ulang** saat perangkat dimulai ulang. Anda tetap dapat menjalankan Porter secara manual dari komputer melalui USB tanpa Wi-Fi; lihat [Dengan komputer](/setup#with-a-computer).
