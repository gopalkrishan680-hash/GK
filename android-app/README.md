# AI Draw Studio (Android)

Script + voiceover do → app har line ke liye **AI colour image** banata hai →
phir wo image **bina haath ke** (no hand) voiceover ke saath-saath draw hoti hai:
pehle pen se outline lines banti hain, phir rang bharta hai. Aakhir mein MP4 export.

## Kaise chalayein (step by step)

1. **Nayi Video** dabao.
2. **Script** paste karo (Hindi / Hinglish / English) ya `.txt` file chuno.
3. **Voiceover chuno** (mp3 / wav / m4a…).
4. **Sync apne aap hota hai (offline, by default)** — app voiceover ko phone par hi sun kar
   (bina internet, bina key) pauses dhoondhta hai aur har sentence ko sahi jagah jod deta hai.
   Script pehle se likhi ho to voiceover chunte hi scenes sync ho kar ban jaate hain.
   Extra options (zaroorat ho to hi):
   - **SRT file** → subtitle file ka exact time.
   - **✨ AI Sync** → Gemini se timing (Gemini key chahiye).
5. **Style** chuno: video size (16:9 / 9:16 Shorts / 1:1), art style, characters ka description
   (har image mein same dikhenge), drawing animation, har image kitne second.
6. **🎬 Scenes banao** → script scenes mein bant jaati hai, har scene ka time voiceover se.
7. (Optional) **✨ Smart Prompts** → AI har scene ke liye achha English image prompt likhta hai
   (Hindi script se bhi badhiya images aati hain). Bina key ke bhi free chalta hai.
8. **🎨 Images banao** → har scene ki colour image.
9. **▶ Preview** → voiceover ke saath live drawing dekho.
10. **⬇ Export MP4** → video `Movies/AIDrawStudio` mein save, seedha Share bhi kar sakte ho.

## Features

- Image AI: **Pollinations (free, bina key)**, **Google Gemini**, **OpenAI / koi bhi OpenAI-compatible API**.
- Hand-free drawing: image se apne-aap line-art nikalta hai (edge + ink detection, thinning,
  stroke tracing) aur lines ko natural order mein (paas-paas wali pehle) draw karta hai.
- 4 rang bharne ke style: Brush, Lines ke saath, Beech se, Fade.
- **Offline auto-sync (default):** voiceover ki loudness se pauses nikal kar Dynamic Programming se
  har sentence ka start time — internet ki zaroorat nahi.
- Drawing ka speed scene ki voiceover lambai ke hisaab se — awaaz aur drawing saath khatam.
- Subtitles (current line), halka Ken-Burns zoom, 720p / 1080p, 24 / 30 fps.
- Har scene: prompt edit, dobara banao, gallery se apni image, scene todo / hatao, time ±0.25s.
- Character consistency: characters ka description + fixed seed har image mein.
- Projects auto-save, duplicate, delete.

## APK kahan milega

GitHub par **Actions → Android APK → latest run → Artifacts → AIDrawStudio-apk**.
Zip kholo, `app-debug.apk` phone par install karo ("Unknown apps" allow karna padega).

## Khud build karna

```bash
cd android-app
./gradlew assembleDebug        # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # tests
```

Android Studio (Ladybug ya naya) mein `android-app` folder kholo, ya JDK 17 + Android SDK 35 chahiye.

## Dhyan dein

- Gemini / OpenAI model naam Settings mein badal sakte ho (naye model aane par).
- Lambi video ka export kuch minute leta hai; export ke time app khula rakho.
- AI Sync ke liye voiceover 18 MB se chhota ho.
