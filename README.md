# Money Tracker

A free, private money tracker for Android. Everything stays on your phone: the app has **no internet access**, no account and no ads.

## Install

1. On your Android phone, open this link: **[Download MoneyTracker.apk](https://github.com/abdulrahmanmoaty-Dev/Money-Tracker/releases/download/latest/MoneyTracker.apk)**
2. Open the downloaded file. If your phone asks, allow installing apps from your browser or Files app.
3. Open **Money Tracker**. A short tutorial and setup start the first time.

To update later, download and open the same link again. Your data stays.

## What it does

- Add spending by voice (English or Arabic) or by typing, also from a home-screen widget.
- Your own accounts (bank, credit card, cash, wallet apps) and categories, with icons and subcategories.
- **Reads your bank SMS** once you teach it: pick one message from your bank, tap the amount, shop and balance, and say what it means. The app reads every later message of that kind. Codes (OTP) are always ignored and never saved.
- A "To check" list for anything the app isn't sure about, and it learns each shop's category.
- Monthly budgets from your payday, with warnings at 80% and 100%, plus charts and insights.
- Every feature can be turned off in Settings › Features.

## For developers

Kotlin + Jetpack Compose, Room database. Every push to `main` runs the tests and publishes the APK to the `latest` release with GitHub Actions. The build fails if the app ever asks for internet permission.
