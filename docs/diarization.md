# Deteksi pembicara offline

## Pemakaian

1. Di Beranda, aktifkan **Pengenalan pembicara** sebelum mulai merekam, mengimpor, atau menjalankan **Rapikan**. Pilih jumlah pembicara (0 = otomatis), preset, dan bila perlu buka detail untuk mengatur ambang klaster, cakupan minimum, dan pengisian pembicara terdekat. Pengaturan terakhir disimpan di perangkat.
2. Untuk audio yang sudah ditranskripsi, buka detail dan tekan **Deteksi pembicara**. Ini menjalankan model diarization tanpa mengulang Whisper. Menekan **Rapikan** dengan pengaturan aktif menjalankan Whisper lebih dulu lalu diarization; Whisper ditutup sebelum Sherpa memuat modelnya.
3. **Selaraskan ulang** menghitung ulang label dari interval speaker yang tersimpan, memakai cakupan dan nearest yang sedang dipilih, tanpa inferensi. **Deteksi ulang** menjalankan Sherpa lagi. Hasil lama dipertahankan jika deteksi ulang gagal. **Rapikan** menjalankan transkripsi ulang secara eksplisit.
4. Ketuk nama untuk mengganti nama atau menggabungkan pembicara. Ketuk label segmen untuk memilih nama, kembali ke otomatis, atau memilih **Tidak diketahui**. Koreksi manual disimpan lokal dan diutamakan pada penyelarasan.
5. Ekspor TXT, Markdown, JSON, atau SRT melalui pemilih berkas Android. Nama bisa dimatikan. Menu yang sama menyediakan diagnostik JSON/CSV: ringkasan speaker, durasi aktivitas, timeline giliran, parameter model, dan metode/rasio cakupan tiap segmen. Di **Kirim ke AI**, aktifkan nama dan waktu untuk menyertakannya. Hanya tindakan berbagi pengguna yang meneruskan teks ke aplikasi lain.

### Pengaturan dan interpretasi

- **Ambang klaster** dimulai pada `0,9` dan memakai rentang `0–2` Sherpa. Implementasi cosine distance di Sherpa memotong pohon klaster pada nilai ini; menaikkan ambang mengizinkan jarak lebih besar dan cenderung menggabungkan lebih banyak suara. Nilai tetap dapat menggabungkan orang dengan suara mirip.
- **Cakupan speaker minimum** adalah bagian durasi segmen transkrip yang harus ditutupi speaker dominan (awal `25%`). Menurunkannya mengurangi “Tidak diketahui”, tetapi dapat menambah penetapan yang keliru. Nilai `0%` tetap memerlukan irisan temporal nyata.
- **Pembicara terdekat** hanya dipakai jika segmen tidak beririsan dengan giliran mana pun. Jarak awal maksimum `1 detik`; jarak terlalu lebar dapat menempelkan ucapan ke speaker yang salah di sekitar pergantian.
- **Min active ratio** belum didukung oleh binding Kotlin Sherpa-ONNX `1.13.8`; tidak ada kontrol palsu untuk parameter tersebut. Menaikkan Sherpa tidak membantu sampai binding Android/Kotlin mengeksposnya.
- Preset Default, Sensitif, Rapat, Wawancara adalah nilai awal eksperimental. Belum ada rekaman beranotasi yang digunakan untuk menyatakan preset paling akurat.

## Model dan privasi

Unduhan HTTPS memakai Downloader dengan berkas sementara dan HTTP Range. Aplikasi memeriksa SHA-256 sebelum membuka arsip dan sebelum inferensi. Putus sambungan dapat ditangani dengan menekan deteksi lagi. Tombol **Hapus model pembicara** menghapus model dan unduhan parsial semua rekaman, tanpa menghapus label. Model disimpan di noBackupFilesDir/speakers. Tidak ada model yang disertakan dalam Git.

| Artefak | Byte | SHA-256 |
| --- | ---: | --- |
| [Arsip Pyannote 3.0](https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-segmentation-models/sherpa-onnx-pyannote-segmentation-3-0.tar.bz2) | 6 958 444 | 24615ee884c897d9d2ba09bb4d30da6bb1b15e685065962db5b02e76e4996488 |
| model.int8.onnx dari arsip | 1 540 506 | d582f4b4c6b48205de7e0643c57df0df5615a3c176189be3fc461e9d18827b5d |
| [3D-Speaker CAM++ VoxCeleb 16 kHz](https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx) | 29 596 979 | 98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5 |

