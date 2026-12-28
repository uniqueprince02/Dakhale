<p align="center">
  <img src="docs/images/dakhale-logo.png" width="112" alt="Dakhale App Icon" />
</p>

<h1 align="center">Dakhale <span style="font-weight:normal;">(ದಾಖಲೆ)</span></h1>

<p align="center">
  <strong>Every document, made simple.</strong><br/>
  <sub><em>Dakhale (ದಾಖಲೆ = "document" in Kannada) • </em></sub>
</p>

<p align="center">
  100% On-Device Android Document Viewer, Scanner, PDF/DOCX Editor, Converter &amp; OCR Studio<br/>
  Built with Kotlin, Jetpack Compose &amp; Material Design 3
</p>

<p align="center">
  <a href="https://github.com/uniqueprince02/Dakhale/releases/latest"><img src="https://img.shields.io/github/v/release/uniqueprince02/Paperly?color=C4501B&label=Latest%20Release&style=flat-square" alt="Latest Release" /></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%E2%80%9336)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android API 24-36" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20On--Device-C4501B?style=flat-square" alt="100% On-Device" />
  <a href="https://github.com/uniqueprince02"><img src="https://img.shields.io/badge/Developer-%40uniqueprince02-1F1A17?style=flat-square&logo=github" alt="Developer @uniqueprince02" /></a>
</p>

---

Dakhale (ದಾಖಲೆ) is a 100% on-device Android document workspace built with Kotlin, Jetpack Compose, and Material Design 3. Every file operation runs locally on your phone or tablet—no cloud uploads, no server storage, no ads, and no accounts required. 

<p align="centre">
        PRINCE DEVELOPZ 🌐 https://uniqueprince02.github.io/
</p> 
    <img width="326" height="116" alt="1000066998" src="https://github.com/user-attachments/assets/6bc7f2a5-77e0-4aa4-9799-c25879db3a93" />

---

## UI Screenshots

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/images/ui-home-tools.jpg" width="240" alt="Dakhale Home and Tools" /><br/>
      <strong>Home &amp; Tools Workspace</strong><br/>
      <sub>Liquid Glass theme, filter chips, Search &amp; Quick Scan</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/ui-scanner-studio.jpg" width="240" alt="Dakhale Document Scanner" /><br/>
      <strong>Document Scanner Studio</strong><br/>
      <sub>Live edge detection, auto-capture, Book &amp; ID modes</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/ui-docx-converter.jpg" width="240" alt="Dakhale DOCX and PDF Editor" /><br/>
      <strong>PDF to DOCX &amp; Text Boxes</strong><br/>
      <sub>Layout-faithful conversion &amp; draggable, rotatable boxes</sub>
    </td>
  </tr>
</table>

---

## What's New

<p align="center">
  <a href="CHANGELOG.md">
    <img src="docs/images/updates/whats-new-latest.jpg" width="760" alt="What's New in Dakhale" />
  </a>
</p>

### Latest Highlights
- **Micro Notes Print Maker (N-up, Duplex & Booklets):** Turn any PDF (or multiple PDFs) into compact 1–36 pages-per-sheet study notes with exact long/short-edge duplex back-side rotation, mirrored binding margins, manual duplex 2-part export, duplex alignment calibration profiles, saddle-stitch pocket booklets, smart margin cropping, legibility gauge, and ink-saver/sharpened tiny-print options.
- **Optional In-App UPI Support ("Buy Me a Coffee"):** Support Dakhale directly from **Settings** with UPI ID copy, scannable QR code, and honest payment confirmation—completely optional and ad-free.
- **Refined Dakhale Launcher Icon:** Updated adaptive, monochrome, and legacy icons so the folded-corner **D** emblem stays crisp, centered, and unclipped across circle, squircle, and rounded-square launchers.
- **Pixel-Art Seasonal & Festival Card Effects:** Automatic on-device pixel-art visuals celebrate Indian seasons, national days, and major festivals on the Home card for a few hours each day before returning to the clean glass card.
- **Untouched Google Scan Engine Mode:** When using Google's scanner, captured documents stay exactly as scanned with zero extra cropping, straightening, or enhancement.
- **Double-Tap to Smart-Zoom in PDFs:** Double-tap any paragraph or column to smoothly zoom anchored at your finger (250ms ease-out with crisp tile re-rendering), or double-tap again to zoom back out in Scroll, Single, Horizontal, and Edit modes.
- **Dakhale (ದಾಖಲೆ):** Refreshed wordmark, splash screen with Kannada subtitle (`ದಾಖಲೆ`), **Made in Dakhale** badge, and `Dakhale#` file naming—while keeping your existing files, Dakhale-named files, counters, widgets, shortcuts, and settings completely unchanged.
- **High-Fidelity PDF to Word (`.docx`) & Floating Text Boxes:** Preserves colors, font weights, headers, rules, and layout, plus draggable, resizable, rotatable (`-180°` to `180°`) floating text boxes saved cleanly into OOXML.
- **More Apps by `@uniqueprince02` in Settings:** Quick links to **Snapwisp**, **Dhaari**, and `@uniqueprince02` projects on GitHub.

