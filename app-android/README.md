# GK Toon Studio (Android)

App ka interface English mein hai. Ye guide Hinglish mein hai.

Phone par cartoon-organ wali explainer videos banane ki app: alag-alag characters, har character ki apni awaaz, captions aur on-screen text. Video banana poori tarah free hai. Sirf voiceover ke liye Google AI Studio ki free API key chahiye, aur uski bhi zaroorat nahi agar phone ki offline awaaz chal jaaye.

![Characters](docs/characters.png)

![Demo frames](docs/demo_frames.png)

## Workflow (work order)

| Tab | Kya hota hai |
|---|---|
| **1. Script** | ~1,800 ready topics (search, category, "Surprise me") ya apna topic. Duration chuno (30s Short se 10 min tak). Story format chuno (14 formats: Courtroom, Breaking News, Quiz Show, Detective, Day-by-Day...). Har baar naya **twist** aur **humour style** milta hai, taaki video repeat na lage. **Copy prompt** dabao, ya **Share prompt** se seedha Claude/Gemini/ChatGPT app mein bhejo. |
| (bahar) | Prompt ko **Claude / Gemini / ChatGPT** mein paste karo. Wo poora plan JSON mein deta hai (scenes, dialogue, emotions, actions, charts, captions teeno languages mein, YouTube title/tags). |
| **2. Plan** | Jawab paste karo, **Create plan** dabao. App plan check karti hai, galtiyan batati hai, aur script mein naye characters hon to unhe library mein jod deti hai. Kisi bhi line ko tap karke edit kar sakte ho. |
| **3. Characters** | Saare characters zinda preview ke saath. Har ek ki Gemini voice, awaaz ka andaaz, personality aur catchphrase badal sakte ho. **+ New character** se aur jod sakte ho (neeche dekho). Backup/Restore bhi hai. |
| **4. Studio** | **Generate all voices**: har line uske character ki awaaz mein ban jaati hai. Captions aur on-screen text ko on/off karo, aur har ek ki language alag chuno (Hindi / English / Hinglish). Preview dekho, phir **Export video**: MP4 Gallery mein `Movies/GKToonStudio` mein save hota hai. YouTube title/description/tags aur thumbnail prompt bhi copy ho jaate hain. |
| **5. Settings** | API key, TTS model, request gap, 16:9/9:16, 720p/1080p, title card, outro, sound effects, channel watermark, background music. |

## Characters ka design: sabse achha tarika

**Gemini ya ChatGPT ki image se character mat banao.** Image se banaya character har baar thoda badal jaata hai, aur uske haath-pair ya munh alag se hila nahi sakte.

Is app mein har character **vector rig** hai:
- **Body** ek SVG shape hai, jaise dil, liver ya sugar cube.
- **Chehra, aankhein, bhauhein, munh, haath aur pair** app khud draw karti hai.

Isse milta hai:
- 18 emotions, 21 actions aur awaaz ke saath lip-sync.
- Har video mein bilkul ek jaisa look.
- Sab free aur offline.

**Naya character kaise jodein:**
1. Characters tab mein **+ New character** dabao. Idea likho, jaise "Samosa villain".
2. **Copy prompt** (ya **Share prompt to AI app**) dabao aur prompt **Claude** mein paste karo. SVG shapes banane mein Claude sabse achha hai, par Gemini aur ChatGPT bhi chalenge.
3. Jawab mein mila JSON wapas app mein paste karo. Preview check karo, phir **Add to library** dabao.

Ab ye character har aane wali video ke prompt mein apne aap shaamil hoga. Script ko koi naya character chahiye ho to AI usse plan ke `newCharacters` mein bana deta hai, aur app use library mein jod deti hai.

Pehle se 13 original characters hain, plus ek narrator:

| Character | Kaun hai |
|---|---|
| Dimag | brain |
| Dil | heart |
| Liver Bhai | liver |
| Pet | stomach |
| Kidney Didi | kidney |
| Phephde | lungs |
| Daantu | tooth |
| Aantu | intestine |
| Pancreas Sir | pancreas |
| Khoonu | red blood cell |
| Cheeni Seth | sugar villain |
| Germu | germ |
| Boondi | water drop |
| Sutradhar | narrator (sirf awaaz, screen par nahi dikhta) |

## Voiceover (Google AI Studio)

1. https://aistudio.google.com/apikey par free API key banao.
2. Settings mein key daalo aur **Check key** dabao. Isse wo TTS models bhi dikhte hain jo aapki key par chalte hain.
3. Default model **`gemini-3.8-flash-tts`** hai. Sasta option **`gemini-3.8-flash-lite-tts`** hai. Purane 2.5 / 3.1 models band ho chuke hain; phone par save hua purana model apne aap naye model par badal jaata hai. Voices banane se pehle app check karti hai ki model aapki key par available hai; na ho to latest TTS model khud chun leti hai.
4. Gemini 3.8 text ko shabd-ba-shabd padhta hai, isliye character ka style aur tone `speechMetadata.style` field mein bheja jaata hai, text ke andar nahi.
5. Har character ki apni Gemini voice hai (30 voices mein se). Har line ke saath uska tone bhi bheja jaata hai, jaise "angrily, fast".

**Free tier ki limit:** free key par per-minute aur per-day limit hoti hai. Isliye app:
- har request ke beech gap rakhti hai (default 21 sec),
- limit aane par khud ruk kar dobara try karti hai,
- jo awaazein ban chuki hain unhe save rakhti hai.

Agle din dabaoge to wahin se shuru hoga. Kisi ek line ko edit karoge to sirf wahi line dobara banegi.

Billing on karoge to gap 0 kar sakte ho. Gemini ke current limits aur price AI Studio par check karo.

**Backup:** Settings → Voice engine → **Phone TTS** chuno. Ye offline aur unlimited hai, par awaaz thodi robotic hoti hai.

## APK kaise milega

- **GitHub Actions:** har push par `Android APK` workflow APK banata hai. Actions → latest run → Artifacts → `GKToonStudio-apk`.
- **Khud build karo:** Android SDK aur JDK 17+ ke saath ye command chalao:
  ```bash
  cd app-android
  ./gradlew assembleDebug
  ```
  APK yahan milega: `app/build/outputs/apk/debug/app-debug.apk`.

Phone par "Install unknown apps" ki permission deni padegi. Android 8.0 ya usse naya version chahiye.

## Code ka naksha

| File | Kaam |
|---|---|
| `render/CharacterRig.kt` | character drawing: chehra, emotions, haath-pair, accessories |
| `render/FrameRenderer.kt` | poora frame: camera, captions, on-screen text, charts, effects, transitions, title aur outro |
| `render/Backgrounds.kt` | 14 procedural backgrounds |
| `audio/Audio.kt` | WAV, lip-sync envelope, mixer (voice, sound effects, music ducking) |
| `tts/Voices.kt` | Gemini TTS, phone TTS, voice cache |
| `export/VideoExporter.kt` | MP4 export (H.264 + AAC) phone par hi |
| `content/Topics.kt`, `content/Prompts.kt` | topic library, story formats, prompts, plan parser |
| `assets/characters.json` | character bible (built-in characters) |
| `assets/demo_plan.json` | demo plan |

Phone ke bina frames dekhne ke liye ye command chalao:
```bash
./gradlew testDebugUnitTest --tests '*RenderPreviewTest*'
```
Isse `render-out/` mein PNG frames ban jaate hain.

Ye app sirf jaankari wali videos ke liye hai, medical salah ke liye nahi. Prompt AI se bhi kehta hai ki facts sahi rakhe aur medical topics mein disclaimer line daale.
