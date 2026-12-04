# Bootstrap Termux — Catatan Workflow #41–#60

Tanggal penyusunan: 2026-12-04  
Repository pencatatan: `RyouRey/ShellGPT`  
Tujuan: konteks ringkas untuk percakapan debugging berikutnya. Catatan ini hanya mendokumentasikan hasil dan keputusan; tidak mengubah kode bootstrap atau menjalankan ulang workflow.

## Ringkasan status

| Workflow | Status yang tercatat | Temuan / tindakan |
|---|---|---|
| #41 | Gagal | Detail error spesifik belum tersedia pada konteks yang dapat diverifikasi. Jangan menebak penyebab; ambil log job sebelum memperbaiki. |
| #42 | Gagal | Detail error spesifik belum tersedia. Periksa log sebelum mengubah kode. |
| #43 | Gagal | Detail error spesifik belum tersedia. Periksa log sebelum mengubah kode. |
| #44 | Gagal | Awalnya dilaporkan masih berjalan; kemudian dikonfirmasi gagal. Detail akar masalah belum tersedia pada ringkasan percakapan yang tersimpan. |
| #45 | Gagal | Detail akar masalah belum tersedia. |
| #46 | Gagal | Telah dilaporkan gagal; log dan penyebab spesifik perlu diverifikasi dari GitHub. |
| #47 | Gagal | Telah dilaporkan gagal; log dan penyebab spesifik perlu diverifikasi dari GitHub. |
| #48 | Belum terkonfirmasi | Tidak ada status/diagnosis yang cukup dalam konteks yang tersedia. |
| #49 | Belum terkonfirmasi | Tidak ada status/diagnosis yang cukup dalam konteks yang tersedia. |
| #50 | Belum terkonfirmasi | Tidak ada status/diagnosis yang cukup dalam konteks yang tersedia. |
| #51 | Belum terkonfirmasi | Tidak ada status/diagnosis yang cukup dalam konteks yang tersedia. |
| #52 | Gagal | Telah dilaporkan gagal; akar masalah belum dapat dipastikan dari ringkasan yang tersedia. |
| #53 | Gagal | Telah dilaporkan gagal; akar masalah belum dapat dipastikan dari ringkasan yang tersedia. |
| #54 | Gagal (gangguan unduhan) | Unduhan `bzip2-1.0.8.tar.xz` dari Fossies mengalami timeout. Ini kegagalan jaringan/sumber unduhan, bukan bukti bahwa patch atau kode paket salah. Tindakan: jangan mengubah patch karena timeout; ulangi setelah konektivitas pulih atau gunakan sumber mirror tepercaya yang kompatibel dan verifikasi checksum. |
| #55 | Gagal | Log Actions menunjukkan kompilasi Bash gagal: `setgrent`, `getgrent`, `endgrent`, dan `mblen` tidak dideklarasikan. |
| #56 | Gagal | Log Actions menunjukkan error Bash yang sama: API group database tidak dideklarasikan dan `mblen` tidak dideklarasikan di `locale.c`. |
| #57 | Gagal | Telah dilaporkan gagal; detail log belum tersedia dalam ringkasan. |
| #58 | Gagal | Telah dilaporkan gagal; detail log belum tersedia dalam ringkasan. |
| #59 | Gagal | Telah dilaporkan gagal; detail log belum tersedia dalam ringkasan. |
| #60 | Gagal | Telah dilaporkan gagal; detail log belum tersedia dalam ringkasan. |

**Catatan penting:** “Belum terkonfirmasi” berarti bukti status tidak ditemukan di konteks yang tersedia, bukan berarti workflow sukses atau tidak pernah dijalankan. Untuk workflow yang berstatus gagal tetapi belum memiliki diagnosis, jangan membuat perbaikan berdasarkan dugaan.

## Bukti log tambahan yang belum terpetakan ke nomor workflow

Terdapat arsip log bernama `8_Build ARM64 bootstrap.txt` (log bertanggal 2026-12-02). Log tersebut menunjukkan:

