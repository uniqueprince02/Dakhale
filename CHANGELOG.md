# Changelog — What's New in Dakhale

All notable changes, release previews, and update highlights for **Dakhale** (`ದಾಖಲೆ`, formerly **Paperly**) are documented here.
Every release in this repository embeds the matching changelog section and preview image directly on the **GitHub Release** page (kept strictly in the GitHub repository, outside the APK).

> **How to include a visual preview in every future update:**
> 1. Add a new `## [X.Y.Z] - YYYY-MM-DD` section at the top of `CHANGELOG.md`.
> 2. Add a release preview image at `docs/images/updates/vX.Y.Z.png` (or `.jpg`, or update `docs/images/updates/whats-new-latest.jpg`).
> 3. Run the **Release** workflow in GitHub Actions — it automatically pulls that section and embeds the image + app logo on the GitHub Release page as **Dakhale vX.Y.Z** (`dakhale-<versionName>-<versionCode>.apk`).

---

## [1.19.0] / [Latest] — Paperly is Now Dakhale (ದಾಖಲೆ) & Double-Tap PDF Smart Zoom

![What's New in Dakhale](docs/images/updates/whats-new-latest.jpg)

### What's New
- Paperly is now Dakhale (ದಾಖಲೆ). Your files and settings are unchanged.
- **Dakhale Brand Identity:** Updated app name, Home & Splash wordmarks with folded-corner **D** emblem and Kannada subtitle (`ದಾಖಲೆ`), **Made in Dakhale** scan/collage watermark pill, `Dakhale1, Dakhale2, ...` default file counter (continuing seamlessly past existing `Paperly#` files), and `"Dakhale"` embedded document metadata across PDF, DOCX, XLSX, PPTX, and ZIP exports.
- **Double-Tap to Smart-Zoom in PDFs:** Double-tap any text block or column in a PDF to zoom cleanly into that area anchored under your finger (250ms ease-out with high-DPI tile sharpening), or double-tap again to zoom back out in Scroll, Single Page, Horizontal, and Edit modes.
- **Seamless In-Place Updates:** Preserves `applicationId` (`com.aistudio.paperly.k7m2xq`), release signing key, DataStore preferences, widgets, shortcuts, and storage so updates install cleanly over any previous Paperly release, even if the repository is renamed.
- **Post-Permission Scanner Engine Chooser & DOCX Editor:** Choose between **Dakhale (offline)** and **Google scanner** after granting camera permission, convert PDFs to layout-faithful Word (`.docx`) files, and customize draggable/rotatable floating text boxes.

---

## [1.18.2] — In-App Updater, Responsive Liquid Glass & Studio Upgrades

<p align="center">
  <img src="docs/images/ui-home-tools.jpg" width="260" alt="Dakhale Home & Tools UI" />
  &nbsp;&nbsp;
  <img src="docs/images/ui-scanner-studio.jpg" width="260" alt="Dakhale Document Scanner UI" />
  &nbsp;&nbsp;
  <img src="docs/images/ui-docx-converter.jpg" width="260" alt="Dakhale DOCX & PDF Converter UI" />
</p>

### What's New
- **In-App Updates & Changelog:** Download & update directly from Settings with resumable downloads, SHA-256 verification, PackageInstaller support, and per-release changelog tracking.
- **Document Scanner & Page Composer:** On-device document edge detection, perspective flattening, Sauvola B&W & illumination enhancement, Book split, two-sided ID Card composer, and Receipt mode.
- **Liquid Glass UI & Adaptive Layouts:** Blurred pinned glass headers, Dark/Light/System themes, dynamic wallpaper color support, and responsive tablet/landscape layouts.
- **Cast, Open With & Security:** Cast documents to local TVs, open files with other installed apps, and hide protected PDFs in Android Recents and screenshots.
