# YT Downloader (Android)

Ek simple Android app: YouTube link paste karo → quality chuno → Download.
Andar [yt-dlp](https://github.com/yt-dlp/yt-dlp) chalta hai (library: `youtubedl-android`) aur FFmpeg audio/video jodta hai.

> ⚠️ Sirf apni khud ki videos, Creative Commons videos, ya jinki permission aapke paas hai, unhi ko download karein.
> YouTube ki Terms of Service official app ke bahar download allow nahi karti, isliye ye app Play Store par nahi jaa sakti — sirf APK se install hoti hai.

## Features
- Link paste box + **Paste** button
- YouTube app se **Share → YT Downloader** karke seedha link aa jaata hai
- Quality: Best MP4 / 720p / 480p / sirf audio (MP3)
- Link paste karte hi video ka naam, length aur **har quality ka andaazan size (MB)** dikhta hai
  (YouTube hamesha exact size nahi batata, isliye ye estimate hai; MP3 ka size length se nikala jaata hai)
- Progress bar + Cancel
- File save hoti hai: `Download/YTDownloader/`
- yt-dlp **apne aap update** hota hai (app khulte hi, din mein ek baar). YouTube download rok de (HTTP 403 jaisi error) to app khud nightly version laakar ek baar dobara try karti hai
- **"yt-dlp update karein"** button bhi hai, haath se update karne ke liye

## APK kaise milega
1. GitHub par repo kholo → **Actions** tab → **Build YT Downloader APK** → latest run.
2. Neeche **Artifacts** mein `yt-downloader-apk` download karo (zip).
3. Zip ke andar:
   - `app-arm64-v8a-release.apk` — lagbhag sabhi naye phones (2017 ke baad) ke liye ✅
   - `app-armeabi-v7a-release.apk` — sirf bahut purane / sasta 32-bit phone ho to
4. Phone par APK kholo → "Install unknown apps" allow karo → Install.

> Note: Har CI build alag debug key se sign hota hai. Naya version install karte waqt
> "App not installed" aaye to pehle purani app uninstall karein.

## Khud build karna
```bash
cd yt-downloader
./gradlew assembleRelease
# APK: app/build/outputs/apk/release/
```
(Android SDK chahiye; `local.properties` mein `sdk.dir=...` ya `ANDROID_HOME` set karein.)

## Code structure
- `App.kt` — app start par yt-dlp + FFmpeg engine background mein taiyaar karta hai
- `MainActivity.kt` — UI, paste/share handling
- `DownloadViewModel.kt` — download chalana, progress, Downloads folder mein save
- `Quality.kt` — har quality ke yt-dlp options
- `SizeEstimator.kt` — har quality ka size estimate (test: `./gradlew testReleaseUnitTest`)
