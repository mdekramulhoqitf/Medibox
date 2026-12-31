package bd.monekoro;

import android.app.*;
import android.content.*;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.webkit.*;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.time.*;
import java.util.List;
import org.json.*;

public final class MainActivity extends Activity {
    private static final int PHOTO = 2, VOICE = 3;
    private WebView web;
    private TextToSpeech tts;
    private volatile int voice = -1; // -1 dekhche, 0 nei, 1 ache

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WebView.setWebContentsDebuggingEnabled((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0); // test/ui.js er jonno
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(new Bridge(), "App");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override protected void onResume() {
        super.onResume();
        Alarms.fire(this); // phone alarm muche felle app khullei abar set hoy
        if (tts != null) tts.shutdown();
        tts = new TextToSpeech(this, s -> web.post(() -> {
            if (tts == null) return;
            voice = s == TextToSpeech.SUCCESS && SpeakService.installed(tts) ? 1 : 0;
            refresh();
        }), SpeakService.GOOGLE_TTS);
        refresh();
    }

    private void refresh() { web.evaluateJavascript("window.refresh&&refresh()", null); }

    @Override public void onBackPressed() {
        web.evaluateJavascript("window.goBack?goBack():false", v -> { if (!"true".equals(v)) moveTaskToBack(true); });
    }

    @Override protected void onDestroy() {
        if (tts != null) { tts.shutdown(); tts = null; }
        web.destroy();
        super.onDestroy();
    }

    private void ask(Intent i, int code) {
        runOnUiThread(() -> {
            try { startActivityForResult(i, code); }
            catch (ActivityNotFoundException | SecurityException e) { Toast.makeText(this, "এই ফোনে এই সুবিধাটা নেই।", Toast.LENGTH_LONG).show(); }
        });
    }

    @Override protected void onActivityResult(int code, int result, Intent d) {
        super.onActivityResult(code, result, d);
        if (result != RESULT_OK || d == null) return;
        if (code == PHOTO && d.getExtras() != null && d.getExtras().get("data") instanceof Bitmap) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ((Bitmap) d.getExtras().get("data")).compress(Bitmap.CompressFormat.JPEG, 85, out);
            js("gotPhoto", "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP));
        }
        List<String> said = code == VOICE ? d.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
        if (said != null && !said.isEmpty()) js("gotVoice", said.get(0));
    }

    private void js(String fn, String arg) { web.evaluateJavascript(fn + "(" + JSONObject.quote(arg) + ")", null); }

    private void go(Intent i, String fallback) {
        try { startActivity(i); }
        catch (ActivityNotFoundException | SecurityException e) {
            try { startActivity(new Intent(fallback)); } catch (ActivityNotFoundException ignored) { }
        }
    }

    final class Bridge {
        private final Context c = MainActivity.this;

        @JavascriptInterface public String load() throws JSONException {
            LocalDateTime now = LocalDateTime.now();
            JSONObject items = Alarms.map(c, "items"), done = Alarms.map(c, "done"), hist = Alarms.map(c, "hist");
            JSONArray list = new JSONArray(), today = new JSONArray();
            for (Reminder r : Alarms.all(c)) {
                Reminder.Event n = r.next(now, false);
                list.put(items.getJSONObject(r.id).put("next", n == null ? "" : n.at.toString())
                        .put("low", r.low(now) ? r.stockText() : ""));
                for (Reminder.Event e : r.eventsFor(now.toLocalDate())) {
                    boolean d = done.has(e.key());
                    if (e.before || !(d || hist.has(e.key()) || e.at.isAfter(r.created))) continue;
                    today.put(new JSONObject().put("key", e.key()).put("title", r.title).put("med", r.med)
                            .put("time", e.at.toLocalTime().toString()).put("done", d));
                }
            }
            JSONArray log = new JSONArray();
            for (String k : Alarms.keys(hist)) log.put(hist.getJSONObject(k).put("at", k.split("\\|")[1]));
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return new JSONObject().put("name", Alarms.name(c)).put("items", list).put("today", today)
                    .put("hist", log).put("card", Alarms.map(c, "card")).put("vitals", new JSONArray(Alarms.prefs(c).getString("vitals", "[]")))
                    .put("again", Alarms.prefs(c).getBoolean("again", true))
                    .put("notif", Alarms.notes(c).areNotificationsEnabled())
                    .put("battery", pm.isIgnoringBatteryOptimizations(c.getPackageName()))
                    .put("quiet", Alarms.notes(c).getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_NONE)
                    .put("vol", (double) audio().getStreamVolume(AudioManager.STREAM_ALARM) / audio().getStreamMaxVolume(AudioManager.STREAM_ALARM))
                    .put("voice", voice).toString();
        }

        @JavascriptInterface public boolean save(String json) {
            try { Alarms.save(c, json); return true; } catch (JSONException | DateTimeException e) { return false; }
        }
        @JavascriptInterface public void del(String id) { Alarms.delete(c, id); }
        @JavascriptInterface public void done(String key, boolean yes) throws JSONException { Alarms.done(c, key, yes); }
        @JavascriptInterface public void setName(String n) { Alarms.prefs(c).edit().putString("name", n.trim()).commit(); }

        @JavascriptInterface public void setCard(String json) throws JSONException { Alarms.prefs(c).edit().putString("card", new JSONObject(json).toString()).commit(); }
        @JavascriptInterface public void setVitals(String json) throws JSONException { Alarms.prefs(c).edit().putString("vitals", new JSONArray(json).toString()).commit(); }
        @JavascriptInterface public void setAgain(boolean on) { Alarms.prefs(c).edit().putBoolean("again", on).commit(); }
        @JavascriptInterface public void photo() { ask(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), PHOTO); }
        @JavascriptInterface public void voice() {
            ask(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD"), VOICE);
        }
        @JavascriptInterface public void dial(String no) { go(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", no, null)), Intent.ACTION_DIAL); }
        @JavascriptInterface public void share(String text) {
            go(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null), Settings.ACTION_SETTINGS);
        }

        private AudioManager audio() { return (AudioManager) c.getSystemService(Context.AUDIO_SERVICE); }

        @JavascriptInterface public void louder() {
            AudioManager a = audio();
            try { a.setStreamVolume(AudioManager.STREAM_ALARM, (int) Math.ceil(a.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 0.8), AudioManager.FLAG_SHOW_UI); }
            catch (SecurityException e) { go(new Intent(Settings.ACTION_SOUND_SETTINGS), Settings.ACTION_SETTINGS); } // Do Not Disturb badha dile
        }
        @JavascriptInterface public String said() { return SpeakService.state; }

        @JavascriptInterface public void test() {
            SpeakService.state = "";
            String n = Alarms.name(c);
            Alarms.speak(c, (n.isEmpty() ? "" : n + ", ") + "এখন " + Reminder.clock(LocalTime.now()) + " বাজে। আমি এভাবে তোমাকে ওষুধের কথা মনে করিয়ে দেব।");
        }

        @JavascriptInterface public void open(String what) {
            if (what.equals("quiet")) go(new Intent("android.settings.ZEN_MODE_SETTINGS"), Settings.ACTION_SOUND_SETTINGS);
            else if (what.equals("notif"))
                go(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName()), Settings.ACTION_SETTINGS);
            else if (what.equals("battery"))
                go(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + c.getPackageName())), Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            else
                go(new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).setPackage(SpeakService.GOOGLE_TTS), "com.android.settings.TTS_SETTINGS");
        }
    }
}
