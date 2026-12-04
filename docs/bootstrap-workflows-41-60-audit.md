# Audit Workflow Bootstrap Termux — #41 sampai #60

- Repository: `RyouRey/ShellGPT`
- Workflow: `.github/workflows/build-termux-bootstrap.yml`
- Rentang audit: #41–#60
- Target: ARM64 / `aarch64`
- Tujuan: catatan ringkas lintas percakapan agar debugging berikutnya fokus pada kegagalan terbaru dan tidak mengulang patch yang sudah dicoba.
- Sumber utama: status dan log GitHub Actions setiap run.

## Status penting

**Seluruh run #41–#60 berstatus `failure` pada data GitHub Actions yang diperiksa.** Ini bertentangan dengan laporan percakapan sebelumnya bahwa #55 dan #56 berhasil. Log Actions untuk keduanya menunjukkan kegagalan kompilasi Bash: API group database (`setgrent`, `getgrent`, `endgrent`) dan `mblen` tidak dideklarasikan. Audit rinci dan koreksi nomor #51–#60 ada di [`docs/bootstrap-workflow-51-60.md`](bootstrap-workflow-51-60.md). Untuk status build, utamakan hasil Actions/log aktual.

#54 berbeda: kegagalan yang terlihat adalah timeout unduhan berulang, bukan bukti patch source salah.

## Ringkasan per workflow

| Run | Fokus perubahan | Kegagalan di log | Kesimpulan / tindak lanjut |
|---:|---|---|---|
| #41 | `attr` Android `IFTODT` | `libacl/src/libmisc/walk_tree.c:228`: `IFTODT` tidak dideklarasikan | Patch `attr` belum menyelesaikan blocker. Error berada di source `libacl`; jangan simpulkan masalah `attr` selesai dari judul commit. |
| #42 | Patch `IFTODT` untuk `attr` | Run tetap gagal pada tahap bootstrap; tidak tampak bukti solusi efektif | Belum ada bukti perbaikan. Periksa apakah patch mengenai source package dan file yang benar. |
| #43 | Perbaikan newline hook `attr` | `libacl/src/libmisc/walk_tree.c:228`: `IFTODT` tidak dideklarasikan; ada timeout unduhan | Perbaikan newline tidak menyelesaikan error kompilasi. Pisahkan timeout jaringan dari blocker source. |
| #44 | Memperluas helper `IFTODT` ke `libacl` | `IFTODT` tetap tidak dideklarasikan di `libacl`; terdapat timeout unduhan | Audit penerapan patch: pastikan patch masuk ke source/build tree `libacl`, bukan hanya `attr`, dan dijalankan sebelum kompilasi. |
| #45 | Patch `libacl IFTODT` | Build maju sampai `tar`, lalu `tar/src/gnu/nstrftime.c:1189`: `mktime_z` tidak dideklarasikan | Blocker bergeser dari `IFTODT` ke `tar`/gnulib. Telusuri kompatibilitas `mktime_z` pada Android/Bionic dan konfigurasi gnulib. |
| #46 | Patch timezone/API-level `tar` | Error `mktime_z` yang sama | Patch belum menyelesaikan pemanggilan `mktime_z`. Audit source hasil patch, deklarasi/prototipe, conditional compile, dan urutan hook. |
| #47 | Hook timezone `tar` | Build melewati `tar`, gagal di `dpkg/src/main/archives.c`: dua pemanggilan `sync_file_range` tidak dideklarasikan | `tar` tampaknya bukan blocker lagi. Masalah berikutnya API `sync_file_range` yang tidak tersedia/terekspos di target Android. |
| #48 | Fallback Bionic `dpkg sync_file_range` | `dpkg/src/main/archives.c:72` dan `:1143`: `sync_file_range` tetap tidak dideklarasikan; ada timeout tambahan | Fallback belum efektif. Periksa macro/guard, deklarasi, dan apakah kedua pemanggilan benar-benar diganti. |
| #49 | Wiring patch `dpkg`, pin source Termux | `packages/dpkg/build.sh:91`: `syntax error: unexpected end of file from '{' command on line 74` | Kegagalan shell sebelum kompilasi. Perbaiki blok `{ ...; }`, `}`, quoting, dan line continuation. Jalankan `bash -n` pada script hasil modifikasi. |
| #50 | Perbaikan newline hook `dpkg` | Build melewati sintaks, lalu `findutils/src/find/parser.c:2399`: `endpwent` tidak dideklarasikan | Blocker baru pada API passwd di `findutils`. Patch harus spesifik pada package tersebut, bukan fallback global. |
| #51 | Penjelasan scope fallback Android `dpkg` | Tetap gagal di `findutils`: `endpwent` tidak dideklarasikan | Perubahan scope dpkg tidak menyelesaikan findutils. Pertahankan patch per-package. |
| #52 | Menonaktifkan deteksi `endpwent` di `findutils` | `packages/findutils/build.sh:27`: shell syntax error near unexpected token `\\n` after `{` | Hook gagal pada sintaks shell. Validasi script hasil generasi dengan `bash -n`; timeout unduhan adalah masalah terpisah. |
| #53 | Perbaikan newline hook `findutils` | `procps/src/pmap.c:701`: `mblen` tidak dideklarasikan | Newline hook bukan solusi blocker. Perlu patch `mblen` yang sempit di `procps`, setelah memeriksa header/konfigurasi target. |
| #54 | Narrow `procps mblen` declaration patch | Timeout `curl` berulang sekitar 30 detik; build berhenti | Kegagalan unduhan/infrastruktur. Tidak cukup bukti untuk menilai patch source. Ulangi saat jaringan stabil tanpa mengubah source hanya berdasarkan run ini. |
| #55 | Wiring patch `procps mblen` ke hook | `procps/src/locale.c` memanggil `mblen` tanpa deklarasi (baris 100, 126, 236, 260, 412) | Patch belum mencakup seluruh titik atau tidak terpasang pada source yang dikompilasi. Verifikasi hook package, translation unit, dan semua pemanggilan. |
| #56 | Perbaikan newline hook `procps` | Error Bash yang sama: `setgrent/getgrent/endgrent` dan `mblen` undeclared | Newline hook bukan perbaikan API; verifikasi source hasil patch dan compile command. |
| #57 | Patch Bash Android Bionic | Bash `bashline.c` group database APIs dan `locale.c` `mblen` undeclared | Patch belum menyingkirkan seluruh API yang tidak tersedia/tidak terdeklarasi. |
| #58 | Perbaikan newline helper Bash | Bash `bashline.c` group database APIs dan `locale.c` `mblen` undeclared | Newline helper tidak menyelesaikan API compatibility; pisahkan kedua jalur perbaikan. |
| #59 | Wiring patch Bash Android compatibility | `packages/bash/build.sh:72`: `export: '/home/builder/.termux-build/bash/src': not a valid identifier` | Kesalahan shell pada assignment/export. Periksa baris hasil generasi sekitar 65–75 dan jalankan `bash -n`; ini bukan error compiler. |
| #60 | Koreksi newline hook Bash | `apt`, `bash`, `libbz2` selesai, tetapi `command-not-found` gagal: `__TERMUX_PREFIX__ not defined` (baris 25 dan 177) | Ada progres; blocker terbaru bergeser ke `command-not-found`. Telusuri konfigurasi/build flags Termux yang mendefinisikan macro prefix untuk prefix kustom. Jangan ubah package yang sudah lolos tanpa bukti regresi. |

