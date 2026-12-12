# AI Draw Studio (Android)

Give a script + voiceover → the app makes **AI colour images** for every line →
each image is **drawn without a hand**, in sync with the voiceover: first the outline
is sketched, then colour is painted in. Export as MP4.

## Tabs

📝 Script · 🎙 Voice · 🎨 Style (board + look) · 🖼 Scenes · 🎬 Video · ▶ YouTube Kit

## Pacing

- **One visual per sentence** by default (a new picture every ~3–5 s, like explainer channels).
  Long lines and lists ("cars, construction dust, factories and stubble burning") are split into
  several visuals timed to their words; very short lines join the next one. Style → "Longest time on
  one visual" sets when a line is split.
- Long lines are always **drawn** (Pop / Slide / Fade only for short ones), morphs keep drawing.
- Nothing freezes: the camera slowly pushes in while a line is spoken and the current visual
  "breathes" once it is complete.
- **End card** after the voiceover: the title is written by hand, then a "Like & Subscribe" button
  pops up (text editable, can be turned off).
- **YouTube kit** (like a full upload kit): language Auto / English / Hindi / Hinglish, then
  A · free: copy the request → paste it into ChatGPT / Gemini / Claude → paste the JSON answer back → Apply;
  B · automatic with the AI key; C · quick offline kit + 🌐 Make it English. You get 5 titles, a description
  with chapters, tags, hashtags and 3 thumbnail ideas — make all three pictures, keep the best one.
- **Creator-style thumbnails with your own character**: upload your face/mascot once (or let the AI draw
  one, Gemini can make more poses of the same character). Every thumbnail idea uses one of 6 layouts
  (Hero, Versus, Side text, Screen, Stats, Big word) with a glowing golden title, picture cards, number
  badges and your character with a rim glow — and every video gets a different mix of layouts.
- **Faster export**: frames are drawn on several CPU cores at once (2–3 at a time, by the phone's cores
  and memory), scene images are prepared ahead, and the colour conversion for the encoder runs in
  parallel. Same pixels as before, so the quality does not change; the export screen shows the time left.
- **Channel logo** on the end card: upload your logo once (Video tab → End card → Upload my logo);
  every video then ends with your logo (round or as it is) above the "Like & Subscribe" button
  instead of the title.
- Bolder outlines on board visuals, 1080p by default, higher export bitrate.

## Doodle boards (VideoScribe style)

- Visuals appear **anywhere on the board**, each exactly when its line is spoken — no grid.
- The **number of visuals per board follows the script**: a new paragraph starts a new board,
  long talk starts a new board, otherwise 1…max (set in Style → Board). Per scene you can force
  "Start new board" or "Stay on board".
- **Every board has a different layout** (size, spot, slight tilt, order): 1,00,000+ combinations.
  "🔀 Shuffle layouts" gives a fresh set; previews show the first boards.
- **Background removal (offline, default on):** the plain background of each AI image is removed
  so only the subject sits on the paper, like a doodle; full scenes (sky, room) become neat rounded
  cards instead. Can be turned off per project or per scene. Prompts ask the AI for one isolated
  subject on a white background so the cut-out is clean.
- **Animations** per visual: Draw (sketch → colour), Pop, Slide in, Fade, **Morph** (the previous
  visual turns into the new one — also across boards). Auto mixes them.
- **Camera** glides to each new visual and pulls back to show the whole board at the end.
- Board transitions: Auto mix, Slide, Fade, Zoom, Morph, Cut.
- "One scene per screen" mode keeps the classic full-screen drawing.

## Colour filling (4,000+ styles)

Every scene can be coloured in a different way. 17 families — brush rows, wavy brush, cross-hatch,
loopy scribble, brush dabs, spiral out/in, rings, radial strokes, paint along lines, spot grow,
multi spots, soft wipe, blinds, shape iris, tiles, fade/develop — each with directions or start
points, brush sizes, speeds and a watercolour texture: 4,368 styles in total.
Style → Colour filling: "Different every scene" (default; never the same family twice in a row,
pick which families to use) or "Same style everywhere", with a live preview. Any scene can get its
own style in the Scenes tab (🎲 Another style).

## On-screen text

Key bits of the script appear on screen next to their visual: numbers and amounts ("5 tips",
"₹500", "100%"), quoted words, WORDS IN CAPS, short lines, and sometimes the main key word of a
line (English, Hindi, Hinglish). Amount: only important / normal / lots. Animations: Handwrite
(letters are traced, then filled), Pop up, Typewriter, Pan in, Bounce, Marker highlight, Zoom,
Stamp, Wave — mixed automatically or one for all; 4 fonts, ink colours, scribble underlines.
Every scene's text can be edited, removed or given its own animation. Subtitles can highlight the
spoken word (karaoke).

**Timed to the voice:** each text appears the moment its words are spoken, not at the start of the
scene. The app finds the words in the line and times them with the voiceover's loudness (pauses
inside the line are skipped), and the text's animation lasts about as long as the words take to
say. This needs the offline sync (the voiceover is analysed on *Create scenes*); with SRT or AI
timing it falls back to spreading time over the letters. A typed text that is not in the line
appears just after the scene starts.

