# Dukungan Dialog Native — Rencana Implementasi

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dialog native browser (`alert` / `confirm` / `prompt`) terekam sebagai step, teksnya diperiksa saat playback, dan muncul di report.

**Architecture:** Deteksi dari sisi Java. Saat merekam, driver dibuat dengan `unhandledPromptBehaviour = IGNORE` supaya dialog tidak dibuang driver; `BrowserRecorder.poll()` mengintip dialog sebelum menguras event DOM. Saat playback, `StepExecutor` memilih perilaku driver berdasarkan ada-tidaknya step dialog di test case, sehingga rekaman lama berjalan persis seperti sekarang. `recorder.js` tidak disentuh.

**Tech Stack:** Java 17, Selenium 4.21.0, Gson 2.11.0, JUnit 5 (baru), Gradle 8.14.3.

**Spec:** `docs/superpowers/specs/2026-12-29-recorder-alert-support-design.md`

## Global Constraints

- Java 17, `sourceCompatibility` dan `targetCompatibility` tetap `VERSION_17`.
- Test memakai Chrome asli lewat Selenium Manager; jalankan headless (`--headless=new`) agar bisa di CI. Butuh internet sekali untuk mengunduh driver.
- Halaman uji dilayani dari `file://` memakai `src/test/resources/dialogs.html`. Tidak boleh ada test yang menyentuh jaringan publik.
- Rekaman lama (JSON tanpa step dialog dan tanpa `promptText`) harus tetap terbaca dan hasil jalannya tidak berubah.
- Komentar dan javadoc kode ditulis dalam bahasa Inggris, mengikuti repo.
- Tidak ada perubahan di `src/main/java/com/bni/tats/ui/`.

## Review Focus

- **Rekaman lama pada halaman yang memunculkan alert** — harus tetap PASS dan dialognya tersapu diam-diam, persis seperti sekarang. Ditutup di Task 5.
- **Dua dialog beruntun dari satu klik** — keduanya harus terekam sebagai dua step, bukan satu. Ditutup di Task 4.
- **Pengguna menutup dialog lebih cepat dari interval polling** — step itu hilang. Yang wajib dijamin: recorder tidak melempar keluar dan rekaman sisanya tetap utuh; peringatan ditulis ke slf4j. Ditutup di Task 4.
- **Teks dialog dengan spasi atau baris baru di ujung** — perbandingan harus `trim()`, supaya pesan yang secara tampilan sama tidak dianggap gagal. Ditutup di Task 5.
- **Dialog muncul sebelum `recorder.js` tersuntik** (langsung saat halaman dibuka) — `ensureInjected` tidak boleh dipanggil selagi dialog terbuka, dan dialog itu tetap harus tercatat. Ditutup di Task 4.

---

### Task 1: Pondasi test + buktikan perilaku driver

Membuktikan asumsi utama desain: tanpa `unhandledPromptBehaviour`, dialog terbuang sendiri.

**Files:**
- Modify: `build.gradle`
- Create: `src/test/resources/dialogs.html`
- Create: `src/test/java/com/bni/tats/exec/PromptBehaviourTest.java`

**Interfaces:**
- Consumes: —
- Produces: `dialogs.html` dengan tombol ber-id `fire-alert` (memunculkan `alert('Ditambahkan ke keranjang!')`), `fire-confirm` (`confirm('Hapus item ini?')`), `fire-prompt` (`prompt('Masukkan kode kupon')`), dan `fire-two` (memunculkan `alert('Pertama')` lalu `alert('Kedua')`). Dipakai Task 4 dan 5.

- [ ] **Step 1: Tambahkan JUnit 5 ke `build.gradle`**

```gradle
testImplementation 'org.junit.jupiter:junit-jupiter:5.10.2'
testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
```

Tambahkan juga `tasks.named('test') { useJUnitPlatform() }`.

- [ ] **Step 2: Buat `src/test/resources/dialogs.html`**

