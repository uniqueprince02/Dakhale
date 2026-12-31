# Changelog — What's New in Dakhale

All notable changes, release previews, and update highlights for **Dakhale** (`ದಾಖಲೆ`, formerly **Paperly**) are documented here.
Every release in this repository embeds the matching changelog section and preview image directly on the **GitHub Release** page (kept strictly in the GitHub repository, outside the APK).

> **How to include a visual preview in every future update:**
> 1. Add a new `## [X.Y.Z] - YYYY-MM-DD` section at the top of `CHANGELOG.md`.
> 2. Add a release preview image at `docs/images/updates/vX.Y.Z.png` (or `.jpg`, or update `docs/images/updates/whats-new-latest.jpg`).
> 3. Run the **Release** workflow in GitHub Actions — it automatically pulls that section and embeds the image + app logo on the GitHub Release page as **Dakhale vX.Y.Z** (`dakhale-<versionName>-<versionCode>.apk`).

---

## [Latest] — PDF Editor Redesign, Save As Fix, Tutorials & Smart Updates

![What's New in Dakhale](docs/images/updates/whats-new-latest.jpg)

### What's New
- **Improved:** **PDF Editor** redesigned with unified Edit & Markup controls, collapsible Color & Style bar, and simpler page management.
- **Fixed:** Deleting, reordering, or rotating PDF pages now switches the **Pages** button to **Save As** and saves only your updated pages with accurate file size.
- **Fixed:** Double-tap to zoom in and out now works reliably across **PDF**, **DOCX**, and **PPT/PPTX** viewers (including Reflow/Landscape and Reader modes).
- **Added:** First-time skippable step-by-step tutorials for every tool and editor, plus a **Reset Feature Guides** option in Settings.
- **Added:** Live New Year countdown on the Home card that automatically celebrates **Happy New Year 2027!** with a remembered dismiss button.
- **Added:** Exit confirmation prompt (**Stay** or **Exit**) when pressing Back on the Home screen.
- **Improved:** Smart notifications for new versions, new features, unfinished tasks, feedback, sharing with friends, and rating on GitHub.
- **Improved:** Cleaner **App Updates** section with collapsible options that turn on automatically on update, plus a simplified **Support & Rate** card.

---

## [2.1.20] — MicroNotes Print Maker, Duplex & UPI Support

### What's New
- **Added:** Simplified **MicroNotes Print Maker** — import PDFs or photos, pick pages from a visual thumbnail grid, pack **1–36 pages per sheet**, and tune scale with the live **Size adjuster** slider.
- **Added:** **Front & back split** printing with exact column-mirrored rows (separate Front & Back PDFs or Combined PDF), **Measuring ruler**, **Guide blocks**, **Smart margin crop**, and pocket saddle-stitch booklets.
- **Added:** Optional **Buy Me a Coffee (UPI)** support sheet in **Settings** with UPI ID copy and QR code.
- **Improved:** **PDF Protect & Unlock** supports full AES-256 passwords (including spaces, accents, Kannada, and emoji) with live match checks and clearer error messages.
- **Improved:** **DOCX to PDF** preserves original fonts, colors, sizes, images, underlines, positions, and exact page counts.
- **Fixed:** Maximum-compatibility export option for older printers, Winter Home card animations, and app startup stability.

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
