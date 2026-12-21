# Kasaku

**A local-first Android personal & small-business finance tracker with AI-powered receipt and bank-mutation screenshot scanning.**

---

## Why I Built Kasaku

This project started out of everyday frustrations I couldn't solve cleanly with existing apps:

1. **Most finance apps look dated or lock basic features behind paywalls.**  
   Many expense trackers feel generic, cluttered with ads, or charge monthly subscriptions for simple things. I wanted an app that actually feels fun to open — bold Memphis neo-brutalist visuals, smooth 120Hz motion, and clean Dark & Light modes.
2. **My balance kept dropping, and I kept forgetting what I bought.**  
   Money goes in and out quickly, and by the end of the month it's surprisingly hard to remember where it all went.
3. **Typing every single purchase manually is exhausting.**  
   Honestly, the main reason people stop tracking expenses is pure laziness at checkout. Instead of forcing manual entry, Kasaku lets you simply **snap a receipt photo** or **upload a screenshot of a bank/QRIS mutation** and lets **Gemini AI** (using your own free API key from Google AI Studio) extract items, pick categories, and draft the transaction for you.
4. **Why Open Source?**  
   This app was built with significant help from AI. Because of that, I decided to release it completely **free and open-source under the MIT License** so anyone dealing with the same frustrations can use it, learn from it, or customize it freely.

---

## Key Features

- **100% Local-First & Private**: All data stays on your phone in a local SQLite/Room database. No third-party server reads your finances.
- **Gemini AI Receipt & Screenshot Scanner (BYOK)**:
  - Paste your own free Gemini API key (encrypted in Android Keystore).
  - No API key? Scanning still works **offline** via on-device ML Kit OCR.
- **Optional Auto-Capture Notifications**: Turn bank and e-wallet notifications into reviewable drafts before saving to your ledger.
- **Separate Personal & Business Books**:
  - **Personal Book**: 7-day daily chart, interactive category pie chart with expandable transaction drill-down, and automatic monthly archives on the 1st of every month.
  - **Business Book**: customer orders, paid/unpaid tracking, **COGS (HPP)** calculator, ingredient & packaging stock capacity, and partner capital/profit-split tracking.
- **Search, Date-Range Filter, & Sort**: Filter transactions and orders by keyword, pick any start/end date range, and sort Newest or Oldest first.
- **Undo / Restore Deleted Items**: Soft-deleted materials, recipes, variants, categories, wallets, partners, and books can be restored right from **Settings → Sync & System**.
- **Local JSON Backup & Restore**: Export your entire local database into a single `.json` file and restore it anytime on a new device.
- **Bilingual (English & Indonesian)** + **Dark / Light / Auto Theme** + **Android Home Screen Widgets**.

---

## Quick Start

1. Download the latest `kasaku-oss-release.apk` from the **Releases** page and install it on Android (Android 8.0+ / API 26+).
2. *(Optional, recommended)* Get a **free Gemini API key** from [Google AI Studio](https://aistudio.google.com/apikey).
3. Open **Settings → Gemini AI OCR** → paste your API key → tap **Fetch Models** → pick a Flash model → **Save**.
4. Start tracking via the **`+`** button, **Receipt Photo**, or **Screenshot Mutation**.

---

## Building from Source

### Prerequisites
- JDK 17 or 21
- Android SDK (`compileSdk = 35`, `minSdk = 26`)

### Build Release APK
```bash
./gradlew testOssDebugUnitTest assembleOssRelease
```
The release APK will be generated at:
`app/build/outputs/apk/oss/release/app-oss-release.apk`

---

## Tech Stack

- **Kotlin** & **Jetpack Compose** (Material 3 + custom Memphis design system)
- **Room** (SQLite), **DataStore**, **Android Keystore**
- **Hilt** dependency injection & **Coroutines / Flow**
- **OkHttp** + **Kotlinx Serialization** (Gemini API & GitHub Releases updater)
- **ML Kit Text Recognition** (offline OCR fallback)

---

## License

Released under the [MIT License](LICENSE).