Satu halaman statis berisi empat tombol di atas. Tanpa CSS, tanpa dependensi luar.

- [ ] **Step 3: Tulis test yang gagal**

```java
@Test void dialogSurvivesWhenBehaviourIsIgnore()   // IGNORE → switchTo().alert().getText() == "Ditambahkan ke keranjang!"
@Test void dialogIsDiscardedWhenBehaviourUnset()   // default → executeScript melempar UnexpectedAlertOpenException, dan sesudahnya tidak ada dialog tersisa
```

Keduanya memakai `ChromeOptions` langsung (belum lewat `WebDriverFactory`), headless, membuka `dialogs.html` lewat `file://`.

- [ ] **Step 4: Jalankan test, pastikan gagal**

Run: `./gradlew test --tests '*PromptBehaviourTest*'`
Expected: FAIL — berkas test belum ada isi yang lolos / JUnit belum terpasang.

- [ ] **Step 5: Jalankan lagi setelah fixture siap**

Run: `./gradlew test --tests '*PromptBehaviourTest*'`
Expected: PASS.

**Kalau `dialogIsDiscardedWhenBehaviourUnset` ternyata tidak melempar**, asumsi desain salah: hentikan pekerjaan dan laporkan sebelum lanjut ke Task 2.

- [ ] **Step 6: Commit**

```bash
git add build.gradle src/test
git commit -m "test: add JUnit 5 harness and characterize WebDriver prompt behaviour"
```

---

### Task 2: `PromptBehaviour` di `WebDriverFactory`

**Files:**
- Create: `src/main/java/com/bni/tats/exec/PromptBehaviour.java`
- Modify: `src/main/java/com/bni/tats/exec/WebDriverFactory.java`
- Modify: `src/main/java/com/bni/tats/recorder/BrowserRecorder.java:48`
- Modify: `src/main/java/com/bni/tats/exec/StepExecutor.java:58`
- Test: `src/test/java/com/bni/tats/exec/WebDriverFactoryTest.java`

**Interfaces:**
- Consumes: `dialogs.html` dari Task 1.
- Produces: `enum PromptBehaviour { ACCEPT, IGNORE }`; `WebDriverFactory.create(Browser, PromptBehaviour)` menggantikan versi `boolean`. Dipakai Task 4 dan 5.

- [ ] **Step 1: Tulis test yang gagal**

```java
@Test void ignoreLeavesDialogOpen()   // create(CHROME, IGNORE) → dialog masih terbaca setelah klik
@Test void acceptClosesDialog()       // create(CHROME, ACCEPT) → setelah klik, NoAlertPresentException
```

- [ ] **Step 2: Jalankan test, pastikan gagal**

Run: `./gradlew test --tests '*WebDriverFactoryTest*'`
Expected: FAIL — `PromptBehaviour` belum ada.

- [ ] **Step 3: Buat `PromptBehaviour` dan ubah `WebDriverFactory`**

`create(Browser browser, PromptBehaviour prompts)`. `ACCEPT` memasang `UnexpectedAlertBehaviour.ACCEPT` seperti sekarang; `IGNORE` memasang `UnexpectedAlertBehaviour.IGNORE` — bukan membiarkannya kosong, karena Task 1 membuktikan kosong berarti dibuang.

- [ ] **Step 4: Sesuaikan kedua pemanggil**

`BrowserRecorder:48` → `IGNORE`. `StepExecutor:58` → `ACCEPT` (perilaku tetap sama persis seperti sekarang; Task 5 yang membuatnya bersyarat).

