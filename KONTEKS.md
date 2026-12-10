# BlokWeb: konteks proyek

Terakhir diperbarui: 2026-12-10

## Tujuan
Aplikasi Android pribadi untuk membatasi diri sendiri. Setiap kali pemilik HP mencoba membuka web, aplikasi, atau menginstal sesuatu yang sudah ia larang sendiri, layar dilempar ke Home (`performGlobalAction(GLOBAL_ACTION_HOME)`). Pemilik ingin benar-benar tidak bisa melewatinya, jadi ada proteksi diri.

## Lingkungan
- HP: Android 9, arm64. Chrome versi terbaru. Harus tetap jalan walau versi Chrome berubah.
- Tidak punya PC. Kode ditulis dan di-push dari Termux. APK dibangun GitHub Actions (debug APK).
- Stack: Java tanpa AndroidX, AGP 8.1.4, Gradle 8.4, JDK 17, compileSdk 34, targetSdk 33, minSdk 21. Package `com.blok.web`.
- Bahasa kerja: Indonesia. Perubahan selalu diberikan sebagai skrip Termux (heredoc) berisi file lengkap, bukan potongan.

## Tiga tipe pemblokiran
1. Pencarian di Chrome
   - URL bar Chrome memuat domain di `[domain]` lalu Home. URL dibaca lewat id `url_bar`, cadangannya semua `EditText`.
2. Pengunduhan di Play Store dan paksa blokir install di luar Play Store
   - Play Store, mengetik: kata terlarang (atau awalan >= 80% kata itu, mis. "oper" untuk "opera") di kolom pencarian lalu Home.
   - Play Store, halaman detail: Home jika tepat 1 tombol Install, nama terlarang ada di 45% layar atas, layar BUKAN halaman daftar (tab bawah >= 3 terlihat), dan tidak ada penanda iklan di atas.
   - Penginstal paket (APK dari luar Play Store), mode paksa: semua layar penginstal lalu Home. Pengecualian: pembaruan BlokWeb sendiri (layar memuat kata di `[kata_diri]`) dan layar copot aplikasi lain (`[kata_uninstall]`).
3. Membuka aplikasi yang diblokir
   - Package di `[app]` lalu Home saat jendelanya muncul.
   - Home langsung saat ikonnya diklik di launcher atau recents. Label ikon diambil otomatis dari package di `[app]`, ditambah `[app_nama]`. Dibuat karena beberapa aplikasi (mis. Tor Browser) lambat memunculkan jendela.
   - `com.blok.web` ada di `[app]` sehingga mengklik BlokWeb sendiri juga langsung ke Home (MainActivity juga memanggil Home jika layanan aktif).

Lapisan tambahan:
- NextDNS (Pengaturan, DNS pribadi) memblokir domain di seluruh sistem.
- Proteksi diri: layar Pengaturan yang memuat kata di `[kata_proteksi]` (blokweb, dns pribadi, nextdns) lalu Home, jadi layanan tidak bisa dimatikan atau dicopot dan DNS tidak bisa diubah. Chrome yang menampilkan "secure dns" lalu Home.

## Struktur berkas
    BlokWeb/
      KONTEKS.md
      settings.gradle  build.gradle  gradle.properties  .gitignore
      .github/workflows/build.yml          (build debug APK, upload artifact BlokWeb)
      app/build.gradle
      app/src/main/AndroidManifest.xml
      app/src/main/assets/config.txt       (semua daftar dan opsi)
      app/src/main/res/xml/accessibility_config.xml
      app/src/main/res/values/strings.xml
      app/src/main/java/com/blok/web/
        BlokService.java   layanan aksesibilitas, semua logika deteksi
        Config.java        pembaca config.txt (kata utuh, awalan, opsi)
        MainActivity.java  Home jika layanan aktif, selain itu buka Aksesibilitas
        Notif.java         kanal dan notifikasi
        Watchdog.java      JobService pengecek layanan mati
        BootReceiver.java  menjadwalkan ulang Watchdog saat boot

