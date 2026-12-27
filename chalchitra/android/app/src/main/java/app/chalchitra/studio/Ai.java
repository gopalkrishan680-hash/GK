package app.chalchitra.studio;

import android.app.DownloadManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Downloads AI models and runs them on the phone through llama.cpp (cpp/ai.cpp). */
class Ai {
    private static native void init(byte[] libraryFolder);
    private static native byte[] load(byte[] path);
    private static native void unload();
    private static native void stop();
    private static native byte[] generate(byte[] prompt, byte[] grammar, int maxTokens, float temperature, Listener listener);

    interface Listener { void on(int kind, byte[] text); }

    interface Events { void send(String kind, JSONObject data); }

    private static class Model {
        final String id, name, note, url, sha256;
        final long size;

        Model(String id, String name, String note, long size, String sha256) {
            this.id = id;
            this.name = name;
            this.note = note;
            this.size = size;
            this.sha256 = sha256;
            url = "https://huggingface.co/unsloth/" + id + "-GGUF/resolve/main/" + id + "-Q4_K_M.gguf";
        }
    }

    private static final Model[] MODELS = {
            new Model("Qwen3.5-4B", "Qwen3.5 4B", "Recommended. Good stories and Hindi, needs 8 GB RAM", 2740937888L, "00fe7986ff5f6b463e62455821146049db6f9313603938a70800d1fb69ef11a4"),
            new Model("Qwen3.5-9B", "Qwen3.5 9B", "Best quality but slow, needs 16 GB RAM", 5680522464L, "03b74727a860a56338e042c4420bb3f04b2fec5734175f4cb9fa853daf52b7e8"),
            new Model("Qwen3.5-2B", "Qwen3.5 2B", "Fastest, simpler results, needs 6 GB RAM", 1280835840L, "aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223"),
    };

    private final Context app;
    private final Events events;
    private final SharedPreferences prefs;
    private final DownloadManager downloads;
    private final ExecutorService work = Executors.newSingleThreadExecutor(), checks = Executors.newSingleThreadExecutor();
    private volatile boolean started, busy, cancelled;
    private volatile String loaded = "", checking = "";

    Ai(Context context, Events events) {
        app = context.getApplicationContext();
        this.events = events;
        prefs = app.getSharedPreferences("ai", Context.MODE_PRIVATE);
        downloads = (DownloadManager) app.getSystemService(Context.DOWNLOAD_SERVICE);
    }

    private File file(Model m) { return new File(app.getExternalFilesDir("ai"), m.id + ".gguf"); }

    private static Model find(String id) {
        for (Model m : MODELS) if (m.id.equals(id)) return m;
        return null;
    }

    private boolean ready(Model m) { return prefs.getBoolean("ok " + m.id, false) && file(m).length() == m.size; }

    private String current() {
        Model m = find(prefs.getString("use", ""));
        if (m != null && ready(m)) return m.id;
        for (Model x : MODELS) if (ready(x)) return x.id;
        return "";
    }