- [ ] **Step 5: Jalankan seluruh test**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add src
git commit -m "refactor: replace acceptAlerts flag with PromptBehaviour enum"
```

---

### Task 3: Tipe step dialog dan penyimpanannya

**Files:**
- Modify: `src/main/java/com/bni/tats/model/ActionType.java`
- Modify: `src/main/java/com/bni/tats/model/Step.java`
- Test: `src/test/java/com/bni/tats/persistence/TestCaseStoreDialogTest.java`

**Interfaces:**
- Consumes: —
- Produces: `ActionType.ALERT_ACCEPT`, `ActionType.ALERT_DISMISS`; `Step.getPromptText()` / `setPromptText(String)`. `value` menyimpan teks dialog yang diharapkan. Dipakai Task 4, 5, 6.

- [ ] **Step 1: Tulis test yang gagal**

```java
@Test void savesAndLoadsDialogStep()      // simpan TestCase berisi ALERT_ACCEPT + promptText, muat lagi, semua field sama
@Test void loadsOldJsonWithoutPromptText() // JSON lama tanpa promptText → termuat, getPromptText() == null, langkah lain utuh
```

Test kedua memakai string JSON literal gaya rekaman lama, bukan file hasil Task sebelumnya.

- [ ] **Step 2: Jalankan test, pastikan gagal**

Run: `./gradlew test --tests '*TestCaseStoreDialogTest*'`
Expected: FAIL — `ALERT_ACCEPT` tidak dikenal.

- [ ] **Step 3: Tambahkan dua nilai enum dan field `promptText`**

Letakkan `ALERT_ACCEPT` dan `ALERT_DISMISS` di kelompok web pada `ActionType`, dengan javadoc singkat berbahasa Inggris. `promptText` menyusul pola field lain di `Step`.

- [ ] **Step 4: Jalankan test**

Run: `./gradlew test --tests '*TestCaseStoreDialogTest*'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src
git commit -m "feat: add ALERT_ACCEPT/ALERT_DISMISS step types and Step.promptText"
```

---

### Task 4: Merekam dialog

Dialog dibiarkan terbuka agar pengguna menutupnya sendiri — rekaman mencerminkan yang benar-benar dialami. Satu dialog hanya dicatat sekali.

**Files:**
- Modify: `src/main/java/com/bni/tats/recorder/BrowserRecorder.java`
- Test: `src/test/java/com/bni/tats/recorder/BrowserRecorderDialogTest.java`

**Interfaces:**
- Consumes: `PromptBehaviour.IGNORE` (Task 2), `ActionType.ALERT_ACCEPT` (Task 3), `dialogs.html` (Task 1).
- Produces: step `ALERT_ACCEPT` dengan `xpath` kosong, `value` = teks dialog, `label` = `"Dialog: " + teks`.

- [ ] **Step 1: Tulis test yang gagal**

```java
@Test void recordsAlertAsStep()          // klik fire-alert → satu step ALERT_ACCEPT, value "Ditambahkan ke keranjang!"
@Test void recordsEachDialogOnce()       // dialog dibiarkan terbuka melewati beberapa siklus poll → tetap satu step
@Test void recordsTwoDialogsInSequence() // klik fire-two, tutup satu per satu → dua step, "Pertama" lalu "Kedua"
@Test void survivesDialogClosedBetweenPolls() // dialog muncul dan ditutup dalam satu interval → tidak ada step, tidak ada exception lolos, step berikutnya tetap terekam
@Test void recordsDialogFiredOnPageLoad()     // halaman memunculkan alert saat dibuka, sebelum recorder.js sempat tersuntik → step tetap tercatat
```

Perlu satu berkas uji tambahan `src/test/resources/dialog-on-load.html` yang memanggil `alert('Selamat datang')` saat dimuat.

Test mengumpulkan step lewat `Consumer<Step>` yang sudah jadi parameter konstruktor; dialog ditutup dari sisi test dengan `switchTo().alert().accept()`.

- [ ] **Step 2: Jalankan test, pastikan gagal**

Run: `./gradlew test --tests '*BrowserRecorderDialogTest*'`
Expected: FAIL — tidak ada step dialog yang dihasilkan.

- [ ] **Step 3: Ubah `poll()` agar memeriksa dialog lebih dulu**

Urutannya: cek dialog → kalau ada dan teksnya berbeda dari yang terakhir dicatat, catat step dan simpan teksnya di field `pendingDialogText`, lalu **keluar dari poll tanpa memanggil `ensureInjected` atau `executeScript`** (keduanya gagal selagi dialog terbuka). Kalau tidak ada dialog, kosongkan `pendingDialogText` dan lanjutkan penguras event seperti sekarang.

- [ ] **Step 4: Catat dialog yang terlewat**

`BrowserRecorder` belum punya jalur log apa pun, dan konstruktornya tidak boleh bertambah parameter karena itu memaksa perubahan di `ui/`. Pakai slf4j: `LoggerFactory.getLogger(BrowserRecorder.class).warn(...)` saat `executeScript` melempar `UnexpectedAlertOpenException`. slf4j-simple sudah terpasang dan task `run` menyetelnya di level WARN, jadi barisnya muncul di konsol tempat TATS dijalankan — **bukan** di panel Run Log. Catat keterbatasan itu di bagian Keterbatasan.

- [ ] **Step 5: Jalankan test**

Run: `./gradlew test --tests '*BrowserRecorderDialogTest*'`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add src
git commit -m "feat: record native dialogs as ALERT_ACCEPT steps"
```

