# VoiceTwin — free & offline AI voice for your voiceovers

Record your voice once, then turn **any voiceover into your own voice** — fully on your Android phone.
No internet permission, no account, no API key, no subscription.

## Features
- **Voice sample**: record in-app (with live level meter and a reading script) or import any audio/video file.
- **Sample quality score** (0-100) with tips: length, background noise, distortion, loudness.
- **Crystal-clear cleaning** (on-device): noise removal learned from your own room noise, 50/60 Hz hum removal,
  rumble filter, silence trimming, pause shortening, loudness normalisation, before/after comparison.
- **Voice styles** generated from your sample: Natural, High Energy, Calm, Deep & Thick, Thin & Bright,
  Higher Pitch, Lower Pitch, Loud & Punchy, Soft & Quiet — plus a **custom mixer** (pitch, thickness, clarity,
  brightness, energy, speed, volume, AI expressiveness).
- **Offline AI voice conversion** (OpenVoice V2, MIT license) — keeps the original timing so it still lines up
  with your video. Long files are processed in chunks with a progress bar. Shows a **voice match %**.
- **A/B compare**, **change style instantly** on finished outputs (no re-conversion), **Library**,
  **Save to Music/VoiceTwin**, **Share**, and "Share audio → VoiceTwin" from other apps.
- **Responsible AI**: consent checkbox before a voice can be created, an inaudible **AI watermark** in every export
  (survives MP3/AAC, resampling, volume changes, trimming) and a built-in **watermark checker**.
- **Script → Voiceover (new in 1.1)**: paste a script (English, Hindi, Hinglish), tap **Auto emotions** and every
  sentence gets an emotion (Excited, Happy, Sad, Angry, Calm, Serious, Suspense, Whisper, Curious, Surprised…).
  Change any line, add `[pause 1.5]`, preview a single line, set emotion strength and speed, then generate the whole
  voiceover **in your voice** — offline (Kokoro-82M actor → pitch matched to you → OpenVoice → per-line emotion colouring).
- **Subtitles (.srt)** with exact sentence timings for every script voiceover.
- **Background music** with automatic ducking (music dips while you speak), loop + fades.
- **Pronunciation fixes** dictionary (e.g. `GK → जी के`), share text from any app straight into the Script tab.
- Multiple voice profiles.

- **1.3 sound quality update**: gentler cleaner (no more notching a male voice's 100–150 Hz fundamental, no
  over-subtraction), so your voice is learned from intact harmonics; *Upgrade my voice* re-learns old voices in one tap.
  No pre-conversion pitch matching (it made voices thick and flat); melody is widened after conversion with
  formant-safe PSOLA; new **Voice pitch** and **Expressiveness** sliders; a clarity/air exciter restores the top
  octave the 22 kHz model cannot make; better Hindi pronunciation (ख़/क़/ग़, one-letter words like "न", "…");
  stronger emotion no longer makes speech drag with long pauses.

## Install
Download `VoiceTwin-apk` from the latest run of the **VoiceTwin APK** workflow (GitHub → Actions), unzip, and
install `app-arm64-v8a-release.apk` on your phone (allow "Install unknown apps"). Use
`app-armeabi-v7a-release.apk` only for very old 32-bit phones. Android 8.0+.
The APK is ~210 MB because both AI models are inside it; on first use they are copied once to app storage
(needs ~250 MB free space).

## Build yourself
```bash
pip install torch onnx numpy patchelf
./model-export/prepare_models.sh     # downloads OpenVoice V2 and exports ONNX into app/src/main/assets/models
./model-export/prepare_tts.sh        # Kokoro TTS model + sherpa-onnx library
./gradlew assembleRelease
```

### Updating the installed app
Android only installs an update that is signed with the **same key** as the installed version. Put that keystore at
`keystore/voicetwin.keystore` (git-ignored) — or, for GitHub Actions, store it base64-encoded in the repository secret
`VT_KEYSTORE_B64` — and bump `versionCode`.

## How it works
| Step | Where | What |
|---|---|---|
| Clean | phone (Kotlin DSP) | high-pass, hum notches, spectral-gating noise reduction, VAD trim, normalise + limiter |
| Learn voice | phone (ONNX Runtime) | OpenVoice reference encoder → 256-number voice fingerprint, averaged over 10 s segments |
| Convert | phone (ONNX Runtime) | OpenVoice tone-colour converter at 22.05 kHz, 20 s chunks split at silences |
| Style | phone (Kotlin DSP) | WSOLA pitch/speed, shelving/peaking EQ, compressor, loudness |
| Export | phone | 44.1 kHz WAV + inaudible spread-spectrum watermark + "AI-generated" WAV comment |

## Limits (be honest with yourself)
- Offline quality is good but below paid cloud services; the timbre becomes yours, accent/delivery come from
  the voiceover. Best results: voiceover by a speaker of similar gender/age, recorded clean without music.
- Speed depends on the phone: roughly 0.5–3× the audio length.

## YouTube
Your own voice on your own script is fine to monetize. YouTube demonetizes mass-produced / repetitive content, not
AI voices. Use YouTube Studio's "Altered or synthetic content" label when content could mislead viewers about
something real. Never clone someone else's voice without permission.

## Licenses
OpenVoice V2 © MyShell.ai & MIT — MIT. Kokoro-82M — Apache-2.0. sherpa-onnx — Apache-2.0. ONNX Runtime — MIT.
espeak-ng (phonemizer inside sherpa-onnx) — GPL-3.0: if you redistribute the app, publish its source under GPL-3.0.
Audio you generate is yours; these licenses do not restrict using it in monetized videos.
