# Changelog — What's New in Paperly

All notable changes, release previews, and update highlights for **Paperly** (`uniqueprince02/Paperly`) are documented here.
Every release in this repository embeds the matching changelog section and preview image directly on the **GitHub Release** page (kept strictly in the GitHub repository, outside the APK).

> **How to include a visual preview in every future update:**
> 1. Add a new `## [X.Y.Z] - YYYY-MM-DD` section at the top of `CHANGELOG.md`.
> 2. Add a release preview image at `docs/images/updates/vX.Y.Z.png` (or `.jpg`, or update `docs/images/updates/whats-new-latest.jpg`).
> 3. Run the **Release** workflow in GitHub Actions — it automatically pulls that section and embeds the image + Paperly logo on the GitHub Release page.

---

## [Latest] — Scanner Engine Chooser, High-Fidelity PDF to DOCX & Editable DOCX Text Boxes

![What's New in Paperly](docs/images/updates/whats-new-latest.jpg)

### What's New
- **Post-Permission Scanner Engine Chooser (New Users):** After granting camera permission for the first time in Scan, choose directly between **Paperly (offline)** and **Google scanner**, matching **Settings → Document Scanner**.
- **High-Fidelity PDF to Word (`.docx`) Conversion:** Preserves source PDF theme colors, typography weights and families, centered headers, split flush-right columns/dates, section bottom rules, bullet lists, inline styles, and compact single-page spacing.
- **Editable Floating Text Boxes in DOCX:** Insert, drag to reposition, drag-corner or step-resize, rotate (`-180°` to `180°`), style with presets, switch fonts/alignment, pick corner shapes, and customize text, fill, and border colors—saved cleanly into OOXML `<w:txbxContent>`.
- **Developer Apps in Settings (`@uniqueprince02`):** Added a **More Apps by @uniqueprince02** section in Settings showcasing **Snapwisp**, **Dhaari**, and `@uniqueprince02` projects on GitHub.

---

## [1.18.2] — In-App Updater, Responsive Liquid Glass & Studio Upgrades

<p align="center">
  <img src="docs/images/ui-home-tools.jpg" width="260" alt="Paperly Home & Tools UI" />
  &nbsp;&nbsp;
  <img src="docs/images/ui-scanner-studio.jpg" width="260" alt="Paperly Document Scanner UI" />
  &nbsp;&nbsp;
  <img src="docs/images/ui-docx-converter.jpg" width="260" alt="Paperly DOCX & PDF Converter UI" />
</p>

### What's New
- **In-App Updates & Changelog:** Download & update directly from Settings with resumable downloads, SHA-256 verification, PackageInstaller support, and per-release changelog tracking.
- **Document Scanner & Page Composer:** On-device document edge detection, perspective flattening, Sauvola B&W & illumination enhancement, Book split, two-sided ID Card composer, and Receipt mode.
- **Liquid Glass UI & Adaptive Layouts:** Blurred pinned glass headers, Dark/Light/System themes, dynamic wallpaper color support, and responsive tablet/landscape layouts.
- **Cast, Open With & Security:** Cast documents to local TVs, open files with other installed apps, and hide protected PDFs in Android Recents and screenshots.