---

### Task 5: Memutar ulang dialog

**Files:**
- Modify: `src/main/java/com/bni/tats/exec/StepExecutor.java`
- Test: `src/test/java/com/bni/tats/exec/StepExecutorDialogTest.java`

**Interfaces:**
- Consumes: `PromptBehaviour` (Task 2), tipe step dan `promptText` (Task 3).
- Produces: `StepResult` dengan `status` `PASS`/`FAIL` untuk step dialog.

- [ ] **Step 1: Tulis test yang gagal**

```java
@Test void passesWhenDialogTextMatches()        // ALERT_ACCEPT dengan teks tepat → PASS
@Test void passesWhenOnlyWhitespaceDiffers()    // teks direkam dengan spasi di ujung → tetap PASS
@Test void failsWhenDialogTextDiffers()         // FAIL, pesan error memuat teks yang diharapkan dan yang muncul
@Test void failsWhenNoDialogAppears()           // FAIL, pesan error menyebut dialog tidak muncul
@Test void dismissesConfirm()                   // ALERT_DISMISS → halaman menerima false
@Test void sendsPromptText()                    // promptText terisi → halaman menerima teks itu
@Test void oldRecordingOnAlertPageStillPasses() // test case tanpa step dialog pada halaman yang memunculkan alert → PASS, seperti sekarang
```

- [ ] **Step 2: Jalankan test, pastikan gagal**

Run: `./gradlew test --tests '*StepExecutorDialogTest*'`
Expected: FAIL — step dialog belum ditangani.

- [ ] **Step 3: Pilih perilaku driver berdasarkan isi test case**

Di `runOnce`, sebelum membuat driver: kalau ada satu saja step bertipe dialog, pakai `IGNORE`; kalau tidak, pakai `ACCEPT`. Ini yang menjaga rekaman lama tetap sama persis.

- [ ] **Step 4: Jadikan sapuan dialog bersyarat**

`acceptAlerts(driver)` di awal tiap step hanya dijalankan bila step yang sedang diproses **bukan** step dialog.

- [ ] **Step 5: Tangani `ALERT_ACCEPT` dan `ALERT_DISMISS`**

Tunggu dialog sampai `WAIT_SECONDS` lewat `ExpectedConditions.alertIsPresent()`. Bandingkan `getText().trim()` dengan `value.trim()`; tidak cocok → lempar dengan pesan yang memuat keduanya. Kalau `promptText` terisi, `sendKeys` dulu. Lalu `accept()` atau `dismiss()`. Screenshot diambil **setelah** dialog tertutup, karena dialog native tidak ikut terpotret.

