package app.chalchitra.studio;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Turns narration text into sound files with the phone's own text-to-speech. */
class Voice {
    private final File folder;
    private final Ai.Events events;
    private final TextToSpeech tts;
    private final List<Runnable> queue = new ArrayList<>();
    private int state;      // 0 starting, 1 ready, -1 not available

    Voice(Context context, File folder, Ai.Events events) {
        this.folder = folder;
        this.events = events;
        folder.mkdirs();
        File[] old = folder.listFiles();
        if (old != null) for (File f : old) f.delete();
        tts = new TextToSpeech(context.getApplicationContext(), status -> {
            List<Runnable> todo;
            synchronized (queue) {
                state = status == TextToSpeech.SUCCESS ? 1 : -1;
                todo = new ArrayList<>(queue);
                queue.clear();
            }
            for (Runnable r : todo) r.run();
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { answer(id, null); }
            @Override public void onError(String id) { answer(id, "The phone voice failed"); }
            @Override public void onError(String id, int code) { answer(id, code == TextToSpeech.ERROR_NOT_INSTALLED_YET ? "This voice is not downloaded on the phone yet" : "The phone voice failed (" + code + ")"); }
        });
    }

    private void answer(String id, String error) {
        try {
            events.send("voice", new JSONObject().put("id", id).put("error", error == null ? JSONObject.NULL : error));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Hindi and English voices that work without internet. */
    String list() {
        JSONArray out = new JSONArray();
        synchronized (queue) {
            if (state != 1) return "[]";
        }
        try {
            Set<android.speech.tts.Voice> all = tts.getVoices();
            if (all == null) return "[]";
            int n = 0;
            for (String lang : new String[]{"hi", "en"}) for (android.speech.tts.Voice v : all) {
                Locale l = v.getLocale();
                if (!l.getLanguage().equals(lang) || v.isNetworkConnectionRequired() || v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                out.put(new JSONObject().put("name", v.getName()).put("label", l.getDisplayName(Locale.ENGLISH) + ", voice " + ++n));
            }
        } catch (JSONException | RuntimeException e) {
            return "[]";
        }
        return out.toString();
    }

    void speak(String id, String text, String name, String lang, float rate, float pitch) {
        Runnable job = () -> {
            if (state < 0) {
                answer(id, "This phone has no text-to-speech app");
                return;
            }
            tts.setLanguage(Locale.forLanguageTag(lang));
            boolean chosen = false;
            try {
                if (!name.isEmpty()) for (android.speech.tts.Voice v : tts.getVoices()) if (v.getName().equals(name)) chosen = tts.setVoice(v) == TextToSpeech.SUCCESS;
            } catch (RuntimeException ignored) {
                // some engines fail to list voices; the default one is used
            }
            if (!chosen) {
                int ok = tts.setLanguage(Locale.forLanguageTag(lang));
                if (ok == TextToSpeech.LANG_MISSING_DATA || ok == TextToSpeech.LANG_NOT_SUPPORTED) {
                    answer(id, "The " + Locale.forLanguageTag(lang).getDisplayLanguage(Locale.ENGLISH) + " voice is not installed");
                    return;
                }
            }
            tts.setSpeechRate(rate);
            tts.setPitch(pitch);
            if (tts.synthesizeToFile(text, new Bundle(), new File(folder, id + ".wav"), id) != TextToSpeech.SUCCESS) answer(id, "The phone voice did not accept this text");
        };
        synchronized (queue) {
            if (state == 0) {
                queue.add(job);
                return;
            }
        }
        job.run();
    }

    void close() { tts.shutdown(); }
}