## Pola berulang dan aturan pencegahan

### 1. Validasi hook shell sebelum build
Run #49 membuktikan kesalahan sintaks shell dapat menghentikan build sebelum compiler berjalan.

- Jalankan `bash -n` pada script package hasil modifikasi.
- Periksa pasangan `{ ...; }`, `fi`, `done`, quoting, dan backslash akhir baris.
- Pastikan hook idempotent: eksekusi berulang tidak menggandakan deklarasi atau merusak source.
- Validasi isi file hasil patch, bukan hanya exit code perintah patch.

### 2. Patch harus mengenai package dan source tree yang tepat
Masalah `IFTODT`, `mktime_z`, `sync_file_range`, `endpwent`, dan `mblen` terjadi pada package berbeda.

- Setiap patch harus menyebut package, file, simbol, dan titik penerapan.
- Pastikan source tree yang benar-benar dikompilasi sudah berubah setelah hook.
- Jangan menganggap patch satu package memperbaiki package lain.

### 3. Bedakan API tidak tersedia dari deklarasi yang hilang
`call to undeclared function` dapat berarti API tidak ada di Bionic, header tidak disertakan, feature-test macro tidak aktif, atau deklarasi tidak masuk ke translation unit.

- Periksa header target, hasil `configure`, feature macros, dan penggunaan API upstream.
- Jangan menambahkan prototipe manual jika implementasi/link symbol tidak tersedia.

### 4. Pisahkan kegagalan jaringan dari bug source
Beberapa run memuat timeout unduhan. Timeout tidak membuktikan patch source salah.

- Catat status unduhan dan status kompilasi secara terpisah.
- Ulangi run yang gagal karena jaringan tanpa mengubah source, kecuali ada bukti lain.

### 5. Catat package terakhir yang lolos dan pertama yang gagal
Run #60 membangun `apt`, `bash`, dan `libbz2`, tetapi gagal di `command-not-found`. Itu belum berarti bootstrap selesai.

- Build hanya dianggap sukses jika workflow berstatus `success` dan langkah final/artifact valid.
- Jangan mengubah package yang sudah lolos tanpa bukti regresi.

## Titik mulai percakapan berikutnya

**Run terakhir #60 gagal pada `command-not-found` karena `__TERMUX_PREFIX__` tidak terdefinisi.**

1. Mulai dari error #60; jangan mengulang audit #41–#59.
2. Periksa recipe, configure, dan build flags `command-not-found` untuk definisi `__TERMUX_PREFIX__`.
3. Pertahankan prefix target kustom: `/data/data/com.suirei.shellgpt/files/usr`.
4. Jangan ubah `apt`, `bash`, dan `libbz2` yang telah lolos di #60 kecuali ada bukti regresi.
5. Setelah #60 teratasi, lanjutkan berdasarkan package gagal berikutnya di log baru.
6. Sebelum setiap build, audit diff, validasi hook (`bash -n`), target package, idempotensi, dan source setelah patch.

## Keterbatasan audit

- Semua run #41–#60 berstatus gagal pada data Actions yang diperiksa.
- Sebagian run memuat timeout download sekaligus error kompilasi; keduanya dicatat terpisah.
- Pada #42, #52, dan #59, ringkasan log yang diekstrak tidak memperlihatkan seluruh konteks error; kesimpulan dibatasi pada bukti yang tersedia.
- Peringatan konfigurasi (misalnya PAM/shadow headers) dan warning Node.js runner tidak otomatis menjadi penyebab fatal.
- Dokumen ini adalah catatan debugging, bukan klaim bahwa solusi yang dicoba telah berhasil. Status teratasi hanya diberikan setelah log berikutnya membuktikan package lolos.
