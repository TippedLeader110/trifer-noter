<div align="center">

<img src="docs/icon.svg" alt="Logo Trifer Noter" width="96">

# Trifer Noter

### Rekam rapat dan kuliahmu. Teksnya muncul saat itu juga.

Aplikasi Android gratis dan **sumber terbuka** untuk **merekam dan mencatat rapat, kuliah, atau presentasi berbahasa Indonesia**.<br>
Transkripsi langsung (live) berjalan **di HP-mu sendiri, tanpa internet**.<br>
**Tanpa akun. Tanpa iklan. Tanpa pelacak.**

<p><i>Suaramu tetap di HP. Kirim ke AI hanya kalau kamu sendiri yang memilihnya.</i></p>

[![Rilis](https://img.shields.io/github/v/release/TippedLeader110/trifer-noter_test?label=rilis%20pratinjau&color=147E82)](https://github.com/TippedLeader110/trifer-noter_test/releases/tag/v1.3.0-speaker-diarization-preview.8)
![Android](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)
![Arsitektur](https://img.shields.io/badge/arm64--v8a-24292F)
![Offline](https://img.shields.io/badge/transkripsi-offline-147E82)
[![Lisensi](https://img.shields.io/badge/lisensi-Apache--2.0-147E82)](LICENSE)

[![Unduh APK](https://img.shields.io/badge/Unduh%20APK-147E82?style=for-the-badge&logo=android&logoColor=white)](https://github.com/TippedLeader110/trifer-noter_test/releases/download/v1.3.0-speaker-diarization-preview.8/app-debug.apk)

**[Bahasa Indonesia](#bahasa-indonesia)** · **[English](#english)** · **[Spesifikasi](#spesifikasi)** · **[Kredit](#kredit-dan-lisensi)**

<br>

<img src="docs/banner.png" alt="Trifer Noter: perekam suara dengan transkripsi langsung dan ringkasan oleh AI" width="100%">

</div>

<a id="bahasa-indonesia"></a>

## Catatan rapat tanpa mengetik

Untuk rapat kantor, kuliah dosen, dan presentasi yang terlalu cepat untuk dicatat. Tekan rekam, dan teks muncul saat orang bicara. Setelah selesai, kirim transkripnya ke aplikasi AI favoritmu untuk dirangkum.

## Tentang fork ini

Saya mem-fork Trifer Noter untuk kebutuhan pribadi karena saya membutuhkan **pemisahan pembicara** (*speaker diarization*) pada rekaman rapat. Tujuannya agar transkrip menunjukkan siapa yang berbicara, mengenali pembicara yang kembali berbicara, dan membantu saya membaca percakapan dengan lebih jelas.

Saya menggunakan AI sebagai alat bantu dalam proses modifikasi dan pengembangan fitur ini. Hasilnya tetap saya uji melalui build dan tes yang tersedia. Akurasi pada percakapan nyata, terutama bahasa Indonesia, tetap perlu diuji di perangkat Android.

### Fitur pemisahan pembicara

- Pemrosesan dilakukan **secara lokal setelah rekaman selesai** atau setelah audio diimpor. Model hanya diunduh ketika fitur digunakan pertama kali.
- Pembicara diberi label konsisten dalam satu rekaman. Nama dapat diubah, pembicara dapat digabung, dan label segmen dapat dikoreksi secara manual.
- Teks transkrip asli dipertahankan. Label ditentukan dari durasi irisan timestamp dan segmen ambigu tetap ditandai **Tidak diketahui**. Aplikasi tidak mengarang timestamp per kata atau memotong teks secara spekulatif.
- Ambang klaster, cakupan minimum, jumlah pembicara, dan opsi pengisian dari speaker terdekat dapat diatur sebelum pemrosesan. Hasil lama bisa diselaraskan ulang dari timestamp tanpa menjalankan Whisper atau model speaker lagi.
- Hasil dapat diekspor ke TXT, Markdown, JSON, atau SRT. Nama pembicara bisa disertakan saat berbagi ke aplikasi AI melalui tindakan yang dipilih pengguna.
- Diagnostik speaker dapat diekspor lokal sebagai JSON atau CSV, termasuk durasi aktivitas, timeline giliran, rasio cakupan temporal, serta metode penetapan tiap segmen.
- Backend ASR Sherpa kini memiliki pilihan **CPU** atau **NNAPI eksperimental**. NNAPI membiarkan Android dan driver perangkat memilih akselerator; Snapdragon 8 Gen 1 ke atas tidak otomatis berarti NPU aktif. Jika sesi NNAPI tidak dapat dibuka, aplikasi memakai CPU. Whisper dan diarization tetap berjalan di CPU. Backend Qualcomm QNN langsung belum disediakan karena runtime QNN dan model yang dioptimalkan untuk QNN belum dibundel.
- Di **Pengaturan pembicara → Penyimpanan & pemulihan**, pilih folder (misalnya di kartu SD atau penyimpanan cloud yang tersedia lewat SAF). Aplikasi membuat salinan model, audio dari rekaman berstatus stabil, dan backup JSON database ke `models/`, `speaker-models/`, `audio/`, dan `database/`; file kerja untuk inference/playback tetap memakai lokasi privat Android. Setelah instal ulang, pilih folder yang sama lagi. Database hanya dipulihkan bila database lokal masih kosong.
- Fitur ini belum mendeteksi pembicara secara langsung saat merekam. Hasil dapat kurang tepat untuk percakapan tumpang tindih, interupsi pendek, atau suara yang mirip.

### Audio perangkat dan teks PiP

- Dari tombol rekam, pilih **Audio perangkat** lalu setujui dialog sistem Android untuk memulai capture. Sumber audio itu disimpan sebagai rekaman biasa dan masuk ke transkripsi live lokal; PiP bisa dibuka dari layar rekam melalui **Tampilkan teks mengambang (PiP)**. Jika input audio perangkat terus senyap selama delapan detik, layar rekam memberi peringatan dan menawarkan pergantian ke mikrofon tanpa menghentikan rekaman.
- Capture audio playback Android hanya menerima audio dengan penggunaan `MEDIA`, `GAME`, atau `UNKNOWN`. Android secara khusus mengecualikan audio komunikasi/telepon, dan aplikasi sumber dapat mematikan capture. Karena itu Zoom, Teams, Meet, dan aplikasi konferensi lain **mungkin tidak mengirim audio yang bisa ditangkap**. Ini batas Android/aplikasi sumber; opsi mikrofon tetap tersedia sebagai alternatif.
- Sistem Android meminta persetujuan capture layar/audio setiap sesi, meskipun aplikasi hanya menyimpan audio. Teks PiP menampilkan transkrip live yang tersedia; tampilannya mengikuti aturan PiP perangkat dan tidak dapat dipaksa berada di atas aplikasi lain.
- Notifikasi rekaman menampilkan waktu, sumber audio, cuplikan teks terbaru, dan tombol jeda/lanjut serta berhenti. Pada Android 16 aplikasi meminta promosi Live Update; One UI yang mendukung dapat menampilkannya di Now Bar/area island sesuai versi perangkat dan pengaturan notifikasi. Sistem tetap menentukan tampilannya.

Panduan model, ukuran unduhan, pemeriksaan integritas, cara pakai, migrasi database, dan batasan teknis tersedia di [`docs/diarization.md`](docs/diarization.md). Unduh APK dari [rilis pratinjau terbaru](https://github.com/TippedLeader110/trifer-noter_test/releases/tag/v1.3.0-speaker-diarization-preview.8).

| Yang kamu butuhkan | Yang dilakukan Trifer Noter |
| :--- | :--- |
| **🎙️ Rekam sampai 3 jam** | Rekaman berjalan di latar belakang dengan notifikasi, tetap aman walau layar mati. Bisa dijeda, dan ada penanda waktu. |
| **⚡ Teks langsung, tanpa internet** | Mesin suara berjalan di HP. Audio dan teksmu tidak dikirim ke mana pun. |
| **✨ Rapikan** | Setelah rekaman, satu ketukan menjalankan model Whisper untuk hasil lebih akurat, lengkap dengan tanda baca. |
| **📂 Impor file audio** | Punya rekaman dari aplikasi lain? Impor, dan aplikasi menyalinnya jadi teks seperti rekaman biasa. |
| **✏️ Koreksi seperlunya** | Ketuk satu kalimat untuk memperbaiki salah dengar. Koreksimu tidak tertimpa saat Rapikan dijalankan lagi. |
| **🤖 Kirim ke AI** | Pilih templat (ringkasan kuliah, notulen rapat, butir tindakan, perintah buatanmu sendiri, atau teks polos) dan kirim langsung ke aplikasi AI di HP-mu. Teks panjang dipecah otomatis. |

**Terdeteksi otomatis:** aplikasi mencari semua aplikasi di HP yang bisa menerima teks, lalu menandai mana yang AI (ChatGPT, Claude, Gemini, DeepSeek, Copilot, Meta AI, NotebookLM, dan sejenisnya). Aplikasi AI yang belum dikenali bisa kamu sematkan lewat **Lainnya…**

## Tampilan

<table>
  <tr>
    <td width="33%" align="center"><img src="docs/screenshots/beranda_terang.webp" alt="Beranda dengan daftar rekaman dikelompokkan menurut tanggal, mode terang"><br><sub><b>Beranda</b><br>Rekaman per tanggal, lencana status, progres Rapikan</sub></td>
    <td width="33%" align="center"><img src="docs/screenshots/rekam_gelap.webp" alt="Layar rekam dengan gelombang suara dan transkrip live, mode gelap"><br><sub><b>Rekam</b><br>Gelombang suara dan teks live, tanpa internet</sub></td>
    <td width="33%" align="center"><img src="docs/screenshots/detail_terang.webp" alt="Layar detail rekaman dengan pemutar, tombol Rapikan, penanda, dan transkrip"><br><sub><b>Detail</b><br>Pemutar, Rapikan, penanda, dan transkrip berwaktu</sub></td>
  </tr>
  <tr>
    <td width="33%" align="center"><img src="docs/screenshots/kirim_gelap.webp" alt="Layar Kirim ke AI dengan pilihan templat, mode gelap"><br><sub><b>Kirim ke AI</b><br>Pilih templat, lalu salin atau bagikan ke aplikasi AI</sub></td>
    <td width="33%" align="center"><img src="docs/screenshots/kosong_terang.webp" alt="Tampilan awal saat belum ada rekaman"><br><sub><b>Pertama kali</b><br>Mulai merekam atau impor file audio</sub></td>
    <td width="33%" align="center"><img src="docs/screenshots/tentang_gelap.webp" alt="Layar Tentang dan kredit berisi spesifikasi dan lisensi, mode gelap"><br><sub><b>Tentang dan kredit</b><br>Spesifikasi, lisensi, dan kredit komponen</sub></td>
  </tr>
</table>

<sub>Tangkapan layar memakai data contoh, bukan rekaman nyata. Aplikasi mengikuti mode terang atau gelap sistem.</sub>

<a id="pasang"></a>

## Pasang

1. Unduh **`app-debug.apk`** dari [rilis pratinjau fork ini](https://github.com/TippedLeader110/trifer-noter_test/releases/tag/v1.3.0-speaker-diarization-preview.8).
2. Buka berkasnya. Android akan meminta izin **memasang dari sumber ini**, izinkan sekali untuk aplikasi yang kamu pakai membukanya.
3. Buka **Trifer Noter**, beri izin **mikrofon** dan **notifikasi**.
4. Unduh model suara sekali (±340 MB, sebaiknya lewat Wi-Fi). Sesudah itu semuanya berjalan offline.

<details>
<summary>Muncul peringatan "aplikasi tidak dikenal" atau Play Protect?</summary>

Aplikasi ini belum diterbitkan di Play Store, jadi Android memperlakukannya sebagai aplikasi dari luar toko. APK pratinjau ditandatangani dengan kunci debug Android dan ditujukan untuk pengujian, bukan distribusi Play Store. Pastikan kamu mengunduhnya dari halaman rilis fork ini, lalu pilih **Tetap pasang**. APK debug hanya bisa memperbarui instalasi yang ditandatangani dengan kunci yang sama; jika Android menolak pembaruan, jangan hapus aplikasi lama sebelum mencadangkan rekamannya karena data aplikasi tersimpan lokal.

</details>

### Cara pakai

Untuk menyimpan file suara, buka rekaman lalu ketuk **Simpan audio WAV** dan pilih folder tujuan. File disalin lewat pemilih berkas Android.

Mulai preview 3, APK preview memakai kunci debug tetap agar pembaruan preview berikutnya dapat dipasang tanpa menghapus aplikasi. Kunci debug tersebut terbuka untuk umum dan hanya untuk pengujian; gunakan kunci rilis rahasia milik sendiri untuk distribusi produksi. Preview lama mungkin memakai kunci berbeda dan tidak dapat diperbarui langsung: simpan semua audio dan transkrip sebelum menghapus versi lama.

1. **Rekam.** Ketuk tombol rekam di Beranda. Teks muncul langsung, dan kamu bisa menjeda atau memberi penanda.
2. **Selesai.** Ketuk berhenti. Catatan tersimpan dan bisa dibuka kapan saja, lengkap dengan pemutar audio.
3. **Rapikan (opsional).** Di layar catatan, jalankan **Rapikan** untuk hasil lebih akurat. Unduhan modelnya (±820 MB) hanya sekali.
4. **Kirim ke AI.** Ketuk **Kirim ke AI**, pilih templat, lalu pilih aplikasi AI yang terpasang.

<a id="spesifikasi"></a>

### Deteksi pembicara offline (eksperimental)

Aktifkan **Pengenalan pembicara** di Beranda sebelum merekam, mengimpor, atau menjalankan **Rapikan** agar deteksi otomatis dijalankan setelah Whisper. Untuk transkrip yang sudah ada, tekan **Deteksi pembicara** di detail; ini tidak mengulang transkripsi. Model tambahan diunduh saat pertama kali dipakai (36,56 MB). Ketuk nama untuk mengganti atau menggabungkan pembicara, atau ketuk label segmen untuk memperbaikinya. [Panduan model, pengaturan, ekspor, migrasi, dan pengujian](docs/diarization.md).

## Spesifikasi

| | |
| :--- | :--- |
| **Sistem** | Android 10 (API 29) atau lebih baru |
| **Prosesor** | ARM 64-bit (`arm64-v8a`). Perangkat 32-bit dan x86 tidak didukung |
| **Bahasa** | Indonesia |
| **Batas rekam** | 3 jam per rekaman |
| **Format audio** | WAV 16 kHz mono, ±115 MB per jam |
| **Transkripsi live** | Di perangkat, tanpa internet. Model ±340 MB diunduh sekali |
| **Rapikan** | Model Whisper ±820 MB diunduh sekali. Hanya muncul di HP dengan CPU yang mendukung |
| **Memori (RAM)** | Perkiraan ±1,2 GB untuk live, tambahan ±850 MB saat Rapikan. HP dengan RAM 4 GB atau kurang bisa tidak stabil |
| **Ruang simpan** | ±51 MB aplikasi, ±340 MB model live, ±820 MB model Rapikan, ditambah rekaman |
| **Izin** | Mikrofon, notifikasi, dan internet (hanya untuk mengunduh model) |
| **Diuji pada** | Samsung Galaxy S23 Ultra (SM-S918B). Perangkat lain belum diuji |

### Batasan yang perlu kamu tahu

- **Akurasi tergantung suara.** Kualitas mikrofon, jarak, dan kebisingan berpengaruh. Nama orang dan istilah asing sering salah dengar, jadi periksa bagian penting.
- Teks live memotong ucapan per jeda, sedangkan **Rapikan** memberi hasil lebih baik dengan tanda baca.
- Sesi sangat panjang membuat HP hangat dan menguras baterai. Uji beban penuh 3 jam di banyak perangkat **belum dilakukan**.
- Hasil transkripsi bisa memuat kesalahan. Jangan jadikan satu-satunya sumber untuk keputusan penting.

## Privasi

- Audio dan transkrip **diproses dan disimpan di HP ini**. Tidak ada akun, iklan, atau analitik.
- Internet hanya dipakai untuk **mengunduh model suara sekali** (dari Hugging Face).
- Data keluar dari aplikasi **hanya saat kamu memilih Kirim ke AI**. Setelah itu, data tunduk pada kebijakan aplikasi AI yang kamu pilih. Aplikasi menampilkan pengingat ini sebelum pengiriman pertama.
- Rekaman ditandai notifikasi dan indikator mikrofon, jadi aplikasi tidak merekam diam-diam. **Mintalah izin orang yang suaranya direkam.**

<a id="kredit-dan-lisensi"></a>

## Kredit dan lisensi

**Trifer Noter © 2026 Nousfercorp**, sumber terbuka di bawah [Apache License 2.0](LICENSE). Kamu boleh memakai, mempelajari, mengubah, dan menyebarkannya sesuai ketentuan lisensi itu. Lihat juga [`NOTICE`](NOTICE) dan layar **Tentang** di dalam aplikasi.

Dibangun di atas karya sumber terbuka berikut. Terima kasih kepada para pembuatnya.

| Komponen | Pembuat | Peran | Lisensi |
| :--- | :--- | :--- | :--- |
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | k2-fsa | Mesin transkripsi langsung | Apache-2.0 |
| PengChengStarling | PengCheng Lab | Model suara transkripsi langsung | Apache-2.0 |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) | Microsoft | Penjalan model di perangkat | MIT |
| [whisper.cpp](https://github.com/ggml-org/whisper.cpp) | Georgi Gerganov dan kontributor ggml | Mesin untuk Rapikan | MIT |
| [Whisper](https://github.com/openai/whisper) | OpenAI | Model suara untuk Rapikan | MIT |
| Android Jetpack | The Android Open Source Project | Tampilan, penyimpanan, navigasi | Apache-2.0 |
| Kotlin dan Coroutines | JetBrains | Bahasa dan pemrosesan latar | Apache-2.0 |

Komponen di atas tetap berada di bawah lisensinya masing-masing. Teks lisensinya dapat dibaca di dalam aplikasi, di bawah **Tentang → Lihat teks lisensi**.

## Untuk pengembang

Kode sumber terbuka, jadi kamu bisa membangunnya sendiri. Persyaratannya:

- Android Studio (memakai JDK bawaannya), compileSdk 37, minSdk 29, target 36
- NDK 28.2 dan CMake 3.22.1 (whisper.cpp dibangun di dalam aplikasi, hanya `arm64-v8a`)

```bash
# Windows (PowerShell): pakai JDK bawaan Android Studio
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
./gradlew.bat :app:testDebugUnitTest :app:assembleDebug

# Build rilis (butuh keystore.properties milikmu sendiri; kunci penandatangan resmi tidak ikut repositori)
./gradlew.bat :app:assembleRelease :app:bundleRelease
```

### Kontribusi

Isu dan *pull request* dipersilakan. Pemilik repositori yang menentukan perubahan mana yang digabungkan. Dengan mengirim kontribusi, kamu setuju kontribusimu dilisensikan di bawah Apache License 2.0.

Dokumen lain: [`docs/benchmark.md`](docs/benchmark.md) (pemilihan mesin suara).

---

<a id="english"></a>

## English

**Trifer Noter** is a free, open-source Android app that records meetings, lectures and presentations in **Indonesian** and transcribes them **live, on your device, offline**. When you are done, send the transcript to the AI app of your choice for a summary. No account, no ads, no trackers.

### About this fork

I forked Trifer Noter for personal use because I need **speaker diarization** in meeting recordings. The goal is to show who is speaking, identify when a speaker returns, and make conversations easier for me to review.

I used AI as an assistant while modifying the app and developing this feature. I ran the available builds and tests. Accuracy in real conversations, especially Indonesian speech, still needs testing on Android devices.

This fork adds offline post-recording diarization for recordings and imported audio, editable speaker names, merging and manual segment corrections, plus TXT, Markdown, JSON and SRT exports. It also supports Android playback capture where the source app permits it, live transcript PiP, and recording notifications with current text and controls. Text remains intact when timestamps cannot reliably separate speakers within a segment. Live speaker diarization is not included yet. Android 16 Live Update promotion is requested for the recording notification; the OS and One UI decide whether to show it in a compact surface such as Now Bar. See [`docs/diarization.md`](docs/diarization.md) for model details, installation, migration and limitations. The preview APK is available from [this fork's latest release](https://github.com/TippedLeader110/trifer-noter_test/releases/tag/v1.3.0-speaker-diarization-preview.8).

- **Record up to 3 hours** with a foreground notification, pause and bookmarks.
- **Live on-device transcription** (sherpa-onnx). Audio and text never leave your phone.
- **Refine** with a local Whisper model for better accuracy and punctuation.
- **Import audio files**, **edit** any sentence, and **send to AI** with templates. AI apps installed on your phone are detected automatically.

**Screenshots** are in the *Tampilan* section above (sample data).

**Requirements:** Android 10+, 64-bit ARM, about 1.2 GB of free RAM for live transcription, and roughly 1.2 GB of storage for models (downloaded once). Verified only on the Samsung Galaxy S23 Ultra (SM-S918B).

**Install:** download `app-debug.apk` from [this fork's latest preview release](https://github.com/TippedLeader110/trifer-noter_test/releases/tag/v1.3.0-speaker-diarization-preview.8), allow installing from this source, and download the voice model on first launch (about 340 MB). This preview is debug-signed, not a Play Store build. The version code is incremented and the preview key is stable so compatible preview installs can update in place. Older previews signed with a different key still require reinstalling; back up local recordings before removing one.

**License:** Copyright © 2026 Nousfercorp, open source under the Apache License 2.0. Third-party components remain under their own licenses (see the table above).

---

<div align="center">
<sub>Dibuat oleh <b>Nousfercorp</b></sub>
</div>
