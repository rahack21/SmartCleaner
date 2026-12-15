# Smart Cleaner — Android Storage Cleaner

Kotlin + Jetpack Compose (Material 3) app. Ye phone ki storage scan karta hai, junk aur duplicate files dhoondta hai, aur background mein khud se clean karta hai.

## Features

| Feature | Kya karta hai |
|---|---|
| **Smart Scan** | Ek hi scan mein junk, duplicates aur large files dhoondta hai (live progress ke saath) |
| **Junk Cleaner** | Temp files, log files, thumbnails, cache folders, purane APK, empty folders, app cache — category-wise, expand/collapse ke saath |
| **Duplicate Finder** | Size → quick hash → full MD5 se exact duplicates. Sabse purani copy "Original" rehti hai, har file ki kam se kam 1 copy hamesha bachti hai |
| **Large Files** | Badi files ki list, type ke hisab se filter (Videos, Images, Audio, Docs…). Photo/video ke thumbnails dikhte hain |
| **Auto Clean** | WorkManager se Daily / 3 din / Weekly background scan. Ya to notification bhejta hai, ya "safe junk" khud delete karta hai |
| **Phone Boost** | RAM usage dikhata hai, background mein padi apps band karta hai, aur speed tips deta hai |
| **APK check** | Batata hai ki APK pehle se installed hai, damaged hai, ya install nahi hua |
| **Stats** | Ab tak kitni space free hui, last clean kab hua |
| **Dark mode** | System theme ke hisab se apne aap |
| **Privacy** | INTERNET permission hi nahi hai: sab kuch phone par hi hota hai |

## Build kaise karein

1. **Android Studio** (Ladybug ya naya) install karein.
2. `SmartCleaner` folder ko **File → Open** se kholein.
3. Gradle sync hone dein (pehli baar internet chahiye: Gradle 8.11.1, AGP 8.7.3, Kotlin 2.1.0 download honge).
   - Agar "Gradle wrapper missing" aaye to Android Studio ka suggestion accept karein, ya terminal mein `gradle wrapper` chalayein.
4. Phone ko USB debugging ke saath connect karein aur **Run ▶** dabayein.
5. APK chahiye to: **Build → Build App Bundle(s) / APK(s) → Build APK(s)** → `app/build/outputs/apk/debug/app-debug.apk`

Min Android: 8.0 (API 26) · Target: Android 15 (API 35)

## Project structure

```
app/src/main/java/com/smartcleaner/app/
├── CleanerApp.kt          # Application: notification channel, auto-clean schedule, video thumbnails
├── MainActivity.kt        # Navigation + permission gate
├── CleanerViewModel.kt    # Saara state: scan, selection, delete, boost, settings
├── data/
│   ├── Models.kt          # FileItem, JunkCategory, DuplicateGroup, ScanResult…
│   ├── FileScanner.kt     # Storage walk, junk detection, duplicate hashing
│   └── SystemTools.kt     # Deleter, RAM/storage info, permissions, prefs
├── worker/AutoClean.kt    # Background worker + scheduler + notifications
└── ui/
    ├── theme/Theme.kt
    ├── components/Components.kt
    └── screens/           # Home, Junk, Duplicates, Large files, Boost, Settings, Permission
```

## Zaroori baatein (honest limits)

- **Android 11+ par** app "All files access" (MANAGE_EXTERNAL_STORAGE) maangta hai: bina iske cleaner kaam nahi kar sakta. Google Play par ye permission sirf kuch app types ko milti hai, isliye Play Store par daalne ke liye Google ka declaration form bharna padega. Apne phone par install karne mein koi dikkat nahi.
- **Doosri apps ka private cache** (Android/data) Android 6+ mein koi bhi normal app delete nahi kar sakta. Iske liye Boost screen mein "Open storage settings" shortcut diya hai.
- **Phone Boost**: Android sirf background mein soyi apps ko band karne deta hai, aur system unhe zarurat padne par dobara khol bhi deta hai. Asli speed ka fark storage free rakhne (15%+) se aata hai: wahi is app ka main focus hai.
- **Auto delete** sirf safe cheezein hatata hai: temp, logs, thumbnails, empty folders, app cache. Duplicates, large files, APK aur cache folders kabhi bina poochhe delete nahi hote.