> See [`CHANGELOG.md`](CHANGELOG.md) for the complete version-by-version history and visual update cards.
> Every GitHub Release automatically attaches the What's New changelog notes and preview image from `docs/images/updates/`.

---

## Feature Checklist

- **Branding & UI**: Dakhale (`ದಾಖಲೆ`) folded-corner wordmark, burnt-orange (`#C4501B`) folded-corner **D** adaptive, monochrome, and legacy launcher icons, Fraunces serif display typography + Noto Sans Kannada + Plus Jakarta Sans body + JetBrains Mono code font, Light/Dark/System theme toggle, automatic pixel-art seasonal & festival Home card moments, edge-to-edge safe areas, adaptive tablet layouts.
- **Home & Tools**: Open single or multiple files via Storage Access Framework, New Document (DOCX), New Text File (MD), Images to PDF via Android Photo Picker, Recent Files metadata list (names & sizes only, zero file content storage), Tool shortcuts grid.
- **Document Scanner**: On-device perspective detection, auto-capture ring, Sauvola B&W & illumination enhancement, Document/Book/ID Card/Receipt modes, Page Composer, plus optional Google scanner chooser (keeps Google-scanned pages completely untouched).
- **PDF Studio**:
  - View: Lazy page rendering (`PdfRenderer`) with high-DPI tile sharpening, continuous scroll, single-page, and horizontal modes, double-tap smart zoom & zoom out, pinch-to-zoom (2–4x), fit width/page, dark reading mode, page jump, thumbnail strip, text search with match counts.
  - Pages: Reorder, rotate, delete, duplicate, insert blank page, extract selected pages, split by range or every N pages into `.zip`, merge multiple PDFs, **Micro Notes Print Maker** (1–36 N-up, duplex, manual duplex, booklets, smart crop & calibration).
  - Edit: Text boxes, highlight/underline/strikethrough, freehand ink, shapes (rect, ellipse, arrow, line), image stamps, drawn/typed/uploaded signatures, whiteout, watermark, header/footer/page numbers, crop margins, undo/redo.
  - Forms & OCR: AcroForm field filling/flattening, on-device ML Kit OCR with language selection and Searchable PDF creation.
  - Compress, Protect & Convert: Light/Balanced/Strong compression, password unlock/encrypt, PDF to Word (`.docx`) preserving styles & layout, PDF pages to PNG/JPG ZIP, Images to PDF.
