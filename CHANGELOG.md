# Changelog — What's New in Dakhale

All notable changes, release previews, and update highlights for **Dakhale** (`ದಾಖಲೆ`, formerly **Paperly**) are documented here.
Every release in this repository embeds the matching changelog section and preview image directly on the **GitHub Release** page (kept strictly in the GitHub repository, outside the APK).

> **How to include a visual preview in every future update:**
> 1. Add a new `## [X.Y.Z] - YYYY-MM-DD` section at the top of `CHANGELOG.md`.
> 2. Add a release preview image at `docs/images/updates/vX.Y.Z.png` (or `.jpg`, or update `docs/images/updates/whats-new-latest.jpg`).
> 3. Run the **Release** workflow in GitHub Actions — it automatically pulls that section and embeds the image + app logo on the GitHub Release page as **Dakhale vX.Y.Z** (`dakhale-<versionName>-<versionCode>.apk`).

---

## [1.20.0] / [Latest] — Micro Notes Print Maker, Duplex & Booklets, and In-App UPI Support

![What's New in Dakhale](docs/images/updates/whats-new-latest.jpg)

### What's New
- **Micro Notes Print Maker (N-up PDF Imposition):** Turn any PDF (or multiple combined PDFs, including password-protected ones) into compact printable micro notes with **1 to 36 pages per sheet**, custom rows × columns, 7 built-in presets (Micro notes 8-up, Revision 6-up, Mini 12-up, Handout 2-up, Slides 6-up + notes, Pocket booklet, Exam sheet 16-up), and saved custom presets.
- **Double-Sided (Duplex) & Booklet Layouts:** Exact back-side 180° rotation rules for long-edge and short-edge flipping, mirrored binding/hole-punch margins, **Manual Duplex** 2-part export with reverse-order & face-up feed options, duplex alignment calibration test page & saved printer profiles, plus **saddle-stitch booklets** with fold marks and creep compensation.
- **Smart Margin Crop & Tiny-Print Clarity:** Automatic non-white margin cropping (with optional shared union crop), live legibility gauge (pt estimate with green/yellow/red hints), "Actual size" physical-scale preview, 3D front/back flip preview, Grayscale / B&W / Ink saver modes, contrast boost, and 400–600 DPI unsharp-mask text sharpening—while keeping crisp vector text whenever no raster filter is selected.
- **In-App Buy Me a Coffee (UPI Support):** Optional voluntary support sheet right inside **Settings** with UPI ID copy, QR code, and preset/custom amounts—plus improved personal UPI app compatibility on the official website.
- **Seamless Entry Points & Privacy:** Open Micro Notes directly from the Tools tab, PDF file options sheet, PDF viewer More menu, Home quick tools, or app shortcut. Everything still runs 100% offline on-device with no uploads, no ads, and no existing features removed.

---

## [1.19.0] — Pixel-Art Home Card Moments, Crisp Icon & Dakhale (ದಾಖಲೆ)

![What's New in Dakhale v1.19.0](docs/images/updates/v1.19.0.jpg)

### What's New
- **Refined Dakhale Launcher Icon:** Updated adaptive, monochrome, and legacy icons so the folded-corner **D** emblem stays crisp, centered, and unclipped across circle, squircle, and rounded-square launchers.
- **Pixel-Art Seasonal & Festival Card Effects:** Automatic on-device pixel-art visuals celebrate Indian seasons, national days, and major festivals on the Home card for a few hours each day before returning to the clean glass card.
- **Untouched Google Scan Engine Mode:** When using Google's scanner, captured documents stay exactly as scanned with zero extra cropping, straightening, or enhancement.
- **Double-Tap PDF Smart Zoom:** Double-tap any paragraph or column in a PDF to zoom cleanly into that area anchored under your finger with sharp tile rendering and smooth zoom-out.
- **Seamless Paperly to Dakhale (ದಾಖಲೆ) Rebrand:** Preserves `applicationId`, release signing key, DataStore preferences, widgets, shortcuts, and storage so updates install cleanly over any previous Paperly release.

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
