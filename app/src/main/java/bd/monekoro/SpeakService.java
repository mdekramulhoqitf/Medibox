package bd.monekoro;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import java.util.Locale;

/** Banglay kotha bole. Bangla voice na thakle alarm er shobdo bajay. */
public final class SpeakService extends Service {
    static final String GOOGLE_TTS = "com.google.android.tts";
    private final Handler h = new Handler(Looper.getMainLooper());
    private final AudioAttributes alarm = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    private TextToSpeech tts;
    private Ringtone ring;
    private String text = "";
    private boolean ready;
    private long began;
    static volatile String state = ""; // Settings er voice porikkhay dekhay

    static boolean bangla(TextToSpeech t) {
        return t.setLanguage(new Locale("bn", "BD")) >= 0 || t.setLanguage(new Locale("bn", "IN")) >= 0;
    }

    /** Phone e namano Bangla voice thakle setai bache. Shudhu "support ache" dekhle hobe na: na namano voice chup thakte pare. */
    static boolean installed(TextToSpeech t) {
        java.util.Set<Voice> all = t.getVoices();
        if (all == null) return bangla(t);
        for (Voice v : all)
            if (v.getLocale().getLanguage().equals(new Locale("bn").getLanguage()) && !v.isNetworkConnectionRequired()
                    && !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) && t.setVoice(v) == TextToSpeech.SUCCESS) return true;
        return false;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        Alarms.notes(this).createNotificationChannel(new NotificationChannel("voice", "ভয়েস চলছে", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "voice").setSmallIcon(R.drawable.note)
                .setContentTitle("মনে করিয়ে দিচ্ছি").setContentIntent(Alarms.open(this)).build();
        if (Build.VERSION.SDK_INT >= 29) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(2, n);

        text = i.getStringExtra("text");
        h.removeCallbacksAndMessages(null);
        // Phone call cholle upor diye kotha bolbe na; notification thakbe.
        if (((AudioManager) getSystemService(AUDIO_SERVICE)).getMode() != AudioManager.MODE_NORMAL) {
            state = "ফোনে এখন কল চলছে, তাই বলিনি।";
            stopSelf();
            return START_NOT_STICKY;
        }
        state = "একটু অপেক্ষা করো…";
        h.postDelayed(this::stopSelf, 120_000);
        h.postDelayed(this::ringInstead, 12_000); // voice shuru hole batil hoy
        if (ready) speak();
        else if (tts == null) tts = new TextToSpeech(this, s -> h.post(() -> init(s)), GOOGLE_TTS);
        return START_NOT_STICKY;
    }

    private void init(int status) {
        if (tts == null) return;
        if (status != TextToSpeech.SUCCESS || !installed(tts) && !bangla(tts)) { ringInstead(); return; }
        ready = true;
        tts.setAudioAttributes(alarm);
        tts.setSpeechRate(0.9f);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String u) {
                began = SystemClock.elapsedRealtime();
                h.post(() -> { state = "এখন বলছি। না শুনলে অ্যালার্ম ভলিউম বাড়াও।"; h.removeCallbacksAndMessages(null); h.postDelayed(SpeakService.this::stopSelf, 120_000);
                    // Voice shuru hoye atke gele (jemon na namano voice, internet nei) chup thakbe na, alarm bajbe.
                    h.postDelayed(SpeakService.this::ringInstead, 8_000 + 200L * text.length()); });
            }
            @Override public void onDone(String u) {
                // Puro kotha ek second er kome shesh mane asole kono shobdo hoyni.
                if (!u.equals("gap") && SystemClock.elapsedRealtime() - began < 700) { h.post(SpeakService.this::ringInstead); return; }
                if (u.equals("last")) h.post(() -> { state = "বলা শেষ। শুনতে না পেলে অ্যালার্ম ভলিউম বাড়াও।"; stopSelf(); });
            }
            @Override public void onError(String u) { h.post(SpeakService.this::ringInstead); }
        });
        h.postDelayed(this::speak, 1500); // notification er shobdo ta age shesh hok
    }

    private void speak() {
        if (tts == null) return;
        tts.stop();
        for (int n = 1; n <= 3; n++) {
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, n == 3 ? "last" : "part");
            if (n < 3) tts.playSilentUtterance(2000, TextToSpeech.QUEUE_ADD, "gap");
        }
    }

    private void ringInstead() {
        if (ring != null) return;
        h.removeCallbacksAndMessages(null);
        if (tts != null) tts.stop();
        state = "বাংলা ভয়েস কাজ করছে না, তাই অ্যালার্ম বাজছে।";
        for (int type : new int[]{RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION}) {
            android.net.Uri u = RingtoneManager.getActualDefaultRingtoneUri(this, type);
            if (u != null && ring == null) ring = RingtoneManager.getRingtone(this, u);
        }
        if (ring == null) state = "ফোনে কোনো অ্যালার্মের সুর ঠিক করা নেই।";
        if (ring != null) { ring.setAudioAttributes(alarm); ring.play(); }
        h.postDelayed(this::stopSelf, 25_000);
    }

    @Override public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        if (tts != null) { tts.stop(); tts.shutdown(); tts = null; }
        if (ring != null) ring.stop();
        super.onDestroy();
    }
}
