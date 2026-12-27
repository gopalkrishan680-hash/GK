package app.chalchitra.studio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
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
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/** Hosts the web UI from the APK's own assets and saves the finished MP4 to the gallery. */
public class MainActivity extends Activity {
    private static final String HOME = "https://" + WebViewAssetLoader.DEFAULT_DOMAIN + "/assets/www/index.html";
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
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
        web.setBackgroundColor(getColor(R.color.bg));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebViewAssetLoader assets = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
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
                Toast.makeText(MainActivity.this, "Memory kam pad gayi, app dobara khul rahi hai", Toast.LENGTH_LONG).show();
                recreate();
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsConfirm(WebView v, String url, String msg, android.webkit.JsResult result) {
                new AlertDialog.Builder(MainActivity.this).setMessage(msg)
                        .setPositiveButton("Haan", (d, w) -> result.confirm())
                        .setNegativeButton("Nahi", (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel()).show();
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        web.loadUrl(HOME);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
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
                return "File nahi ban payi: " + e.getMessage();
            }
        }

        @JavascriptInterface
        public String write(double position, String base64) {
            try {
                file.seek((long) position);
                file.write(Base64.decode(base64, Base64.DEFAULT));
                return "";
            } catch (IOException | RuntimeException e) {
                return "Video likhne mein dikkat, phone ki storage dekhein: " + e.getMessage();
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
                if (uri == null) throw new IOException("gallery ne mana kiya");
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
                return "Gallery mein save nahi hua: " + e.getMessage();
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
                    startActivity(share ? Intent.createChooser(i, "Video share karein") : i);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, "Video kholne wali app nahi mili", Toast.LENGTH_LONG).show();
                }
            });
        }

        @JavascriptInterface
        public void keepAwake(boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }
    }
}
