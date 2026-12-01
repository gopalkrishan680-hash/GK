# Gym sample video (Dekosophy-style, Hindi)

1. `python3 cut_grids.py grid1.png ... grid6.png public/panels`: cuts the 3x2 grids into 36 panels
2. `python3 prep_assets.py`: upscales the panels into `public/hd` and makes the SFX and music in `public/sfx`
3. `npm install && npx remotion render src/index.ts GymVideo out/gym-sample.mp4 --browser-executable=/opt/pw-browsers/chromium_headless_shell-1243/chrome-headless-shell-linux64/chrome-headless-shell`

The timeline (shots, captions and timings) lives in `src/timeline.ts`.