    String status() {
        try {
            JSONArray list = new JSONArray();
            for (Model m : MODELS) {
                JSONObject o = new JSONObject().put("id", m.id).put("name", m.name).put("note", m.note).put("size", m.size);
                String state = "none", message = prefs.getString("error " + m.id, "");
                long done = 0, job = prefs.getLong("job " + m.id, -1);
                if (ready(m)) state = "ready";
                else if (checking.equals(m.id)) {
                    state = "loading";
                    done = m.size;
                    message = "Checking the file";
                } else if (job >= 0) {
                    try (Cursor c = downloads.query(new DownloadManager.Query().setFilterById(job))) {
                        if (c != null && c.moveToFirst()) {
                            int s = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                            done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                            if (s == DownloadManager.STATUS_SUCCESSFUL) {
                                check(m);
                                state = "loading";
                                message = "Checking the file";
                            } else if (s == DownloadManager.STATUS_FAILED) {
                                int why = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
                                fail(m, why == DownloadManager.ERROR_INSUFFICIENT_SPACE ? "Not enough free storage" : "The download failed (" + why + "). Try again");
                            } else {
                                state = "loading";
                                message = s == DownloadManager.STATUS_PAUSED ? "Waiting for Wi-Fi or a better connection" : "";
                            }
                        } else fail(m, "The download was cancelled");
                    }
                }
                list.put(o.put("state", state).put("done", done).put("message", message));
            }
            String use = current();
            return new JSONObject().put("ready", use.isEmpty() ? JSONObject.NULL : use).put("models", list).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private void fail(Model m, String why) {
        long job = prefs.getLong("job " + m.id, -1);
        if (job >= 0) downloads.remove(job);
        prefs.edit().remove("job " + m.id).putString("error " + m.id, why).apply();
    }

    String download(String id) {
        Model m = find(id);
        if (m == null) return "Unknown model";
        File f = file(m);
        if (f.getParentFile() == null || f.getParentFile().getUsableSpace() < m.size + 500_000_000L) return "Not enough free storage. Free up " + (m.size / 1_000_000_000 + 1) + " GB first.";
        delete(id);
        long job = downloads.enqueue(new DownloadManager.Request(Uri.parse(m.url)).setTitle("Chalchitra AI: " + m.name)
                .setAllowedOverMetered(false).setAllowedOverRoaming(false)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(app, "ai", f.getName()));
        prefs.edit().putLong("job " + m.id, job).remove("error " + m.id).apply();
        return "";
    }

    /** A half or damaged model would crash the engine, so it is accepted only with the right checksum. */
    private void check(Model m) {
        checking = m.id;
        prefs.edit().remove("job " + m.id).apply();
        checks.execute(() -> {
            String error = "The downloaded file is damaged. Download it again";
            try (InputStream in = new FileInputStream(file(m))) {
                MessageDigest d = MessageDigest.getInstance("SHA-256");
                byte[] b = new byte[1 << 20];
                for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
                StringBuilder hex = new StringBuilder();
                for (byte x : d.digest()) hex.append(String.format("%02x", x));
                if (hex.toString().equals(m.sha256)) error = null;
            } catch (IOException | NoSuchAlgorithmException e) {
                error = "The downloaded file could not be read: " + e.getMessage();
            }
            if (error == null) prefs.edit().putBoolean("ok " + m.id, true).putString("use", m.id).remove("error " + m.id).apply();
            else {
                file(m).delete();
                prefs.edit().putString("error " + m.id, error).apply();
            }
            checking = "";
        });
    }

    String use(String id) {
        prefs.edit().putString("use", id).apply();
        return "";
    }

    String delete(String id) {
        Model m = find(id);
        if (m == null) return "";
        if (busy) return "Wait until the AI has finished.";
        long job = prefs.getLong("job " + id, -1);
        if (job >= 0) downloads.remove(job);
        if (loaded.equals(id)) free();
        prefs.edit().remove("job " + id).remove("ok " + id).remove("error " + id).apply();
        file(m).delete();
        return "";
    }

    String ask(int run, String prompt, String grammar, float temperature) {
        Model m = find(current());
        if (m == null) return "Download an AI model first.";
        if (busy) return "The AI is still busy with the last request.";
        busy = true;
        cancelled = false;
        work.execute(() -> {
            String error;
            try {
                if (!started) {
                    System.loadLibrary("chalchitra_ai");
                    init(app.getApplicationInfo().nativeLibraryDir.getBytes(StandardCharsets.UTF_8));
                    started = true;
                }
                error = "";
                if (!loaded.equals(m.id)) {
                    loaded = "";
                    error = text(load(file(m).getPath().getBytes(StandardCharsets.UTF_8)));
                    if (error.isEmpty()) loaded = m.id;
                }
                if (cancelled) error = "stopped";
                if (error.isEmpty()) error = text(generate(prompt.getBytes(StandardCharsets.UTF_8), grammar.getBytes(StandardCharsets.UTF_8), 5000, temperature,
                        (kind, t) -> send(run, kind == 0 ? "read" : "text", text(t))));
            } catch (UnsatisfiedLinkError e) {
                error = "The AI engine does not run on this phone: " + e.getMessage();
            }
            busy = false;
            send(run, error.isEmpty() ? "done" : "error", error);
        });
        return "";
    }

    void cancel() {
        cancelled = true;
        if (started) stop();
    }

    /** Gives the memory back, for example before a video is exported. */
    void free() {
        cancelled = true;
        if (!started) return;
        stop();
        work.execute(() -> {
            unload();
            loaded = "";
        });
    }

    private static String text(byte[] b) { return new String(b, StandardCharsets.UTF_8); }

    private void send(int run, String kind, String text) {
        try {
            events.send("ai", new JSONObject().put("run", run).put("kind", kind).put("text", text));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
