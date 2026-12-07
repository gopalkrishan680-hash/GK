# AI Draw Studio (Android)

Give a script + voiceover → the app makes **AI colour images** for every line →
each image is **drawn without a hand**, in sync with the voiceover: first the outline
is sketched, then colour is painted in. Export as MP4.

## Tabs

📝 Script · 🎙 Voice · 🎨 Style (board + look) · 🖼 Scenes · 🎬 Video · ▶ YouTube Kit

## Boards

A board holds 1–4 scenes. Each scene is drawn in its own spot exactly when its line is
spoken, earlier scenes stay on the board, then the next board slides (or fades) in.
Images are generated in the shape of the board spots. Default: 4 scenes per board (2x2),
which matches the 2x2 grid image generation.

## YouTube Kit

- AI title ideas, description, tags and hashtags (English / Hindi / Hinglish); simple offline kit without a key.
- Chapters (timestamps) made automatically from the synced scenes.
- Thumbnail maker (1280x720): pick a scene image, big outlined text, colour; save or share.
- Subtitles `.srt` for YouTube Studio.

## How to use

1. Tap **New video**.
2. Paste your **script** (any language) or load a `.txt` file.
3. **Choose voiceover** (mp3 / wav / m4a…).
   **Sync is automatic and offline**: the app listens to the voiceover on the phone
   (no internet, no key), finds the pauses and times every sentence. If the script is
   already written, scenes are created and synced as soon as you pick the voiceover.
   Optional extras: an **SRT** file, or **✨ AI Sync** (Gemini key).
4. Pick a **style**: video size (16:9 / 9:16 Shorts / 1:1), art style, characters
   (kept the same in every image), drawing animation, seconds per image.
5. **🎬 Create scenes**.
6. Make the images — **2x2 grid mode** is on by default: one image holds 4 scenes,
   and the app cuts it into 4 scene images automatically (faster, characters stay consistent).
   - **🎨 Generate** with an API key (Pollinations, Gemini or OpenAI), or
   - **No key:** tap **Copy prompt** (or **Copy → ChatGPT / Gemini**), make the image in
     that app, long-press it → **Copy**, come back and tap **📋 Paste**.
     You can also **Share** the image from ChatGPT/Gemini/Gallery to **AI Draw Studio**
     and tap **📥 Use shared image**, or pick it from the **🖼 Gallery**.
7. **▶ Preview** — watch the live drawing with your voiceover.
8. **⬇ Export MP4** — saved to `Movies/AIDrawStudio`, with a Share button.

## Features

- Offline voiceover auto-sync (default), plus SRT and Gemini AI Sync.
- 2x2 grid generation with automatic gutter detection and splitting; paste from clipboard,
  share-into-app, gallery, or per-scene images.
- Image AI: Pollinations (free key), Google Gemini, OpenAI or any OpenAI-compatible API.
- Smart prompts: AI writes an English visual prompt for every scene.
- Hand-free drawing: line art is extracted from the image (edges + ink lines, thinning,
  stroke tracing) and drawn in a natural order; 4 colour-reveal styles.
- Subtitles, gentle Ken-Burns zoom, 720p / 1080p, 24 / 30 fps.
- Per scene: edit prompt, regenerate, split, delete, nudge start ±0.25 s.

## API keys (all optional)

- **Pollinations:** sign in free at enter.pollinations.ai and create a secret key (`sk_…`).
  Pollinations no longer allows key-less image generation reliably; without a key the old
  free server is tried but often fails.
- **Gemini:** aistudio.google.com → Get API key (best for Smart prompts and AI Sync).
- **OpenAI:** platform.openai.com.

## Get the APK

GitHub → **Actions → Android APK → latest run → Artifacts → AIDrawStudio-apk**.

## Build yourself

```bash
cd android-app
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # tests
```
