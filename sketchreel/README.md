# SketchReel (Android app)

Script + voiceover + images daalo, drawing-style video (line-art banti hai, phir rang bharta hai) MP4 mein lo.
Video phone par hi banti hai: koi server, API key ya internet nahi chahiye. Android 10 ya usse naya.

## Kaise use karein
1. **Script:** script paste karein, voiceover file chunein, "Scenes aur prompts banayein" dabayein.
2. **Images:** har scene ka prompt copy karke Gemini / ChatGPT / kisi bhi image AI mein daalein, image save karein,
   phir sari images ek saath scene ke order mein app mein daalein.
   Zyada detail wale prompts ke liye "AI ko bhejein" → AI ka jawab copy → "Jawab paste karein".
3. **Video:** pehle "Jaldi preview", phir "Full HD video banayein". Gallery ke `Movies/SketchReel` mein save hoti hai.

"Movie-style" scene mein photo (slow zoom) ya video clip lagti hai; ek scene mein kai clips bhi laga sakte hain.
Drawing ke liye safed background aur kaali outline wali rangeen image sabse achhi chalti hai.

## Code
- `core/` – script split, prompts, voice pauses par scene cuts, line-art aur reveal order (pure Kotlin, tests ke saath)
- `app/` – Compose UI, audio decode, OpenGL + MediaCodec export

```bash
./gradlew :core:test                      # core tests
./gradlew :app:assembleRelease            # APK: app/build/outputs/apk/release/
./gradlew :app:connectedDebugAndroidTest  # poora export, phone/emulator par
# Images par look dekhne ke liye:
./gradlew :core:test -PframesDir=/path/images -PpreviewOut=/path/out
```

`app/sideload.keystore` sirf seedhe install ke liye hai; Play Store ke liye apni private key banayein.
