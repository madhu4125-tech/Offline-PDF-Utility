# M-PDF+

100% offline, privacy-first Android PDF utility built with Kotlin, Jetpack Compose, and [PDFBox-Android](https://github.com/TomRoush/PdfBox-Android).

## Features
- **Merge** PDFs and photos (auto-scaled to A4), including direct Share-To from WhatsApp/Files
- **Organize** pages visually — reorder, rotate, and delete pages
- **Split Pages** — extract selected page ranges into a single PDF, or split by page count / custom ranges into a ZIP archive
- **Watermark** — stamp diagonal text watermarks with quick KYC presets
- **Compress** — shrink scanned PDFs locally (Balanced / Smallest)
- **Extract Text** — pull selectable text from PDFs locally, copy, share, or save as `.txt` (scanned image-only PDFs require OCR)
- **Protect** — lock PDFs with **AES-256** encryption or unlock password-protected PDFs

## Privacy & Security
- **Zero network permissions** (`INTERNET` is not requested)
- **Backups disabled** (`allowBackup="false"` + strict `data_extraction_rules.xml`)
- **Isolated temporary scratch storage** wiped immediately after every PDF operation and on startup
- **Password keyboard hardening** (no autocorrect / dictionary suggestions)
- **Strict Share-To validation** (`application/pdf` and `image/*`, `content://` URIs only)

## Release Signing (Optional for CI)
Add these GitHub repository secrets for consistent signed updates in `.github/workflows/build-apk.yml`:
- `RELEASE_KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

If omitted, CI falls back to the Android debug keystore while still building a shrunk, non-debuggable release APK (`isMinifyEnabled = true`, `isShrinkResources = true`).
