# Chalchitra

Android app: JavaScript code se 2D/3D animation video (MP4), poori tarah offline.
App ke paas internet permission hai hi nahi.

- `web/src/engine.js` – scene code ko alag worker mein chalata hai, preview aur H.264 export
- `web/src/helpers.js` – scene code ke ready functions (`text`, `captions`, `character`, `cube`, `ball`...)
- `web/src/templates.js` – 10 shuruaati templates
- `android/` – WebView wala app, video ko `Movies/Chalchitra` mein save karta hai

## Build

    cd web && npm install && npm run build
    cd ../android && ANDROID_HOME=<sdk> gradle assembleRelease

Test (Playwright, ffmpeg chahiye): `PART=templates npm test` aur `PART=editor npm test`

## Scene code

    const title = input('Title', 'Namaste');   // "Badlav" tab mein box ban jata hai
    video({
      duration: 4,
      frame(t) {                                // t = second
        background('#102040');
        text(title, W / 2, H / 2, { size: 120, scale: progress(t, 0, 0.6, 'back') });
      }
    });

3D ke liye `three: true`, `setup()` mein cheezein banayein, `frame(t)` mein hilayein, `overlay(t)` mein upar text.

`android/app/debug.keystore` sirf testing ki key hai (password public hai). Play Store ke liye alag private key banani hogi.
