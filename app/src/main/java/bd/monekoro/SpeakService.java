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

    static boolean bangla(TextToSpeech t) {
        return t.setLanguage(new Locale("bn", "BD")) >= 0 || t.setLanguage(new Locale("bn", "IN")) >= 0;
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
            stopSelf();
            return START_NOT_STICKY;
        }
        h.postDelayed(this::stopSelf, 120_000);
        h.postDelayed(this::ringInstead, 12_000); // voice shuru hole batil hoy
        if (ready) speak();
        else if (tts == null) tts = new TextToSpeech(this, s -> h.post(() -> init(s)), GOOGLE_TTS);
        return START_NOT_STICKY;
    }

    private void init(int status) {
        if (tts == null) return;
        if (status != TextToSpeech.SUCCESS || !bangla(tts)) { ringInstead(); return; }
        ready = true;
        tts.setAudioAttributes(alarm);
        tts.setSpeechRate(0.9f);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String u) {
                h.post(() -> { h.removeCallbacksAndMessages(null); h.postDelayed(SpeakService.this::stopSelf, 120_000); });
            }
            @Override public void onDone(String u) { if (u.equals("last")) h.post(SpeakService.this::stopSelf); }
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
        ring = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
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
