package app.chalchitra.studio;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/** Hosts the web UI from the APK's own assets and saves the finished MP4 to the gallery. */
public class MainActivity extends Activity {
    private static final String HOME = "https://" + WebViewAssetLoader.DEFAULT_DOMAIN + "/assets/www/index.html";
    private static final int PICK = 1, MIC = 2;
    private WebView web;
    private Ai ai;
    private Voice voice;
    private ValueCallback<Uri[]> picking;
    private PermissionRequest micRequest;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        File spoken = new File(getCacheDir(), "voice");
        ai = new Ai(this, this::send);
        voice = new Voice(this, spoken, this::send);
        FrameLayout root = new FrameLayout(this);
        web = new WebView(this);
        root.addView(web);
        setContentView(root);
        // Android 15 draws apps under the system bars; keep clear of them and of the keyboard.
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            }
            return v.onApplyWindowInsets(in);
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setBlockNetworkLoads(true);       // scene code can never reach the internet
        web.setBackgroundColor(getColor(R.color.bg));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebViewAssetLoader assets = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .addPathHandler("/voice/", new WebViewAssetLoader.InternalStoragePathHandler(this, spoken)).build();
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return assets.shouldInterceptRequest(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !HOME.equals(r.getUrl().toString());
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                // Usually out of memory. Projects are already saved, so start the screen again.
                Toast.makeText(MainActivity.this, "Memory ran out. The app is opening again", Toast.LENGTH_LONG).show();
                ai.free();
                recreate();
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsConfirm(WebView v, String url, String msg, android.webkit.JsResult result) {
                new AlertDialog.Builder(MainActivity.this).setMessage(msg)
                        .setPositiveButton("Yes", (d, w) -> result.confirm())
                        .setNegativeButton("No", (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel()).show();
                return true;
            }

            @Override
            public boolean onJsAlert(WebView v, String url, String msg, android.webkit.JsResult result) {
                new AlertDialog.Builder(MainActivity.this).setMessage(msg).setPositiveButton("OK", null).setOnDismissListener(d -> result.confirm()).show();
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (picking != null) picking.onReceiveValue(null);
                picking = callback;
                String[] types = params.getAcceptTypes();
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(types.length == 1 && types[0].contains("/") ? types[0] : "*/*")
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                try {
                    startActivityForResult(i, PICK);
                } catch (ActivityNotFoundException e) {
                    picking = null;
                    Toast.makeText(MainActivity.this, "No file app was found", Toast.LENGTH_LONG).show();
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                String[] all = request.getResources();
                if (all.length != 1 || !all[0].equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) request.deny();
                else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) request.grant(all);
                else {
                    micRequest = request;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC);
                }
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        web.loadUrl(HOME);
    }

    /** Hands an event to window.onNative in app.js. */
    private void send(String kind, JSONObject data) {
        runOnUiThread(() -> {
            if (!isDestroyed()) web.evaluateJavascript("onNative(" + JSONObject.quote(kind) + "," + data + ")", null);
        });
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || picking == null) return;
        Uri[] uris = null;
        if (result == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                uris = new Uri[data.getClipData().getItemCount()];
                for (int i = 0; i < uris.length; i++) uris[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data.getData() != null) uris = new Uri[]{data.getData()};
        }
        picking.onReceiveValue(uris);
        picking = null;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        if (code != MIC || micRequest == null) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) micRequest.grant(micRequest.getResources());
        else micRequest.deny();
        micRequest = null;
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        voice.close();
        ai.free();
        web.destroy();
        super.onDestroy();
    }

    /** Called from app.js. File methods return "" on success or an error text to show. */
    private class Bridge {
        private final File temp = new File(getCacheDir(), "export.mp4");
        private RandomAccessFile file;
        private Uri saved;

        @JavascriptInterface
        public String begin() {
            abort();
            try {
                file = new RandomAccessFile(temp, "rw");
                return "";
            } catch (IOException e) {
                return "The file could not be created: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public String write(double position, String base64) {
            try {
                file.seek((long) position);
                file.write(Base64.decode(base64, Base64.DEFAULT));
                return "";
            } catch (IOException | RuntimeException e) {
                return "The video could not be written, check the free storage: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public String finish(String name) {
            ContentResolver cr = getContentResolver();
            Uri uri = null;
            try {
                file.close();
                file = null;
                ContentValues v = new ContentValues();
                String safe = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").trim();
                v.put(MediaStore.Video.Media.DISPLAY_NAME, (safe.isEmpty() ? "Video" : safe) + ".mp4");
                v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
                v.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Chalchitra");
                v.put(MediaStore.Video.Media.IS_PENDING, 1);
                uri = cr.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                if (uri == null) throw new IOException("the gallery refused it");
                try (InputStream in = new FileInputStream(temp); OutputStream out = cr.openOutputStream(uri)) {
                    byte[] b = new byte[1 << 16];
                    for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                }
                v.clear();
                v.put(MediaStore.Video.Media.IS_PENDING, 0);
                cr.update(uri, v, null, null);
                saved = uri;
                return "";
            } catch (IOException | RuntimeException e) {
                if (uri != null) cr.delete(uri, null, null);
                return "Not saved to the gallery: " + e.getMessage();
            } finally {
                temp.delete();
            }
        }

        @JavascriptInterface
        public void abort() {
            try {
                if (file != null) file.close();
            } catch (IOException ignored) {
                // the temp file is deleted next anyway
            }
            file = null;
            temp.delete();
        }

        @JavascriptInterface
        public void open(boolean share) {
            if (saved == null) return;
            Intent i = share
                    ? new Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, saved)
                    : new Intent(Intent.ACTION_VIEW).setDataAndType(saved, "video/mp4");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            runOnUiThread(() -> {
                try {
                    startActivity(share ? Intent.createChooser(i, "Share video") : i);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, "No app was found for this video", Toast.LENGTH_LONG).show();
                }
            });
        }

        /** Saves a PNG to Pictures/Chalchitra. */
        @JavascriptInterface
        public String picture(String base64, String name) {
            ContentResolver cr = getContentResolver();
            Uri uri = null;
            try {
                ContentValues v = new ContentValues();
                String safe = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").trim();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, (safe.isEmpty() ? "Picture" : safe) + ".png");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Chalchitra");
                uri = cr.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
                if (uri == null) throw new IOException("the gallery refused it");
                try (OutputStream out = cr.openOutputStream(uri)) {
                    out.write(Base64.decode(base64, Base64.DEFAULT));
                }
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Picture saved in Pictures/Chalchitra", Toast.LENGTH_LONG).show());
                return "";
            } catch (IOException | RuntimeException e) {
                if (uri != null) cr.delete(uri, null, null);
                return "The picture was not saved: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public String voices() { return voice.list(); }

        @JavascriptInterface
        public void speak(String id, String text, String name, String lang, float rate, float pitch) {
            if (id.matches("[a-z0-9]+")) voice.speak(id, text, name, lang, rate, pitch);
        }

        @JavascriptInterface
        public String aiStatus() { return ai.status(); }

        @JavascriptInterface
        public String aiDownload(String id) { return ai.download(id); }

        @JavascriptInterface
        public String aiUse(String id) { return ai.use(id); }

        @JavascriptInterface
        public String aiDelete(String id) { return ai.delete(id); }

        @JavascriptInterface
        public String aiAsk(int run, String prompt, String grammar, float temperature) { return ai.ask(run, prompt, grammar, temperature); }

        @JavascriptInterface
        public void aiStop() { ai.cancel(); }

        @JavascriptInterface
        public void aiFree() { ai.free(); }

        @JavascriptInterface
        public void keepAwake(boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }
    }
}
