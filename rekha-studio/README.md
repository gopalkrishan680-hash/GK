# Rekha Studio 1.2.1

`Rekha-Studio-1.2.1.apk` is the app with these additions (the web app lives in `assets/`, the original 1.1 APK in `base/`).

## What's new

### 🖼 AI pictures from your script (Script + voice → video → section 5, near the top)
1. Paste the script, open **5 · AI pictures**, pick **3×2 (6 pictures)** or **3×3 (9 pictures)**, the style, and optionally a main character.
2. Press **✨ Make picture prompts**. You get one prompt per grid sheet (one picture per sentence, or per 2 sentences).
   Each prompt names every panel's position, the style, the character and strict grid rules (equal panels, straight gaps, no text),
   and the right whole-image shape for your video (e.g. 16:9 video → 3×3 = 16:9 image, 3×2 = 21:9 image).
3. **📋 Copy prompt** → paste it into Gemini / ChatGPT / Meta AI / Ideogram / any image tool.
4. Copy the generated image (long-press → Copy image), then press **📥 Paste grid** on the same sheet. You can also use **⬆ Upload grid**, or share the image to Rekha Studio.
5. The cutter finds the gaps or divider lines between the panels by itself and trims white or black borders. If a line is off, drag it.
   Press **✂ Cut and use**. Each picture goes to its own sentence. Tap a thumbnail to replace one picture, or ✕ to remove it.
6. Press **Make the video**. Each picture appears when its sentence is spoken:
   - **On the board**: the hand draws the pictures next to the key words.
   - **Full screen**: each picture fills the frame, fades in on its sentence, and the camera zooms in slowly, so the frame never freezes.

Also: **Copy all** and **Save as text** for the prompts, and **Uploads → ✂ Cut a grid picture** to cut any grid into separate uploads.

### 🧽 Eraser rubbing on/off (off by default)
The hand that rubs old drawings off the board, both between scenes and when a new drawing lands on an old one, is now a switch:
- Script dialog → section **4 · Eraser rubbing** (OFF / ON)
- Editor → **⚙ Video settings → Drawing → Eraser rubbing**

When it is off, old drawings fade away smoothly, and the "Erase the board" scene change becomes a fade.

## Rebuilding
```
APKTOOL=apktool.jar BUILD_TOOLS=<android build-tools dir> KEYSTORE=<keystore> KS_PASS=<password> ./build.sh
```
