# GK 3D Studio (Android)

Photos se 3D (parallax) videos banane wali Android app, saath mein ek simple video editor.
Saara kaam phone par hi hota hai: koi server nahi, koi credit nahi, koi watermark nahi.

## Features

**3D Photo → Video**
- Phone par hi AI se depth map banta hai (Depth Anything V2 Small, Apache-2.0). Model pehli baar ~27 MB download hota hai, uske baad offline chalta hai.
- Camera motions: 3D Zoom In, 3D Zoom Out, Dolly, Left-Right, Up-Down, Circle, Orbit, Ken Burns (2D), Static.
- Controls: 3D strength, Focus (kaunsa hissa sthir rahe), Duration, Vignette. Live preview ke saath, aur "Depth map dikhao" option bhi hai.
- "Ye settings sab photos par lagao": ek photo ki setting saari photos par ek saath lag jaati hai.

**Editor**
- Photos aur videos ko jodkar ek video. Clips ko upar/neeche karo, copy ya delete karo.
- Video trim aur mute.
- Fade transition, jiska time aap set kar sakte ho.
- Filters: Brightness, Contrast, Saturation, Black & White.
- Background music ya voiceover. Music video jitna lamba repeat hota hai. Music aur videos ki awaaz ka volume alag-alag set hota hai.
- Text aur titles: jagah, size, rang, kaala box, aur kab dikhe ka time.
- **Script se Captions**: poori script paste karo. Har line ek caption banegi, aur time apne aap baant diya jayega.
- Templates: Shorts Cinematic, Mix Motion, YouTube Smooth, Dramatic, Story/History, Fast Social, Calm Ken Burns.
- Size: 9:16, 16:9, 1:1, 4:5. Quality 720p ya 1080p, 30 ya 60 fps.

**Export**
- Final video: saare clips, music, text, filters aur fade ke saath.
- Batch: har photo ki alag 3D video.
- Video gallery mein `Movies/GK 3D Studio` mein save hoti hai, aur share button bhi milta hai.

## APK kaise milega

Har push par GitHub Actions APK banata hai:
- Repo ke **Releases** mein `apk-latest` → `GK3DStudio.apk` download karo, ya
- **Actions** → latest run → `GK3DStudio-apk` artifact.

Phone par install karte waqt "Unknown apps install" ki permission deni padegi.
Android 10 ya usse naya chahiye. 4 GB+ RAM ho to behtar.

## Code ka dhancha

| File | Kaam |
|---|---|
| `gl/ParallaxRenderer.kt` | OpenGL ES shader: depth layers mein ray-march karke 3D parallax |
| `model/Motion.kt` | Camera motions, templates |
| `depth/DepthEstimator.kt` | ONNX Runtime se on-device depth, model download, fallback |
| `media/ParallaxVideoEncoder.kt` | GPU render → MediaCodec H.264 → MP4 |
| `media/MovieExporter.kt` | Media3 Transformer: clips jodna, trim, music, text, filters, fade |
| `StudioViewModel.kt` | Project state, save/load, import, export |
| `ui/*` | Jetpack Compose screens |

Local build: `cd app && ./gradlew assembleDebug` (JDK 17+, Android SDK 35).

## Abhi kya nahi hai
- Bolne se apne aap captions (speech-to-text). Abhi captions script se bante hain.
- Crossfade (do clips ek saath ghulna). Abhi fade-through-black hai.
- Video speed change aur stickers.