Arsip Pyannote menyertakan lisensi MIT © 2022 CNRS. [Rilis Sherpa](https://github.com/k2-fsa/sherpa-onnx/releases/tag/speaker-recongition-models) merujuk ke [3D-Speaker](https://github.com/modelscope/3D-Speaker/blob/main/LICENSE) (Apache-2.0). Periksa ketentuan bobot VoxCeleb secara terpisah sebelum mendistribusikan ulang bobot. Aplikasi mengambilnya langsung dari rilis Sherpa. Apache Commons Compress (Apache-2.0) membuka arsip. Binding Kotlin berasal dari [Sherpa-ONNX v1.13.8](https://github.com/k2-fsa/sherpa-onnx/tree/v1.13.8/sherpa-onnx/kotlin-api), termasuk bagian ekstraktor dari Speaker.kt.

## Alur dan batasan

Kedua jalur audio memakai WavWriter (mono PCM16 16 kHz). CPU ARM64 memproses jendela 60 detik dengan dua utas per model. Sherpa mengelompokkan suara dalam setiap jendela (ambang klaster 0,9). Untuk audio panjang, ekstraktor memakai hingga 10 detik dari giliran terpanjang tiap kelompok. Kemiripan kosinus terhadap pusat suara rekaman (ambang 0,5) menghubungkan jendela. Vektor hanya ada di memori selama pekerjaan. Identitas berlaku per rekaman. Deteksi langsung saat merekam belum tersedia.

Segmen transkripsi hanya memiliki timestamp per segmen, bukan per kata. Setiap giliran diiriskan dengan segmen, lalu durasi gabungan per speaker dihitung tanpa menghitung irisan speaker yang sama dua kali. Speaker berdurasi terbesar dipilih jika tidak seri dan cakupannya memenuhi batas. Di overlap antar-speaker, durasi masing-masing speaker tetap dapat terhitung bersamaan. Jika seri, di bawah cakupan, jeda, atau timestamp tidak valid, speaker menjadi **Tidak diketahui**. Teks tidak dipecah atau diubah. Pengisian terdekat tidak melewati batas jarak dan tidak menimpa kasus yang punya irisan. Penetapan menyimpan metadata run (pengaturan, waktu proses), sementara rincian overlap/distance dihitung dari timestamp ketika dibutuhkan.

Suara sangat pendek, suara mirip, derau, tumpang tindih dan batas jendela dapat menyebabkan kesalahan. Untuk rekaman lebih dari satu menit, identitas lintas jendela memakai CAM++ embedding dan ambang cosine tetap `0,5`, terpisah dari ambang clustering per jendela. Model embedding dilatih pada korpus VoxCeleb dan dukungan kualitas untuk bahasa Indonesia/ruang rapat tidak dijamin.

## Migrasi Room 1 → 2

Migrasi Room 1 → 2 menambahkan `speaker_record` dengan kunci `recordingId`, status, dan JSON berisi daftar orang, giliran waktu, koreksi, serta snapshot pengaturan pemrosesan. Decoder mempertahankan dukungan JSON lama yang hanya berisi tiga daftar. Preferensi baru disimpan di SharedPreferences; data rekaman tidak ditimpa oleh perubahan itu sampai penyelarasan diterapkan. Rekaman lama tanpa baris ini tetap dapat dibuka. Penghapusan rekaman menghapus baris terkait melalui CASCADE. Deteksi tidak menulis ke tabel `segment` atau mengubah teks transkrip.

## Build dan validasi

Gunakan JDK 21, SDK Android 37.0, Build Tools 36.0.0, NDK 28.2.13676358, CMake 3.22.1 dan Gradle wrapper 9.3.1. Atur JAVA_HOME dan ANDROID_HOME. Dari akar repositori jalankan

```sh
bash gradlew --max-workers=4 :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

APK berada di app/build/outputs/apk/debug/app-debug.apk. Untuk uji perangkat, pasang di perangkat ARM64, siapkan model, aktifkan mode pesawat, uji perekaman dan impor percakapan Indonesia 1–6 orang. Ulangi setelah menutup aplikasi. Periksa nama, koreksi, Rapikan, ekspor, pembatalan, dan migrasi dari instalasi lama dengan tanda tangan sama. Ukur penggunaan RAM, suhu dan baterai selama tiga jam pada Galaxy S24 Ultra dan Tab S9+. Uji juga mode gelap, terang dan lanskap.

Unit test mencakup agregasi overlap, cakupan minimum, nearest, kasus hening/seri, persistensi JSON, validasi model, migrasi schema, pembatalan pembacaan jendela, dan audio PCM hingga tiga jam. Tes unit tidak mengukur akurasi DER/JER atau inferensi pada perangkat. Sampai tersedia korpus Indonesia yang beranotasi speaker, klaim kualitas dan benchmark diarization tidak diberikan.
