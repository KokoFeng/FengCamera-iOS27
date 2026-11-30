# Camera iOS 27 (Liquid Glass) untuk Android

Kotlin + Jetpack Compose + CameraX + ML Kit. minSdk 29 (Android 10).

## Cara dapat APK TANPA laptop (GitHub Actions)
1. Ekstrak zip di HP. Buat repo baru di github.com (kosong).
2. Upload isi folder ke repo (branch `main`). Termux (paling gampang karena folder ikut terupload):
   pkg install git unzip -y
   unzip FengCamera-iOS27.zip && cd FengCamera
   git init && git add . && git commit -m "init"
   git branch -M main
   git remote add origin https://github.com/USERNAME/REPO.git
   git push -u origin main   (password = Personal Access Token GitHub)
3. Buka tab **Actions** → workflow "Build APK" jalan otomatis (±5–8 menit).
4. Klik run yang selesai → **Artifacts** → unduh `FengCamera-debug-apk` → ekstrak → install app-debug.apk.

## Cara lewat Android Studio (jika ada PC)
1. File → New → Project from Version Control → tempel URL repo GitHub → Clone.
2. Tunggu Gradle sync (otomatis unduh Gradle 8.7), JDK 17.
3. Run ▶ di HP/emulator. Commit & push dari menu Git.

## Catatan fitur
- Live Photo: foto + klip ±1,5 dtk setelah shutter (tanpa pre-roll). Tahan foto di galeri untuk memutar.
- Slo-mo / Time-lapse: direkam normal, diputar 0,25x / 8x di galeri bawaan.
- Portrait: blur & lighting dihitung software (ML Kit Selfie Segmentation) saat foto disimpan, bukan di preview.
- Pano: jahit strip tengah tiap 0,45 dtk, tanpa penyelarasan fitur.
- Hasil tersimpan di Pictures/FengCamera dan Movies/FengCamera.