## Cara kerja inti
- Layanan menerima event window state, content changed, dan view clicked.
- Untuk package yang dipantau, snapshot teks layar dikumpulkan (batas kedalaman dan jumlah node, hanya node terlihat), lalu dicocokkan sebagai kata utuh huruf kecil.
- Polling 120 ms selama layar dipantau di depan, berhenti otomatis saat layar stabil (sekitar 2,4 dtk). Penginstal: dipoll tiap 300 ms tanpa henti dan dievaluasi di setiap tick.
- Ronda: tiap 600 ms (hanya saat layar menyala) memeriksa jendela depan, menangkap aplikasi terblokir atau penginstal tanpa event.
- Foreground service senyap (kanal IMPORTANCE_MIN). Watchdog (JobScheduler, sekitar 15 menit dan 45 detik setelah boot) memberi notifikasi jika layanan mati. BootReceiver menjadwalkan ulang.
- Log debug (jika `debug=true`): `/sdcard/Android/data/com.blok.web/files/log.txt`.

## config.txt
Format: `[bagian]`, satu entri per baris, `#` komentar, huruf kecil. Config dibungkus ke dalam APK (assets), sengaja tidak bisa diedit saat runtime supaya tidak mudah dilewati.

Bagian: `opsi`, `domain`, `app`, `chrome`, `play`, `installer`, `pengaturan`, `kata_store`, `kata_proteksi`, `kata_dns_browser`, `install_tombol`, `kata_diri`, `kata_uninstall`, `iklan`, `play_nav`, `app_nama`, `launcher_tambahan`. (`penanda_detail` tidak dipakai lagi.)

Opsi `[opsi]` dan default:
- `installer_total=false`: true = semua layar penginstal Home, termasuk pembaruan BlokWeb.
- `installer_paksa=true`: semua layar penginstal Home kecuali pengecualian di atas.
- `installer_izinkan_update=true`
- `installer_poll_ms=300`, `ronda_ms=600` (0 mematikan ronda)
- `play_atas=0.45`, `play_prefix=0.8`, `play_detail=true`, `play_abaikan_iklan=true`
- `foreground=true`, `debug=false`
- `poll_ms=120`, `min_scan_ms=40`, `stabil_maks=20`, `maks_kedalaman=16`, `maks_node=250`

## Build dan deploy
    cd ~/BlokWeb
    nano app/src/main/assets/config.txt
    git add . && git commit -m "update" && git push

Lalu GitHub, tab Actions, buka build terbaru, unduh artifact BlokWeb, ekstrak, pasang `app-debug.apk` menimpa yang lama. Setelah update, matikan lalu nyalakan layanan di Aksesibilitas atau restart HP.

## Setelan HP yang diperlukan
- Baterai, Optimasi baterai: BlokWeb "Jangan optimalkan".
- Mulai otomatis aktif. Kunci BlokWeb di Recents.
- DNS pribadi diarahkan ke NextDNS, domain ada di denylist.

## Keterbatasan yang diketahui
- Android tidak mengizinkan layanan membatalkan instalasi, hanya melempar ke Home. Tombol Install di kartu daftar Play Store tidak bisa dicegah sebelum ditekan. Aplikasi hasil unduhan tetap diblokir saat dibuka jika package-nya ada di `[app]`.
- Deteksi halaman detail Play Store memakai heuristik (satu tombol Install, tidak ada tab bawah). Bisa meleset di versi Play Store lain. Matikan dengan `play_detail=false`.
- Label ikon launcher yang disembunyikan atau dipotong tidak cocok, tambahkan label persis ke `[app_nama]`.
- Safe mode atau reset pabrik tetap bisa mencopot aplikasi.
- Ada jeda sepersekian detik sebelum Home.

## Riwayat masalah
- Layar penginstal ke Home untuk aplikasi apa pun: penyebab pencocokan "mengandung teks" (mis. "opera" di "operasi"). Diperbaiki dengan pencocokan kata utuh.
- Play Store langsung Home di beranda: penyebab dipindai seluruh layar. Diubah ke ketikan dan halaman detail.
- Iklan di Play Store memicu Home: label iklan di HP ini "bersponsor". Ditambah ke `[iklan]` dan aturan tab bawah.
- Install kedua di luar Play Store lolos: polling berhenti saat layar stabil. Diubah jadi polling terus 0,3 dtk plus ronda.
- Klik ikon BlokWeb: masih diselidiki, log `KLIK` ditambahkan.