- **DOCX / Rich Text**: Parse & write `.docx`, headings, bold/italic/underline/strike, alignment, flush-right tabs, lists, blockquotes, horizontal rules, tables, links, draggable/resizable/rotatable styled floating text boxes, find/replace, word/char/reading-time counter, page-style preview, export `.docx`/`.pdf`/`.html`/`.md`/`.txt`.
- **Spreadsheets (XLSX / CSV)**: Multi-sheet tabs, scrollable grid, cell editing, add/delete rows & cols, sort, filter, freeze header row, formulas (`SUM`, `AVERAGE`, `COUNT`, `MIN`, `MAX`), CSV delimiter option, export `.xlsx`/`.csv`/`.json`/`.pdf`.
- **Presentations (PPTX)**: Slide viewer with thumbnail strip, WMF/EMF clipart & shadow rendering, speaker notes, export text (`.txt`/`.md`) and slide PNGs (`.zip`).
- **Text & Code (TXT / MD / JSON / HTML)**: Line numbers, syntax highlighting, word wrap toggle, JSON prettify/minify/validation, Markdown & HTML live preview, find & replace, PDF/DOCX conversion, two-file line-by-line Diff comparison.
- **Images & Screenshot Editor**: Before/after comparison slider, JPG/WebP/PNG compression, strip EXIF, rotate, flip, grayscale, aspect-ratio crop, OCR text extraction, Image-to-PDF, batch ZIP compression.
- **Universal**: Batch processing queue with progress & cancel, Save As (SAF) & Share Sheet (`FileProvider`), Settings page with `@uniqueprince02` apps & privacy notice, and in-app GitHub Releases updater with SHA-256 verification and automatic HTTP redirect support.

---

## Setup

1. Open the project in Android Studio or build from the command line using Gradle (`./gradlew :app:assembleDebug`).
2. Requires Android SDK 36 (`minSdk 24`, `targetSdk 36`) and JDK 17+.
3. No API keys or external backend configuration are needed.

---

## Releasing from a phone (with What's New & Images)

No computer is needed to create the signing key or publish signed updates:

1. **Create a fine-grained token (`GH_PAT`):**
   - In the GitHub mobile app or mobile website, open **Profile → Settings → Developer settings → Personal access tokens → Fine-grained tokens → Generate new token**.
   - Under **Repository access**, select **Only select repositories → `uniqueprince02/Dakhale`** (or your renamed `uniqueprince02/Dakhale` repo).
   - Under **Repository permissions**, set **Secrets: Read and write** and **Contents: Read** (also set **Variables: Read and write** if prompted so `EXPECTED_CERT_SHA256` can be saved automatically).
   - Generate and copy the token, then open Repository **Settings → Secrets and variables → Actions → New repository secret**, name it `GH_PAT`, and paste the token.
2. **Run "Create signing key" once:**
   - Open the **Actions** tab → **Create signing key** → **Run workflow**.
   - Wait for it to finish, open the workflow run, scroll to **Artifacts**, download **`dakhale-release-keystore-backup`** (expires in 1 day), and save it in two safe places.
   - Note: Never run this again or overwrite `KEYSTORE_BASE64`; if the key is lost, users must uninstall Dakhale once to install a build with a new key.
3. **Update `CHANGELOG.md` + release image before tagging:**
   - Add a `## [X.Y.Z] - YYYY-MM-DD` section to `CHANGELOG.md` and save an image at `docs/images/updates/vX.Y.Z.png` (or `.jpg`, otherwise `docs/images/updates/whats-new-latest.jpg` is embedded automatically).
4. **Run "Release" for any new version:**
   - Open **Actions → Release → Run workflow**, enter a version number such as `1.19.0`, and tap **Run workflow**.
   - GitHub automatically creates and pushes tag `v1.19.0`, builds and signs the release APK, verifies its certificate and `PACKAGE_NAME`, publishes **Dakhale v1.19.0** with the What's New notes + visual banner image, `dakhale-1.19.0-<versionCode>.apk`, `.sha256`, and `update.json`, and makes it available inside Dakhale's **Settings → App Updates**.

---

## Local Build & Signing Rules

- Debug build: `./gradlew :app:assembleDebug`
- Full unit test suite: `./gradlew :app:testDebugUnitTest`
- Signed release build (using your downloaded release keystore):
  ```bash
  KEYSTORE_PATH=/path/to/dakhale-release.jks STORE_PASSWORD=... KEY_PASSWORD=... \
    ./gradlew :app:assembleRelease -DAKHALE_VERSION_NAME=1.19.0 -DAKHALE_VERSION_CODE=1050
  ```
- **Never** change `applicationId` (`com.princedevelopz.dakhale` in `PACKAGE_NAME`) or replace the release signing keystore, and always increase `versionCode` in every release so future Dakhale installs update in-place without losing any files or settings. (Because the package ID changed from `com.aistudio.paperly.k7m2xq`, Android treats Dakhale as a separate app from older Paperly builds.)
