# Deteksi pembicara offline

## Pemakaian

1. Selesaikan perekaman atau impor. Buka detail, aktifkan **Deteksi Pembicara**, lalu tekan tombol deteksi. Kosongkan batas pembicara untuk estimasi otomatis. Angka yang diisi adalah batas maksimum.
2. Alternatifnya, aktifkan sakelar sebelum **Rapikan**. Bila belum ada hasil deteksi, layar detail menunggu segmen baru dan selesainya Whisper sebelum menjalankan deteksi. Tetap di layar detail sampai selesai. Keluar dari detail dapat membatalkan pekerjaan. Pembatalan menunggu panggilan native yang sedang berjalan.
3. Ketuk nama untuk mengganti nama atau menggabungkannya ke pembicara lain. Penggabungan langsung berlaku untuk seluruh rekaman. Ketuk label segmen untuk memilih nama, kembali ke otomatis, atau memilih **Tidak diketahui**. Deteksi ulang yang berhasil mengganti semua koreksi pembicara setelah konfirmasi.
4. Ekspor TXT, Markdown, JSON, atau SRT melalui pemilih berkas Android. Nama bisa dimatikan. Di **Kirim ke AI**, aktifkan nama dan waktu untuk menyertakan keduanya. Hanya tindakan berbagi pengguna yang meneruskan teks ke aplikasi lain.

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

Segmen tidak memiliki waktu per kata. Semua nama dengan irisan minimal 80 ms (atau seluruh durasi bila lebih pendek) ditampilkan menurut urutan kemunculan. Cakupan gabungan di bawah 25% menghasilkan label tidak diketahui. Teks tetap utuh. Suara sangat pendek, suara serupa, derau, tumpang tindih dan batas jendela dapat menyebabkan kesalahan. Kelompok lintas jendela dengan sampel kurang dari 400 ms tidak digunakan untuk identifikasi.

## Migrasi Room 1 → 2

Migrasi menambahkan speaker_record dengan kunci recordingId, status dan JSON berisi daftar orang (ID, nama, warna), giliran (awal/akhir dalam ms, ID) dan koreksi (ID segmen, ID pembicara). Rekaman lama tanpa baris ini tetap dapat dibuka. Penghapusan rekaman menghapus baris terkait melalui CASCADE. Rapikan tetap mengikuti aturan penggantian transkrip yang lama. Giliran dipetakan ulang berdasarkan waktu, sedangkan koreksi manual mengikuti ID segmen yang masih ada. Deteksi sendiri tidak menulis ke tabel segment.

## Build dan validasi

Gunakan JDK 21, SDK Android 37.0, Build Tools 36.0.0, NDK 28.2.13676358, CMake 3.22.1 dan Gradle wrapper 9.3.1. Atur JAVA_HOME dan ANDROID_HOME. Dari akar repositori jalankan

```sh
bash gradlew --max-workers=4 :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

APK berada di app/build/outputs/apk/debug/app-debug.apk. Untuk uji perangkat, pasang di perangkat ARM64, siapkan model, aktifkan mode pesawat, uji perekaman dan impor percakapan Indonesia 1–6 orang. Ulangi setelah menutup aplikasi. Periksa nama, koreksi, Rapikan, ekspor, pembatalan, dan migrasi dari instalasi lama dengan tanda tangan sama. Ukur penggunaan RAM, suhu dan baterai selama tiga jam pada Galaxy S24 Ultra dan Tab S9+. Uji juga mode gelap, terang dan lanskap.
