# TATS — Thomas Automation Tools System

A Java desktop app (à la Katalon) for **record-and-playback UI test automation**.
Create a project, record your actions, run them back with per-step screenshots, and
export a polished HTML/PDF report. Two platforms are implemented:

- **Web** — records browser actions and the **XPath** of each element, plays them back
  with Selenium (data-driven from Excel, multi-browser), exports a `.groovy` script.
- **Desktop (macOS)** — records clicks + typed text on a native app and captures the
  **macOS Accessibility object** (role / title / `AXIdentifier`) under each click,
  replays with `java.awt.Robot`.

It opens with a **project launcher** (New / Open / Recent). Each project is a
self-contained folder (`test-cases/`, `test-suites/`, `data-files/`, `reports/`,
`scripts/` + a `project.tats.json`), so projects never collide. Projects are created
**outside this repo** (default `~/Documents/TATS`).

### Highlights

- **Record** — capture clicks / text / dropdowns; web computes an XPath per element,
  desktop captures the Accessibility object (or screen coordinates).
- **Edit steps** — delete / reorder / inline-edit; the script regenerates automatically.
- **Test Cases & Test Suites** — save/reopen recordings (JSON); group several test
  cases and run them in sequence.
- **Data Files** — attach an Excel `.xlsx`; use `${col}` in step values to run once per
  data row (data-driven).
- **Run** — per-step PASS / FAIL with a screenshot after every step; a failing step
  stops that iteration; retries re-run it.
- **Reports** — formal HTML/PDF report: cover page, table of contents with page
  numbers, Total/Passed/Failed summary, detail table, and a per-step appendix with
  embedded screenshots.
- **Multi-browser (web)** — Chrome / Firefox / Edge / Safari first-class; Opera /
  Prisma Access best-effort.
- **Export scripts** — choose **Groovy (.groovy)** (e.g. Katalon Studio) or
  **Playwright TS (.spec.ts)** (`npx playwright test`) in the script format selector.

> Built iteratively with Claude Code. Web automation is the most battle-tested path;
> the macOS Desktop module is newer (needs Accessibility + Screen Recording permission).

## Requirements

- **Java 17+** (tested with Temurin 17)
- **A supported browser installed** (see below). Selenium Manager auto-downloads the
  matching driver on first run (needs internet once).
- Gradle is provided via the wrapper (`./gradlew`).

### Browser support

Choose from the **Browser** dropdown (top toolbar):

| Browser | Status | Notes |
|---------|--------|-------|
| Chrome  | first-class | |
| Firefox | first-class | geckodriver auto-downloaded |
| Edge    | first-class | Chromium |
| Safari  | first-class (macOS) | enable Safari ▸ Develop ▸ *Allow Remote Automation* once (`safaridriver --enable`) |
| Opera   | best-effort | driven via ChromeDriver + Opera binary; driver/browser versions may mismatch |
| Prisma Access Browser | best-effort | Chromium-based enterprise browser; may be blocked by enterprise automation policy |

## Run

```bash
cd tats
./gradlew run
```

### Project launcher (shown first)

TATS opens a **launcher** (à la Katalon / Xcode):

- **Create New Project…** — enter a Name, pick a **Type** (Web / API / Desktop /
  Mobile), choose a Location, and (optionally) a Description. A self-contained
  project folder is created with its own `test-cases/`, `test-suites/`,
  `data-files/`, `reports/`, `scripts/` and a `project.tats.json` descriptor — so
  projects never collide.
- **Open Existing Project…** — pick a project folder (must contain `project.tats.json`).
- **Recent Projects** — double-click to reopen.

Choosing/creating a **Web** project opens the recorder below. API / Desktop / Mobile
are selectable (the project is created) but their modules are not implemented yet.

### Recorder workflow (Web project)

1. Type a **Start URL** (e.g. `https://www.saucedemo.com`) and click **● Record**.
   The browser launches and your actions are captured into the *Recorded Steps* table.