- Bootstrap ARM64 menjalankan build paket `apt`.
- Kegagalan terjadi saat kompilasi dependency `libgmp`, pada `mpf/set_str.c:132`.
- Error utama: pemanggilan `nl_langinfo` tidak dideklarasikan; macro `GMP_DECIMAL_POINT` mengembang menjadi pemanggilan tersebut.
- Error lanjutan: konversi integer ke pointer karena deklarasi fungsi tidak tersedia.
- Build berhenti pada target `set_str.lo`, kemudian `make` exit code 2 dan `apt` gagal dibangun untuk `aarch64`.

**Jangan kaitkan log ini ke #41–#60 tanpa mencocokkan run ID/nomor workflow.** Log ini hanya bukti masalah kompilasi GMP yang perlu diperiksa bila error serupa muncul lagi.

Arah investigasi jika error GMP yang sama terulang:
1. Periksa konfigurasi hasil `configure` GMP dan header locale yang dipakai pada target Android.
2. Bandingkan patch/recipe GMP yang sedang digunakan dengan recipe Termux upstream untuk versi GMP tersebut.
3. Pilih perbaikan pada recipe/patch yang sesuai (misalnya memastikan deklarasi/header yang benar atau menonaktifkan jalur locale yang memang tidak tersedia pada target), bukan menambahkan deklarasi fungsi secara asal.
4. Uji ulang hanya setelah perubahan terisolasi; pastikan build `libgmp` dan paket `apt` selesai sebelum menyimpulkan masalah teratasi.

## Pelajaran dan aturan anti-regresi

1. **Pisahkan kegagalan kode dari kegagalan infrastruktur.** Timeout unduhan (#54) tidak boleh ditangani dengan patch source.
2. **Jangan mengubah beberapa penyebab sekaligus.** Satu perubahan terarah per akar masalah memudahkan atribusi hasil build.
3. **Jangan menyentuh build yang masih berjalan.** Tunggu status final, lalu ambil log job yang gagal.
4. **Jangan menganggap seluruh workflow gagal pada tahap yang sama.** Ambil nama job, step gagal, pesan compiler, dan exit code sebelum menentukan paket penyebab.
5. **Jangan salah menganggap hasil sukses.** GitHub Actions menunjukkan #55 dan #56 gagal pada kompilasi Bash. Tidak ada baseline sukses di #51–#60; verifikasi status dari Actions sebelum menyatakan build lolos.
6. **Jangan menyimpulkan #48–#51 atau akar masalah #41–#53/#57–#60 tanpa log.** Status ringkas saja tidak cukup untuk diagnosis teknis.

## Prosedur untuk percakapan debugging berikutnya

Saat diminta memperbaiki build terbaru:

1. Baca file ini terlebih dahulu; jangan mengulang analisis semua workflow lama.
2. Identifikasi nomor workflow terbaru dan status akhirnya dari GitHub.
3. Jika masih `in_progress`, jangan ubah kode; tunggu hasil final.
4. Jika gagal, ambil log job/step yang gagal dan klasifikasikan: source/compiler, dependency/recipe, download/network, environment/toolchain, atau packaging.
5. Cocokkan error dengan bagian “Bukti log tambahan” dan aturan anti-regresi di atas.
6. Periksa diff kode/recipe sejak baseline sukses #55–#56 sebelum mengusulkan patch.
7. Setelah perbaikan, catat nomor workflow, akar masalah yang dibuktikan log, perubahan persis, hasil validasi, dan risiko regresi ke file ini atau catatan lanjutan.

## Batas bukti

Catatan ini diperbarui setelah memeriksa GitHub Actions secara langsung untuk #51–#60. Seluruh run #51–#60 berstatus `failure`. Untuk diagnosis per run #51–#60, gunakan `docs/bootstrap-workflow-51-60.md`; log lengkap #41–#50 tidak diaudit ulang dalam pembaruan ini.
