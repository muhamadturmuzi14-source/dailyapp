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