2. Click **■ Stop**. The browser closes and a `.groovy` script is generated.
3. **Edit the steps** if the recording captured something wrong:
   - Select row(s) and click **🗑 Delete** (or press Delete/Backspace) to remove them.
   - **▲ Up** / **▼ Down** reorder the selected step(s).
   - Double-click a **XPath**, **Value**, or **Label** cell to edit it inline.
   - Any of these regenerates the `.groovy` script **automatically**.
4. **Native dialogs** (`alert` / `confirm` / `prompt`) are recorded for you. When one
   pops up, TATS adds an `ALERT_ACCEPT` step whose **Value** is the text the dialog
   showed; close the dialog yourself and carry on recording. You can edit that Value
   inline like any other. On playback the step waits for the dialog, compares the
   text (ignoring surrounding whitespace) and fails the run if it is missing or
   different — so an "Added to cart" alert is actually tested, not swallowed.

   Four limits worth knowing, all of them consequences of what WebDriver exposes:

   - **Every dialog is recorded as `ALERT_ACCEPT`.** WebDriver cannot tell an
     `alert` from a `confirm` or a `prompt`, nor which button you pressed.
   - **Testing the Cancel branch, or answering a `prompt()`, needs a hand edit.**
     There is no UI control for either yet: close the project, edit
     `<project>/test-cases/<name>.json`, change `"action"` to `"ALERT_DISMISS"`
     or add `"promptText": "…"` to the step, then reopen the project.
   - **A dialog you close faster than the recorder's 300 ms poll is missed**, with
     no warning — the step simply is not there. Check the steps table after
     recording a flow that pops dialogs.
   - **Two dialogs showing the identical text, back to back, record as one step.**
     The alert API cannot distinguish "the same dialog is still open" from "an
     identical second dialog opened".

   A dialog step is written to the table only once you close the dialog, because
   the click that opened it cannot be read out of the page until then. So the step
   appears a moment later than the rest — that is the recorder keeping the two in
   the order they really happened.
5. *(Optional)* **Attach Excel…** a data file, then put `${columnName}` in step
   values (double-click a Value cell). The run repeats once per data row.
6. **Save** the recording as a **test case** using the **Save** button in the
   left **Test Cases** tab — it then appears in that list and can be reopened
   later. (**New** / **Open** / **Rename** / **Delete** manage the saved test cases;
   Rename also updates any test suite that references the case.)
7. Set **Retries** and click **▶ Run Test Case**. It runs the **currently-open test
   case** (the steps in the table) natively, step by step, taking a screenshot after
   each one. The *Run Log* shows per-step PASS/FAIL. (To run a whole suite, use
   **▶ Run Suite** in the Test Suites tab — see below.)
8. When the run finishes you're asked to **save a report as HTML or PDF** — it lists
   every step's status, timing, error, and screenshot. The **📄 Report** button
   re-saves the last run's report anytime.
9. Pick **Groovy (.groovy)** or **Playwright TS (.spec.ts)** in the format selector,
   then click **Export** (top toolbar) to write the *script file* to `workspace/scripts/`
   for use elsewhere (e.g. Katalon, Jenkins, Playwright). Note: this is a file export —
   it does **not** create a Test Case. Use **Save** (step 6) for that.

### Test Suites — run several test cases at once

Open the **Test Suites** tab (left). Click **New**, then go to the **Test Cases**
tab, select a test case and click **Add to Suite ▶** (repeat for each). Back in
**Test Suites**, reorder with ▲/▼, **Save** the suite, then **▶ Run Suite** — every
test case runs in order and one report aggregates them all.

> Two separate run buttons: **▶ Run Test Case** (top toolbar) runs only the open
> test case; **▶ Run Suite** (Test Suites tab) runs every test case in the suite.

### Data-driven example

Excel `login.xlsx`:

| username | password |
|----------|----------|
| admin    | admin123 |
| user2    | p@ss2    |

Set the username step's Value to `${username}` and the password step's to
`${password}`. Attach `login.xlsx` and Run → the test executes twice, once per row,
and the report lists both iterations.

## Desktop projects (macOS)