**Text language:** Same as script, English, Hindi (Devanagari) or Hinglish (Roman letters). When the
text must change language it is translated by AI (Gemini / OpenAI / Pollinations, whichever key is
set) together with its full narration line and the story as context, so the meaning is right and not
word by word; numbers, ₹ amounts, names and acronyms (AQI) are kept. Every translation can be
corrected by hand in the Scenes tab, and it is saved with the project. The translated text still
appears exactly when its original words are spoken. Texts you type yourself are shown as typed.

## Music & sound effects

- **Background music made by the app** (no samples, no copyright claims): Calm, Curious, Upbeat,
  Inspiring, Suspense — chords, pad, plucks or piano, bass and light drums in a seamless loop.
  Or use **your own music** file (it loops). Listen to a mood before choosing it.
- **Auto-ducking:** the music goes down about 12 dB while the narrator speaks (it starts going down
  a quarter second before each sentence) and comes back up in the pauses; fades in and out.
- **Sound effects** at the moment things happen: pen scribbles while a picture or text is drawn, a
  pop when something pops in, a ding on key numbers, a soft low boom under the hook title, and a
  **whoosh** on board changes — kept low on purpose, with its own volume slider.
- Preview and export use the same mixed soundtrack; it is mixed once and only again after a change.

## Board look & extras

- **Board backgrounds:** White, Paper (warm grain and fibres), Grid notebook, Lined page (with margin),
  Chalkboard (chalk-coloured lines and texts). The texture moves with the camera. Soft vignette.
- **Marker marks on key points:** numbers, amounts, words in caps and your own texts get a hand-drawn
  circle, box or an arrow to their picture, drawn right after the text appears.
- **Hook intro:** the first 2–3 seconds show a big title that punches in while the board zooms out
  (title = YouTube title / video name / first line, or your own).
- **Sharper images:** small pictures (grid panels) are enlarged in steps and sharpened when saved, so
  they stay crisp in 1080p; a button sharpens the images already made.

## YouTube Kit

- AI title ideas, description, tags and hashtags (English / Hindi / Hinglish); simple offline kit without a key.
- Chapters (timestamps) made automatically from the synced scenes.
- Thumbnail maker (1280x720): pick a scene image, big outlined text, colour; save or share.
- Subtitles `.srt` for YouTube Studio.
- **My character + creator thumbnails:** upload your own character once; 6 layouts (hero, before/after, side, screen, stats, big word) change per video.
- **🤖 Make the thumbnail in ChatGPT:** each idea gets a ready image prompt. "Send to ChatGPT" opens the ChatGPT app with the prompt and your character picture attached (the prompt is copied too). ChatGPT draws the thumbnail with the same character; save it and tap "Use ChatGPT's thumbnail" to bring it back (cropped to 1280x720).
- **ChatGPT designs:** 9 thumbnail designs — story collage, case file, warning sign, face-off, giant word, map + title (dark documentary look) and white doodle, split colour, cartoon scene (explainer look). Each idea gets a different one (change it with the chips); the AI also picks the story's concrete elements and your expression.
- **🎨 My channel look:** your own signature that stays the same in every thumbnail — colour, a mark (sticker outline, rim glow, name tag, colour bar, tape, arrows), texture, letters and how your character is drawn (like the picture, photo look, 3D, anime, doodle). 🎲 Surprise me makes a new one.
- **🔄 New texts & prompts:** don't like the ideas? One tap gives 3 fresh ones (other words, another angle, other layouts); 🔄 on one idea changes only that one. Uses the AI when it is reachable, otherwise makes them offline from the script.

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
6. Make the images — **grid mode** is on by default: one image holds 4 (2x2), 6 (3x2) or 9 (3x3)
   scenes, and the app cuts it into scene images automatically (faster, characters stay
   consistent; 3x3 panels have less detail).
   - **🎨 Generate** with an API key (Pollinations, Gemini or OpenAI), or
   - **No key:** tap **Copy prompt** (or **Copy → ChatGPT / Gemini**), make the image in
     that app, long-press it → **Copy**, come back and tap **📋 Paste**.
     You can also **Share** the image from ChatGPT/Gemini/Gallery to **AI Draw Studio**
     and tap **📥 Use shared image**, or pick it from the **🖼 Gallery**.
7. **▶ Preview** — watch the live drawing with your voiceover.
8. **⬇ Export MP4** — saved to `Movies/AIDrawStudio`, with a Share button.

## Features

- Offline voiceover auto-sync (default), plus SRT and Gemini AI Sync.
- 2x2 / 3x2 / 3x3 grid generation with automatic gutter detection and splitting; paste from clipboard,
  share-into-app, gallery, or per-scene images.
- Image AI: Pollinations (free key), Google Gemini, OpenAI or any OpenAI-compatible API.
- Smart prompts: AI writes an English visual prompt for every scene.
- Doodle boards with free placement, background removal, camera moves and Draw/Pop/Slide/Fade/Morph.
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