- [ ] **Step 6: Jalankan seluruh test**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add src
git commit -m "feat: replay and verify native dialogs during playback"
```

---

### Task 6: Export ke Groovy

**Files:**
- Modify: `src/main/java/com/bni/tats/codegen/GroovyScriptGenerator.java`
- Test: `src/test/java/com/bni/tats/codegen/GroovyScriptGeneratorDialogTest.java`

**Interfaces:**
- Consumes: tipe step dan `promptText` (Task 3).
- Produces: —

- [ ] **Step 1: Tulis test yang gagal**

```java
@Test void emitsAcceptBlockForAlertStep()   // script memuat pemeriksaan teks lalu accept()
@Test void emitsDismissBlockForDismissStep()
@Test void emitsSendKeysWhenPromptTextSet()
```

Test memeriksa potongan string pada script yang dihasilkan, bukan menjalankannya.

- [ ] **Step 2: Jalankan test, pastikan gagal**

Run: `./gradlew test --tests '*GroovyScriptGeneratorDialogTest*'`
Expected: FAIL.

- [ ] **Step 3: Keluarkan blok dialog**

Tambahkan cabang untuk kedua tipe step. Catatan penting: `setUnhandledPromptBehaviour(ACCEPT)` yang sekarang selalu ditulis di pembuka script akan memakan dialognya sebelum sempat diperiksa — ganti jadi `IGNORE` bila script memuat step dialog.

- [ ] **Step 4: Jalankan seluruh test**

Run: `./gradlew test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add src
git commit -m "feat: export native dialog steps to generated Groovy scripts"
```

---

### Task 7: Pemeriksaan menyeluruh

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Clean build dan seluruh test**

Run: `./gradlew clean build`
Expected: BUILD SUCCESSFUL, seluruh test lolos.

- [ ] **Step 2: Rekam ulang skenario nyata**

Rekam `https://techstore-sandy.vercel.app/` sampai "Add to Cart" seperti `TC_20261229_155`, lalu jalankan. Report harus memuat satu step dialog berisi "Ditambahkan ke keranjang!".

- [ ] **Step 3: Jalankan `TC_20261229_155` yang lama apa adanya**

Expected: tetap 10 step, tetap PASS — bukti rekaman lama tidak terpengaruh.

- [ ] **Step 4: Tulis bagian dialog di README**

Satu paragraf di bagian recorder workflow: dialog terekam otomatis, ubah step jadi `ALERT_DISMISS` untuk menguji Cancel, isi `promptText` untuk `prompt()`.

- [ ] **Step 5: Commit**

```bash
git add README.md
git commit -m "docs: document native dialog support"
```

## Keterbatasan yang disengaja

- WebDriver tidak bisa membedakan `alert`, `confirm`, dan `prompt`, dan tidak bisa tahu pengguna menekan OK atau Cancel. Semua dialog direkam sebagai `ALERT_ACCEPT`; untuk menguji Cancel, ubah step itu jadi `ALERT_DISMISS` di tabel.
- Dialog yang ditutup lebih cepat dari satu siklus poll (300 ms) tidak terekam, **tanpa peringatan apa pun**. Rencana semula menjanjikan peringatan slf4j; ternyata kasus itu tidak terdeteksi sama sekali dari sisi Java — `switchTo().alert()` hanya melihat dialog yang masih terbuka — sehingga peringatannya dihapus dan keterbatasannya didokumentasikan di README.
- Dua dialog berteks identik beruntun hanya tercatat satu step: API alert tidak bisa membedakan "dialog yang sama masih terbuka" dari "dialog kedua yang identik".
- `ALERT_DISMISS` dan `promptText` belum punya kontrol di UI (Global Constraint melarang menyentuh `ui/`), jadi keduanya baru bisa dipakai dengan menyunting berkas JSON test case. README menyebutkan ini apa adanya.
- Safari belum diuji. Penanganan dialognya berbeda dari Chromium.
