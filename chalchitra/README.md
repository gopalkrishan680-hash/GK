# Chalchitra

Android app that makes 2D and 3D videos (MP4 with sound) on the phone, without internet.

- **Script + voiceover**: paste a script, add a recording, and every line gets its scene at the moment it is spoken. Works without AI.
- **Old stories in 3D**: scripts from the Mahabharat, the Ramayan and the Puranas are acted out by Karna, Indra, Krishna, Ram, Sita and 25 others, who walk, talk, give and take.
- **3D films**: a storyboard of shots (`film({...})`) becomes a film with 3D figures, worlds, a measuring ruler, true relative size, music, effects, subtitles and narration.
- **Custom animations**: JavaScript with ready functions, 2D or three.js.
- **AI**: writes and changes both kinds, on the phone (llama.cpp + Qwen3.5, Apache-2.0).
- **Own material**: .glb models, pictures, music, recorded narration.

Internet is used for one thing only: downloading an AI model when the user asks for it. The web part, where scene code runs, is blocked from the network.

## Layout

- `web/src/engine.js` runs scene code in a worker, preview and H.264 + sound export
- `web/src/film.js`, `films.js` storyboard renderer and the ready films
- `web/src/stage.js` figures, planets, worlds, light and bloom
- `web/src/direct.js` script to shots: place, people, mood and object for every line (Hindi, Hinglish, English)
- `web/src/align.js` matches the script with the pauses of the voiceover
- `web/src/myth.js` who is who in the old stories, and what every line of the script makes them do
- `web/src/epic.js`, `web/src/actor.js` 3D people with bones and faces, and the camera that films them
- `web/sculpt/cast.js` their figures and the things they carry
- `web/src/scene.js` the silhouette scenes, in the style of `CHARACTERS.md`
- `web/src/audio.js` music, effects and the final sound mix
- `web/src/ai.js`, `facts.js` prompts, output grammar, checked sizes given to the AI
- `web/src/helpers.js`, `templates.js` functions for scene code, animation templates
- `web/sculpt/` the figures as code; `node sculpt/bake.js [name]` turns them into `static/models`
- `android/` the app: gallery, text-to-speech (`Voice.java`), AI (`Ai.java`, `cpp/ai.cpp`)

## Build

    cd web && npm install && npm run build
    cd ../android && ./fetch-llama.sh && ANDROID_HOME=<sdk> gradle assembleRelease

Needs SDK 35, NDK 28.2.13676358 and CMake 3.31.6. The APK is for arm64 phones with Android 10 or newer.

Tests need Playwright and ffmpeg. The parts can run side by side: `PART=templates`, `editor`, `film`, `films`, `epic`, `script` (needs espeak-ng) or `ai`, then `node test/run.js`.

## Script

    # Title                  shown at the end
    Papa: Where were you?    Papa talks, with a name tag
    [office, night, fear]    not spoken: sets the scene for the next words

SRT files work too; their times are used as they are.

## Scene code

    const title = input('Title', 'Hello');      // becomes a box in the Edit tab
    video({
      duration: 4,
      frame(t) {                                // t = seconds
        background('#102040');
        text(title, W / 2, H / 2, { size: 120, scale: progress(t, 0, 0.6, 'back') });
      }
    });

For 3D use `three: true`, build in `setup()`, move things in `frame(t)`, draw text in `overlay(t)`.
Also available: `world('ocean')`, `model('elephant')`, `say(text, at)`, `sound('boom', at)`, `music('epic')`.

`android/app/debug.keystore` is a public test key. The Play Store needs a private one.
