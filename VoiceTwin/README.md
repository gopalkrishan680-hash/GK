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
- **Background music** with automatic ducking (music dips while you speak), loop + fades.
- Multiple voice profiles.

- **Sound quality (1.3)**: gentle, harmonics-safe cleaner (hum notched only when detected), *Upgrade my voice*
  re-learns voices made with older versions in one tap, and a clarity exciter restores the top octave the 22 kHz
  model cannot make.
- **1.4**: the Script → Voiceover (text-to-speech) feature was removed; the app focuses on converting your own
  voiceovers. This also made the APK much smaller.

## Install
Download `VoiceTwin-apk` from the latest run of the **VoiceTwin APK** workflow (GitHub → Actions), unzip, and
install `app-arm64-v8a-release.apk` on your phone (allow "Install unknown apps"). Use
`app-armeabi-v7a-release.apk` only for very old 32-bit phones. Android 8.0+.
The AI model is inside the APK; on first use it is copied once to app storage.

## Build yourself
```bash
pip install torch onnx numpy
./model-export/prepare_models.sh     # downloads OpenVoice V2 and exports ONNX into app/src/main/assets/models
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
Your own voice on your own content is fine to monetize. YouTube demonetizes mass-produced / repetitive content, not
AI voices. Use YouTube Studio's "Altered or synthetic content" label when content could mislead viewers about
something real. Never clone someone else's voice without permission.

## Licenses
OpenVoice V2 © MyShell.ai & MIT — MIT. ONNX Runtime — MIT.
Audio you generate is yours; these licenses do not restrict using it in monetized videos.
