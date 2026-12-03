# ShellGPT Termux Bootstrap — Riwayat Workflow #1–#20

> Dokumentasi audit berdasarkan GitHub Actions run, job, log yang masih tersedia, nama commit, dan workflow saat ini. Dibuat 2026-12-04.
>
> **Tujuan:** menjadi konteks teknis untuk percakapan berikutnya agar debugging build terbaru tidak perlu mengulang pembacaan seluruh riwayat.
>
> **Repositori:** [RyouRey/ShellGPT](https://github.com/RyouRey/ShellGPT)  
> **Workflow:** `.github/workflows/build-termux-bootstrap.yml`  
> **Target:** bootstrap Termux ARM64 (`aarch64`) dengan prefix ShellGPT `/data/data/com.suirei.shellgpt/files/usr`.

## Status ringkas

- Workflow #1 sampai #20 semuanya tercatat berakhir dengan `failure` di GitHub Actions.
- Beberapa run sempat menyelesaikan sebagian besar kompilasi; itu **tidak sama** dengan workflow sukses atau artefak final terverifikasi.
- Ada kegagalan yang murni infrastruktur/unduhan, ada masalah runner/Docker, dan ada masalah kompatibilitas Android Bionic/toolchain.
- Run yang tidak memiliki job (terutama #7 dan #16) perlu diperlakukan sebagai kegagalan sebelum job berjalan; jangan mengarang penyebab build package untuk run tersebut.
- **Tidak ada klaim bahwa suatu patch telah terbukti menyelesaikan masalah hanya karena commit perbaikannya ada.** Bukti penyelesaian memerlukan build lanjutan yang melewati tahap terkait.

## Riwayat per workflow

### #1 — Python: modul `_tkinter` tidak terbentuk
- **Hasil:** gagal saat membangun paket `apt` untuk `aarch64`.
- **Bukti log:** `ERROR: Python module library _tkinter not built`.
- **Kategori:** dependensi/modul Python opsional yang tidak tersedia dalam lingkungan build Android.
- **Perbaikan yang kemudian dimasukkan ke workflow:** menghapus `_tkinter` dari daftar modul yang dibangun pada `packages/python/build.sh` (`sed -i 's/ _tkinter / /'`).
- **Pencegahan:** jangan menganggap semua modul opsional CPython wajib ada pada Android; verifikasi kebutuhan runtime sebelum memaksa modul yang bergantung pada library desktop.
- **Catatan:** kegagalan Python adalah titik gagal eksplisit pada run ini.

### #2 — Pembersihan filesystem salah sasaran
- **Hasil:** gagal pada perintah cleanup.
- **Bukti log:** `rm: cannot remove '/bin' ...`, disusul percobaan terhadap direktori root seperti `/usr`, `/var`, `/tmp`, `/system`.
- **Kategori:** kesalahan path/cleanup yang berpotensi merusak lingkungan runner/container.
- **Perbaikan/pencegahan:** cleanup hanya boleh menyasar direktori kerja yang telah divalidasi; gunakan variabel path absolut yang dibatasi ke workspace, periksa nilainya sebelum `rm -rf`, dan jangan pernah membentuk target cleanup dari variabel kosong atau tidak tervalidasi.
- **Larangan regresi:** jangan menghidupkan kembali perintah cleanup yang dapat melebar ke root filesystem.

### #3 — Build bootstrap selesai, pemindahan ZIP gagal
- **Hasil:** build script melaporkan `Finished successfully (aarch64)`, tetapi job tetap gagal.
- **Bukti log:** `mv: cannot create regular file '/home/builder/termux-packages/bootstrap-aarch64.zip': Permission denied`.
- **Kategori:** izin akses output antara Docker/container dan direktori host.
- **Perbaikan yang kemudian dicoba:** penyesuaian permission direktori repository yang di-mount ke Docker.
- **Pencegahan:** periksa UID/GID dan permission pada direktori output dari dalam container; jangan hanya mengandalkan keberhasilan kompilasi.
- **Penting:** run ini bukan build sukses end-to-end karena ZIP tidak berhasil dipindahkan.

### #4 — Unduhan sumber `attr` gagal
- **Hasil:** gagal saat mengambil source package.
- **Bukti log:** HTTP 502 dari Savannah dan `Failed to download ... attr-2.6.0.tar.gz`.
- **Kategori:** kegagalan jaringan/mirror eksternal, bukan bukti patch kode package salah.
- **Perbaikan yang dicoba:** pengalihan URL Savannah ke mirror alternatif pada workflow.
- **Pencegahan:** klasifikasikan HTTP 5xx/timeout sebagai kegagalan unduhan; sebelum mengubah source patch, cek URL, mirror, checksum, dan kemungkinan retry.
- **Catatan:** mirror alternatif tetap perlu diverifikasi ketersediaan dan kesesuaian file-nya.

### #5 — Unduhan sumber `acl` gagal
- **Hasil:** gagal pada unduhan dependency.
- **Bukti log:** berulang kali menerima HTTP 502/504 dari `download.savannah.gnu.org`, lalu `Failed to download ... acl-2.4.0.tar.gz`.
- **Kategori:** gangguan jaringan/mirror.
- **Perbaikan yang dicoba:** pengalihan sumber unduhan Savannah ke mirror alternatif.
- **Pencegahan:** jangan membuat perubahan C/C++ untuk error yang terjadi sebelum kompilasi; pastikan URL alternatif menunjuk ke source release yang sama dan checksum tetap cocok.

### #6 — Linker Android dan permission output
- **Hasil:** build berjalan jauh, tetapi job berakhir gagal.
- **Bukti log penting:** `ld.lld: error: undefined symbol: _mcount`; kemudian proses output juga gagal dengan `mv ... bootstrap-aarch64.zip: Permission denied`.
- **Kategori:** setidaknya dua isu terpisah: simbol profiling/linker pada salah satu dependency dan permission output Docker.
- **Perbaikan yang perlu dipisahkan:** (1) telusuri siapa yang menambahkan instrumentasi/profiling yang memerlukan `_mcount`; (2) perbaiki permission output seperti pada #3. Jangan menganggap perbaikan permission otomatis memperbaiki linker.
- **Pencegahan:** catat error compiler/linker pertama, bukan hanya error terakhir; bedakan error yang diabaikan oleh Makefile dari penyebab akhir job gagal.

### #7 — Workflow gagal sebelum job tersedia
- **Hasil:** GitHub Actions menandai run gagal, tetapi endpoint job tidak mengembalikan job.
- **Kategori:** kegagalan pada tahap workflow/run sebelum job berjalan atau job tidak tercatat.
- **Batas bukti:** tidak ada log job yang dapat dipakai untuk menyimpulkan package penyebabnya.
- **Pencegahan:** periksa status/check run dan validitas YAML/workflow sebelum mengaudit package build.

### #8 — Permission direktori repository di Docker
- **Hasil:** gagal pada step `Fix Docker bootstrap output permissions`.
- **Kategori:** masalah akses direktori bind mount dari runner ke container.
- **Perbaikan yang dimasukkan:** menjalankan `sudo chmod 0777 /home/builder/termux-packages` dari dalam Docker, lalu memeriksa permission dengan `ls -ld`.
- **Pencegahan:** verifikasi hasil permission di container sebelum memulai build; pastikan path yang diubah benar-benar direktori repository yang di-mount, bukan path lain.
- **Catatan keamanan:** permission 0777 adalah workaround CI yang luas. Jika memungkinkan, ganti dengan kepemilikan/permission minimum yang cukup setelah mekanisme UID/GID dipahami.

### #9–#10 — Penyesuaian Docker/AppArmor pada runner GitHub Actions
- **Hasil:** kedua run gagal pada tahap `Disable custom AppArmor profile in GitHub Actions`.
- **Kategori:** perbedaan kemampuan keamanan/container antara runner GitHub-hosted dan lingkungan build Termux yang diasumsikan upstream.
- **Arah perbaikan:** hilangkan opsi AppArmor khusus yang tidak didukung runner; jangan mengubah konfigurasi AppArmor global runner.
- **Pencegahan:** patch harus mencocokkan baris upstream secara tepat dan fail-fast bila pola tidak ditemukan; jangan memakai substitusi yang terlalu longgar.
- **Catatan:** commit berikutnya secara eksplisit memperbaiki pencocokan opsi AppArmor. Ini bukti adanya koreksi patch, bukan bukti keseluruhan bootstrap sudah sukses.

### #11–#12 — Patch AppArmor dan validasi workflow lanjutan
- **Hasil:** run terkait tetap gagal; log job menunjukkan kegagalan sebelum kompilasi package selesai.
- **Kategori:** integrasi Docker/AppArmor di runner CI.
- **Perbaikan yang kemudian dicoba:** memperbaiki pencocokan AppArmor dan menonaktifkan custom profile pada CI.
- **Pencegahan:** periksa hasil patch terhadap file upstream aktual yang di-checkout; validasi bahwa opsi `--security-opt apparmor=...` benar-benar hilang pada CI dan tetap tidak mengubah perilaku lokal yang diperlukan.
- **Catatan:** jangan menyamakan warning `apparmor_parser not found` dengan penyebab fatal tanpa melihat exit code step.

### #13 — Fallback NDK tanpa FUSE
- **Hasil:** gagal pada step `Fix Docker bootstrap output permissions` (run juga mencakup perubahan fallback FUSE).
- **Kategori:** keterbatasan runner GitHub-hosted yang tidak menyediakan `/dev/fuse`, ditambah isu permission output yang harus dianalisis terpisah.
- **Perbaikan yang dimasukkan:** pada CI, hilangkan kebutuhan `/dev/fuse` dan gunakan salinan toolchain NDK dengan `cp -a`; penggunaan `fuse-overlayfs` dipertahankan untuk lingkungan non-CI.
- **Pencegahan:** jangan mengasumsikan FUSE tersedia pada hosted runner; jangan menghapus fallback lokal saat memperbaiki CI.

### #14 — Diagnostik visibilitas header GMP/langinfo
- **Hasil:** gagal pada step diagnostik `Diagnose GMP langinfo header visibility`.
- **Kategori:** investigasi jalur compiler/header untuk fungsi `nl_langinfo`.
- **Batas bukti:** tidak ditemukan pesan compiler fatal yang dapat memastikan akar masalah dari ringkasan log yang tersedia; step diagnostik sendiri adalah step gagal.
- **Tindak lanjut yang kemudian dibuat:** diagnostik dipindahkan/diperluas agar memeriksa toolchain, header, PATH, dan environment build di dalam container.
- **Pencegahan:** jalankan diagnostik dalam environment package build yang sama, bukan hanya pada shell host.

### #15 — Diagnostik GMP bergantung pada PATH
- **Hasil:** gagal pada build ARM64.
- **Bukti:** workflow mulai menguji visibilitas `langinfo.h`; investigasi berikutnya menunjukkan pemilihan compiler/toolchain dan sysroot menjadi bagian penting.
- **Kategori:** compiler Android tidak selalu tersedia melalui PATH shell diagnostik biasa.
- **Perbaikan yang dicoba:** diagnostik dibuat tidak bergantung pada pencarian compiler dari PATH; gunakan compiler dan sysroot aktif yang dipakai package build.
- **Pencegahan:** jangan menguji header memakai compiler host atau compiler hasil `command -v` yang berbeda dari `$CC` aktual.

### #16 — Run tidak menghasilkan job
- **Hasil:** run berstatus gagal, tetapi GitHub tidak mengembalikan job.
- **Konteks:** commit terkait menambahkan diagnostik GMP/langinfo; commit berikutnya memperbaiki indentasi YAML.
- **Dugaan terbatas:** kemungkinan masalah parsing/struktur workflow sebelum job dimulai, tetapi log job tidak tersedia untuk membuktikannya.
- **Pencegahan:** validasi YAML setelah menyisipkan blok multiline; perhatikan indentasi block scalar dan heredoc. Tandai akar masalah sebagai belum terkonfirmasi, bukan sebagai error kompilasi.

### #17 — Indentasi YAML step diagnostik GMP
- **Hasil:** gagal pada step `Diagnose GMP langinfo header visibility`.
- **Kategori:** workflow berhasil memulai job, tetapi step diagnostik gagal.
- **Perbaikan yang dilakukan di sekitar run ini:** commit khusus memperbaiki indentasi YAML step GMP.
- **Pencegahan:** setelah perubahan YAML, pastikan workflow ter-parse dan step benar-benar menjalankan perintah yang dimaksud; bedakan error parser YAML dari exit code script diagnostik.

### #18 — Header langinfo dipasang ke sysroot NDK aktif
- **Hasil:** gagal saat membangun `apt`/dependency `libgmp`.
- **Bukti log:** `nl_langinfo` tidak dideklarasikan pada `libgmp/src/mpf/set_str.c`, diikuti incompatible integer-to-pointer conversion.
- **Akar masalah yang terlihat:** header kompatibilitas Termux tidak terlihat oleh compiler pada sysroot yang benar saat kompilasi GMP.
- **Perbaikan yang dicoba:** memasang `ndk-patches/langinfo.h` ke sysroot aktif toolchain dan menambahkan pemeriksaan deklarasi `nl_langinfo`.
- **Pencegahan:** pastikan file dipasang ke `$TERMUX_STANDALONE_TOOLCHAIN/sysroot/usr/include` yang benar-benar dipakai `$CC`; buktikan dengan include trace dan compile probe, bukan hanya keberadaan file.

### #19 — Toolchain path untuk langinfo sysroot
- **Hasil:** gagal pada build `apt`; log masih menunjukkan masalah fungsi langinfo di dependency.
- **Arah perbaikan:** menggunakan path toolchain Termux yang aktif, bukan asumsi lokasi compiler/sysroot lain.
- **Pencegahan:** selalu ambil sysroot dari environment build aktual; jangan hardcode path NDK yang mungkin berbeda antar versi atau arsitektur.

### #20 — Coreutils: `endpwent`, lalu `nl_langinfo`/`ABMON_1`
- **Hasil:** gagal saat membangun `apt` melalui dependency `coreutils`.
- **Bukti log:** awalnya `endpwent` tidak dideklarasikan pada `lib/userspec.c`; setelah perubahan terkait, kegagalan yang tampak pada run #20 bergeser ke `src/ls.c`: `nl_langinfo` dan `ABMON_1` tidak dideklarasikan.
- **Perbaikan yang ada pada workflow saat ini:** override deteksi `endpwent` dengan `ac_cv_func_endpwent=no`; untuk `ls.c` dan `sort.c`, longgarkan include guard agar header langinfo kompatibilitas ikut disertakan ketika `HAVE_NL_LANGINFO` tersedia.
- **Pencegahan:** jangan menganggap memperbaiki satu fungsi Bionic menyelesaikan seluruh kompatibilitas coreutils. Periksa setiap source file yang memakai langinfo dan kondisi preprocessor yang mengendalikan header.
- **Status:** patch lanjutan sudah tercatat di workflow saat ini, tetapi run #20 sendiri tetap gagal. Perlu run setelah patch tersebut untuk membuktikan hasil.

## Daftar masalah lintas-run dan aturan anti-regresi

| Area | Masalah yang pernah muncul | Aturan untuk debugging berikutnya |
|---|---|---|
| Python | `_tkinter` tidak dibangun pada Android | Jangan memaksa modul desktop/opsional tanpa dependency Android yang sesuai |
| Cleanup | Perintah `rm` menyasar direktori root | Batasi cleanup ke workspace tervalidasi; jangan pernah menghapus path root |
| Docker permissions | ZIP tidak bisa dipindahkan; direktori mount tidak writable | Verifikasi UID/GID dan permission dari dalam container sebelum build |
| Network | Savannah mengembalikan 502/504 | Klasifikasikan sebagai download failure; cek mirror/checksum sebelum mengubah kode |
| Runner CI | AppArmor/FUSE tidak tersedia atau tidak cocok | Buat fallback khusus CI; pertahankan jalur lokal bila diperlukan |
| Toolchain | Compiler/sysroot yang diuji berbeda dari yang dipakai build | Gunakan `$CC`, `$CPPFLAGS`, `$CFLAGS`, dan sysroot aktif dalam container |
| Android Bionic | API seperti `endpwent`, `nl_langinfo`, `ctermid` tidak tersedia/berbeda | Patch per API dan per source file; jangan mengasumsikan glibc |
| YAML/workflow | Run tanpa job, indentasi/block multiline bermasalah | Validasi struktur workflow setelah perubahan; run tanpa job bukan error package |
| Patch script | Pola upstream tidak ditemukan atau quoting/newline keliru | Fail-fast, cek jumlah kecocokan, dan verifikasi hasil file setelah patch |

## Prosedur wajib saat memperbaiki build berikutnya

1. Ambil **run terakhir**: nomor run, commit SHA, branch, status, conclusion, job, dan step pertama yang gagal.
2. Baca log step gagal dari awal error pertama sampai exit code. Jangan hanya membaca baris terakhir.
3. Klasifikasikan: workflow/YAML, runner/Docker, unduhan jaringan, konfigurasi, kompilasi, linking, instalasi, permission, atau packaging artefact.
4. Cocokkan error dengan tabel anti-regresi di atas sebelum membuat patch.
5. Periksa workflow dan source upstream yang benar-benar di-checkout pada run itu; jangan mengasumsikan struktur upstream tetap sama.
6. Buat perubahan sekecil mungkin. Hindari menggabungkan perbaikan jaringan, toolchain, permission, dan source compatibility dalam satu perubahan jika tidak saling terkait.
7. Setelah patch, verifikasi secara eksplisit bahwa patch diterapkan tepat satu kali dan target file berisi perubahan yang diharapkan.
8. Jalankan workflow dan catat hasil. Status `success` hanya boleh dinyatakan setelah job dan upload artifact berhasil.
9. Jika run gagal pada isu baru, pertahankan temuan lama sebagai riwayat; jangan mengulang patch yang sudah ada tanpa bukti regresi.
10. Sebelum menyimpulkan perbaikan, pastikan error lama tidak muncul lagi dan tidak ada regresi pada tahap yang sebelumnya telah dilewati.

## Format pembaruan dokumen untuk run selanjutnya

Tambahkan satu bagian baru untuk setiap workflow:

- Nomor run dan tautan GitHub Actions.
- Commit SHA dan pesan commit.
- Status/conclusion.
- Step pertama yang gagal.
- Error pertama yang relevan dan error penutup.
- Kategori akar masalah.
- Patch yang dibuat (file dan perubahan inti).
- Hasil verifikasi setelah patch.
- Aturan anti-regresi baru, jika ada.

**Prinsip utama:** jangan memperbaiki error berdasarkan dugaan atau pesan terakhir saja. Gunakan error pertama yang relevan, konteks step, dan bukti dari environment build aktual.