Create a project of type **Desktop** to record a native macOS app. Desktop objects
aren't XPath — TATS captures the **macOS Accessibility (AX) object** under each click
(role / title / `AXIdentifier`, via the AX API through JNA — an "object spy"), and
also records **screen coordinates + typed text** as a fallback. Playback currently
replays the coordinates with `java.awt.Robot`; element-based playback (locate the
object by its AX attributes) is the next step.

1. In the desktop window, pick the **Target App** (the dropdown lists running apps;
   **Refresh** to update; you can also type a name).
2. Click **● Record** — TATS brings that app to the front, then captures your global
   clicks (left/right) and typed text as steps. Each click also captures the AX object
   under it (shown in the *Target* column as `#identifier` or `AXButton "Log in"`).
   Click **■ Stop** when done. (Tip: Xcode's **Accessibility Inspector** shows the same
   AX attributes for any element.)
3. Edit / Run / Save / Export and view the per-step screenshot **report** just like
   web. **Run** activates the app and replays the steps; **Export .groovy** produces
   a standalone `Robot`-based script.

**macOS permissions (required).** Grant TATS (or the terminal/IDE launching it) both:

- *System Settings ▸ Privacy & Security ▸ **Accessibility*** (for the global recorder
  and for `Robot` to move the mouse / type), and
- *System Settings ▸ Privacy & Security ▸ **Screen Recording*** (for the per-step
  screenshots).

**Caveats (coordinate-based MVP):** playback assumes the app is in the same on-screen
position; moving/resizing the window can break it. On Retina displays the recorded
coordinates may need tuning. Double-clicks are recorded as two clicks. Element-level
(accessibility) locators are a future enhancement.

## API projects (Postman)

Create a project of type **API** to test HTTP APIs from a **Postman collection** — the
UI is laid out like Postman so it's familiar.

1. **Import Collection…** — pick a Postman **v2.1** collection export (`.json`). The
   collection tree (folders + requests) appears on the left.
2. *(Optional)* **Import Environment…** — pick a Postman environment export; its
   variables override the collection variables. `{{variable}}` references are resolved
   in URLs, headers, and bodies.
3. Click a request to view it across Postman-style tabs — **Params · Authorization ·
   Headers · Body · Scripts · Tests · Settings**. Headers/Body are editable; the others
   are read-only views of the imported request. **Send** runs that one request and shows
   the status, time, and size. **Authorization** (bearer / basic / apikey) is applied
   automatically at send (with `{{variable}}` resolved). The **response** has Postman-style
   tabs — **Body** (with a format dropdown: JSON/XML/HTML/JavaScript/YAML/Markdown/Raw/
   Hex/Base64, JSON auto-prettified), **Cookies** (Set-Cookie table), and **Headers**.
4. **▶ Run Collection** sends every request (depth-first) and produces an HTML/PDF
   **report** — one row per request with status, time, and (on failure) the response.

The imported collection/environment paths are remembered in the project, so reopening
the project reloads them.

### Test Cases & Test Suites (API)

The left panel has three tabs — **Collection**, **Test Cases**, and **Test Suites** —
mirroring the Web and Desktop modules:

- **Collection** — the imported tree. Open any request, edit it, then click
  **Save Request as Test Case** to keep it as a reusable, named API test case (stored as
  JSON under the project's `test-cases/` folder, exactly like Web/Desktop test cases).
- **Test Cases** — your saved requests. **Open** loads one back into the editor,
  **▶ Run** runs just that request (→ report), **Rename** / **Delete** manage them, and
  **Add to Suite ▶** adds the selected one to the suite being edited.
- **Test Suites** — pick/build a suite (**New** → add test cases → reorder with ▲/▼ →
  **Save**), then **▶ Run Suite** runs every test case in order and produces **one**
  combined HTML/PDF report (one row per request). Renaming a test case updates the suites
  that reference it.

**Caveats:** pass/fail is **HTTP 2xx** (Postman `pm.test` scripts and pre-request
scripts are **not** executed). So flows that depend on a script (e.g. extracting a token
from one response and injecting it into the next) won't auto-chain yet — set such values
as collection/environment variables, or run those requests individually. A JS engine for
`pm.*` scripts is a future enhancement.

## The generated script

It is plain Selenium + Groovy and fully standalone (creates its own `ChromeDriver`).
Each step calls a small helper that **scrolls the element to center first**, then acts,
and **falls back to a JS click** if a native click is intercepted by an overlay or
sticky bar (the common `element click intercepted` failure):

```groovy
WebDriver driver = new ChromeDriver()
WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(15))
JavascriptExecutor js = (JavascriptExecutor) driver

def find = { String xp -> wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath(xp))) }
def scrollTo = { WebElement el -> js.executeScript("arguments[0].scrollIntoView({block:'center'});", el); Thread.sleep(150) }
def click = { String xp ->
    WebElement el = find(xp); scrollTo(el)
    try { wait.until(ExpectedConditions.elementToBeClickable(By.xpath(xp))).click() }
    catch (Exception ignored) { js.executeScript("arguments[0].click();", el) }
}
// + setText(xp, val) and selectValue(xp, val)

try {
    driver.get('https://www.saucedemo.com')
    setText('//*[@id="user-name"]', 'standard_user')
    click('//*[@id="login-button"]')
    println 'RESULT: PASSED'
} catch (Throwable _t) {
    println 'RESULT: FAILED - ' + _t.getMessage(); throw _t
} finally {
    driver.quit()
}
```

You can also paste this into **Katalon Studio** (Test Case → *Script* view) — it's
ordinary Selenium WebDriver code.

## How recording works

`src/main/resources/recorder.js` is injected into every page. It installs
capture-phase listeners for `click` / `change`, computes an XPath for each target
(preferring `@id`, then positional paths), and stores events on
`window.__recorder.events`. The Java side (`BrowserRecorder`) polls and drains
those events every 300 ms, re-injecting the script after each navigation.

## Project layout

```
src/main/resources/recorder.js                  # injected JS: capture events + XPath
src/main/java/com/bni/tats/
  App.java                                       # entry point, launches the project launcher
  model/{ActionType,Step,TestCase,TestSuite,Browser,Project,ProjectType}.java
  recorder/BrowserRecorder.java                  # Selenium + inject + poll
  codegen/{GroovyScriptGenerator,PlaywrightTypeScriptGenerator}.java  # steps -> export/preview
  exec/{StepExecutor,TestRunner,WebDriverFactory}.java     # native per-step run + browsers
  persistence/{ProjectStore,RecentProjects,TestCaseStore,TestSuiteStore}.java
  data/ExcelDataReader.java                      # read .xlsx data files (POI)
  report/{StepResult,IterationResult,RunReport,SuiteReport,ReportGenerator}.java
  ui/{LauncherWindow,NewProjectDialog,MainWindow}.java     # Swing UI

A TATS project folder (chosen by you, e.g. ~/TATS/MyProject):
  project.tats.json                              # descriptor: name, type, description
  test-cases/  test-suites/  data-files/  reports/  reports/screenshots/  scripts/
```

Recent projects are tracked in `~/.tats/recent.json`.

## Current scope & limitations (MVP)

- Actions: **open, click, set text, select** (dropdown). Native JS alerts during
  playback are auto-accepted. No assertions / iframes yet.
- **Run executes the recorded steps natively** (per step), not the Groovy text; the
  script panel is a generated preview for **Export .groovy**.
- Reports are **per step** with a screenshot after each step (pass and fail);
  a failing step stops that iteration and the rest are marked SKIP.
- Test cases & suites persist as JSON; reports are HTML/PDF; data files are `.xlsx/.xls`.
- Data binding uses simple `${column}` substitution in step values (and the URL).
- Screenshots are embedded (base64) in the report and also saved under
  `workspace/reports/screenshots/`.
- Recording & playback run on the browser chosen in the toolbar (Chrome / Firefox /
  Edge / Safari first-class; Opera / Prisma Access best-effort).

### Possible next steps

- Assertions (verify text / element present), iframe handling
- Smarter locators (CSS, relative XPath, text-based) with fallback
- Headless mode; configurable binary/driver paths for Opera / Prisma Access
- Scheduling / CI integration (export suite + run headless)
