# DailyReminder – Aplikasi Android & iOS

Proyek ini membungkus web app DailyReminder (folder `www/`) dengan Capacitor
dan menambahkan notifikasi alarm native, sehingga alarm tetap muncul
saat aplikasi ditutup atau layar mati.

## Android APK tanpa install apa pun (paling mudah)
1. Buat akun GitHub, buat repository baru (private juga boleh).
2. Unggah semua isi folder ini (termasuk folder `.github`).
3. Buka tab **Actions** > **Build Android APK** > **Run workflow**.
4. Tunggu sekitar 5–10 menit, lalu unduh **DailyReminder-APK** di bagian Artifacts.
5. Ekstrak zip-nya, kirim `app-debug.apk` ke HP, dan install
   (izinkan "install dari sumber tidak dikenal").
6. Saat pertama dibuka, izinkan notifikasi.

## Android lewat komputer
```
npm install
npx cap add android
npx cap sync android
npx cap open android   # lalu Run di Android Studio
```

## iPhone (iOS)
Butuh Mac dengan Xcode dan akun Apple Developer:
```
npm install
npx cap add ios
npx cap sync ios
npx cap open ios       # lalu Run di Xcode
```

## Notifikasi & suara pilihan (Android)
- Saat Anda memilih **Pilih Audio** lalu **Simpan Alarm**, audio itu didaftarkan
  sebagai suara notifikasi alarm tersebut (disimpan di folder Notifications/DailyReminder).
- Saat waktunya tiba, notifikasi muncul di atas layar dan berbunyi dengan audio pilihan Anda.
- Pakai audio pendek (sekitar 5–30 detik) agar bunyi notifikasi tidak terpotong.
- Di iPhone, suara notifikasi tetap bawaan (batasan iOS).

## Catatan
- Mengetuk notifikasi membuka layar alarm dan memutar audio pilihan Anda.
- Setiap mengubah `www/index.html`, jalankan `npx cap sync`.
- Di beberapa HP Android (Xiaomi, Oppo, dll.) matikan penghematan baterai
  untuk DailyReminder agar alarm tepat waktu.

## Versi 2: notifikasi bergambar dan suara panjang (Android)
- Alarm kini memakai AlarmManager + layanan native: layar menyala, notifikasi tampil dengan gambar besar, dan suara diputar penuh.
- Lama suara diatur di Pengaturan > Lama suara alarm (15 detik sampai 10 menit, atau Terus sampai dimatikan lewat tombol Matikan).
- Setelah menginstal, izinkan notifikasi, dan di Pengaturan Android izinkan "Layar penuh/Full screen notifications" bila diminta.

## Ikon app
Ikon ada di `assets/icon-only.png` (1024x1024). Ganti file itu lalu build ulang untuk mengubah ikon.

## Versi 3: video alarm dengan suara yang bisa ditimpa (Android)
- Di editor alarm, bagian **Video alarm** menggantikan pilihan gambar. Pilih video dari HP (maks 40 MB, format MP4/H.264 paling aman).
- Satu frame video otomatis dipakai sebagai gambar di notifikasi dan daftar alarm.
- Android tidak bisa memutar video di dalam kotak notifikasi. Saat alarm berbunyi, layar menyala dan membuka layar alarm yang memutar video (berulang). Bila notifikasi hanya muncul kecil, ketuk notifikasinya.
- Pilihan **Suara saat video tampil**:
  - **Suara video**: suara dari video dipakai dan menimpa audio pilihan (bila video tidak punya suara, audio pilihan dipakai).
  - **Audio pilihan**: video dibisukan, yang berbunyi audio yang Anda pilih.
  - **Senyap**: video dan audio dimatikan.
- Suara tetap lewat jalur alarm (keras) dan berbunyi walau layar alarm belum dibuka.

## Versi 4: video jadi latar (Android)
- Layar alarm memakai video sebagai **latar penuh layar** (berputar terus), teks dan tombol di atasnya.
- Putar otomatis video diaktifkan di `MainActivity` (sebelumnya diblokir WebView sehingga video hanya tampil diam).
- Notifikasi memakai frame video sebagai **latar** kotak notifikasi (tampilan diperluas dan heads-up), judul dan teks di atasnya. Kotak notifikasi Android tidak bisa memutar video, jadi bagian yang bergerak adalah layar alarm.

## Versi 5: video latar diputar native
- Video latar di layar alarm sekarang diputar oleh pemutar bawaan Android (MediaPlayer + TextureView) di belakang WebView, bukan tag `<video>` di WebView. Format yang bisa diputar galeri HP ikut bisa di sini.
- Pratinjau di editor memakai pemutar yang sama (layar penuh, ada tombol Tutup).
- Bila pemutar native gagal, layar alarm menampilkan kode error kecil dan mencoba `<video>` biasa.
