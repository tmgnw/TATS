# Dukungan Dialog Native (alert / confirm / prompt)

Tanggal: 2026-12-29
Status: menunggu persetujuan
Ukuran: perubahan kecil, seluruhnya di lapisan engine

## Kenapa

Dialog native browser tidak terekam, tidak diperiksa, dan tidak muncul di
report. Saat playback dialognya ditelan diam-diam oleh
`StepExecutor.acceptAlerts()`, sehingga sebuah step tetap **PASS** meski
alertnya tidak pernah muncul atau isinya salah.

Contoh nyata: rekaman `TC_20261229_155` pada techstore-sandy.vercel.app.
Step 10 "Add to Cart" dilaporkan PASS, padahal yang membuktikan fitur itu
bekerja adalah alert "Ditambahkan ke keranjang!" — dan alert itu sama sekali
tidak diuji. Hasil PASS-nya menyesatkan.

Dibereskan sekarang, sebelum proyek UI web, karena perbaikannya ada di engine
yang dipakai bersama. Ditunda, pekerjaannya jadi dua kali.

## Goals

- Dialog yang muncul saat merekam tercatat sebagai step, lengkap dengan teksnya.
- Saat playback, teks dialog **dibandingkan** dengan yang direkam: cocok PASS,
  tidak cocok FAIL.
- Step dialog muncul di report HTML/PDF seperti step lain.
- `confirm()` bisa direkam sebagai Accept maupun Cancel.
- `prompt()` bisa diisi teks saat playback.
- Script `.groovy` hasil export ikut membawa perilaku yang sama.

## Non-goals

- Dialog non-native (modal HTML biasa) — itu sudah tercakup CLICK/SET_TEXT.
- Dialog `beforeunload`, `print`, dan dialog unduhan.
- Menangkap gambar dialognya; screenshot Selenium tidak memuat dialog native.
  Buktinya berupa teks, bukan gambar.
- Modul Desktop macOS.

## Anti-goals

- Jangan sampai test lama yang sudah jalan berubah hasilnya. Rekaman tanpa step
  dialog harus tetap berperilaku persis seperti sekarang.
- Jangan membuat playback menggantung menunggu dialog yang tidak akan datang.

## Constraints

- **Perilaku default yang merusak.** Saat merekam, `WebDriverFactory.create`
  dipanggil dengan `acceptAlerts = false`, dan `unhandledPromptBehaviour` tidak
  di-set. Default W3C adalah *dismiss and notify*, jadi `executeScript` pada
  polling 300ms kemungkinan besar membuang dialognya sendiri sebelum sempat
  terbaca. Ini asumsi pertama yang harus dibuktikan saat implementasi.
- Selama dialog terbuka, perintah WebDriver selain `switchTo().alert()` menolak
  bekerja. Pengecekan dialog harus dilakukan **sebelum** `executeScript`.
- `recorder.js` tidak bisa membantu: `alert()` bukan event DOM.
- Safari menangani dialog berbeda dari Chromium; dukungan Safari boleh menyusul.

## Approaches

**A. Deteksi dari sisi Java (dipilih).** `BrowserRecorder.poll()` mengintip
`driver.switchTo().alert()` sebelum menguras event, membaca teksnya, mencatat
step, lalu menutup dialognya. Saat merekam, `unhandledPromptBehaviour` di-set
`IGNORE` supaya dialog tidak dibuang driver.
Kelebihan: `recorder.js` tidak disentuh; dialog benar-benar muncul ke pengguna,
jadi rekaman jujur; cocok dengan arsitektur yang sudah ada.

**B. Menimpa `window.alert/confirm/prompt` di `recorder.js`.** Pesan tertangkap
seketika tanpa balapan dengan polling.
Ditolak karena: dialognya jadi tidak benar-benar muncul, sehingga rekaman tidak
lagi mencerminkan yang dialami pengguna; dan alert yang menyala sebelum script
tersuntik tetap lolos.

## Desain

- `ActionType` bertambah: `ALERT_ACCEPT`, `ALERT_DISMISS`.
  `value` = teks dialog yang diharapkan.
- `Step` bertambah satu field `promptText` untuk teks yang diketikkan ke
  `prompt()`. Rencana awal menitipkannya di `label` dibatalkan: `label` adalah
  deskripsi yang tampil di tabel, keduanya akan bertabrakan. Gson mengisi field
  yang tidak ada di JSON dengan null, jadi rekaman lama tetap terbaca.
- Saat merekam: `unhandledPromptBehaviour = IGNORE`; `poll()` cek dialog dulu,
  catat step, accept, baru lanjut menguras event DOM.
- Saat playback: `acceptAlerts()` yang membabi buta di awal tiap step diganti —
  hanya menyapu dialog nyasar bila step berikutnya **bukan** step dialog.
  Step `ALERT_*` menunggu dialog sampai batas waktu, bandingkan teks, lalu
  accept/dismiss. Tidak muncul atau teks beda → FAIL dengan pesan yang jelas.
- `GroovyScriptGenerator` mengeluarkan blok yang setara untuk step dialog.
- UI tabel step tidak diubah; kolom Action/XPath/Value/Label sudah generik.

## Diserahkan ke pelaksana

- Berapa lama menunggu dialog sebelum dinyatakan gagal.
- Cocokkan teks persis atau abaikan spasi di ujung.
- Seberapa cepat polling perlu dipercepat agar tidak kehilangan dialog.
- Perlu tidaknya tombol untuk mengubah Accept jadi Dismiss di tabel step.
