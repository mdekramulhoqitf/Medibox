package bd.monekoro;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.PowerManager;
import android.util.Log;
import java.time.*;
import java.util.*;
import org.json.*;

/** Data rakha, porer alarm set kora, ar somoy hole notification + voice chalu kora. */
final class Alarms {
    static final String CHANNEL = "reminders";
    static final long DAY = 86_400_000L, GAP = 600_000L;
    static final int KEEP_DAYS = 35, TRIES = 3;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("data", Context.MODE_PRIVATE); }
    static String name(Context c) { return prefs(c).getString("name", ""); }
    static NotificationManager notes(Context c) { return (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE); }
    static long millis(LocalDateTime t) { return t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }
    static LocalDateTime local(long ms) { return LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault()); }

    static JSONObject map(Context c, String key) {
        try { return new JSONObject(prefs(c).getString(key, "{}")); } catch (JSONException e) { return new JSONObject(); }
    }

    static void put(JSONObject o, String k, Object v) {
        try { o.put(k, v); } catch (JSONException e) { throw new IllegalStateException(e); }
    }

    static List<String> keys(JSONObject o) {
        List<String> out = new ArrayList<>();
        for (Iterator<String> i = o.keys(); i.hasNext(); ) out.add(i.next());
        return out;
    }

    static Reminder parse(JSONObject o) throws JSONException {
        Reminder r = new Reminder();
        r.id = o.getString("id");
        r.title = o.getString("title");
        r.repeat = o.getString("repeat");
        r.med = o.getBoolean("med");
        r.before = o.getBoolean("before");
        r.every = Math.max(1, o.getInt("every"));
        r.start = LocalDate.parse(o.getString("start"));
        r.created = local(o.getLong("created"));
        if (!o.optString("until").isEmpty()) r.until = LocalDate.parse(o.getString("until"));
        r.food = o.optString("food");
        r.photo = o.optString("photo");
        r.stock = o.optDouble("stock", -1);
        r.dose = o.optDouble("dose", 1);
        JSONArray t = o.getJSONArray("times"), d = o.getJSONArray("days");
        for (int i = 0; i < t.length(); i++) r.times.add(LocalTime.parse(t.getString(i)));
        for (int i = 0; i < d.length(); i++) r.days.add(d.getInt(i));
        return r;
    }

    static List<Reminder> all(Context c) {
        List<Reminder> out = new ArrayList<>();
        JSONObject items = map(c, "items");
        for (String k : keys(items)) {
            try { out.add(parse(items.getJSONObject(k))); }
            catch (JSONException | DateTimeException e) { Log.e("monekoro", "reminder pora gelo na", e); }
        }
        return out;
    }

    static synchronized void save(Context c, String json) throws JSONException {
        JSONObject o = new JSONObject(json).put("created", System.currentTimeMillis());
        Reminder r = parse(o); // bhul data hole ekhanei atkabe
        forget(c, r.id, r);
        prefs(c).edit().putString("items", map(c, "items").put(o.getString("id"), o).toString()).commit();
        schedule(c);
    }

    /** Reminder muchle ba somoy bodlale purono somoyer snooze ar notification jeno theke na jay. */
    private static void forget(Context c, String id, Reminder now) {
        JSONObject snooze = map(c, "snooze");
        for (android.service.notification.StatusBarNotification n : notes(c).getActiveNotifications())
            if (n.getTag() != null && n.getTag().startsWith(id + "|") && !has(now, n.getTag())) notes(c).cancel(n.getTag(), 1);
        for (String k : keys(snooze)) if (k.startsWith(id + "|") && !has(now, k)) snooze.remove(k);
        prefs(c).edit().putString("snooze", snooze.toString()).commit();
    }

    private static boolean has(Reminder r, String key) {
        if (r != null) for (Reminder.Event e : r.eventsFor(LocalDateTime.parse(key.split("\\|")[1]).toLocalDate())) if (e.key().equals(key)) return true;
        return false;
    }

    static synchronized void delete(Context c, String id) {
        forget(c, id, null);
        JSONObject items = map(c, "items");
        items.remove(id);
        prefs(c).edit().putString("items", items.toString()).commit();
        schedule(c);
    }

    static synchronized void done(Context c, String key, boolean yes) throws JSONException {
        JSONObject done = map(c, "done"), snooze = map(c, "snooze");
        long now = System.currentTimeMillis();
        for (String k : keys(done)) if (done.getLong(k) < now - 3 * 86_400_000L) done.remove(k);
        if (yes != done.has(key) && !key.endsWith("|b")) count(c, key, yes);
        if (yes) done.put(key, now); else done.remove(key);
        snooze.remove(key);
        prefs(c).edit().putString("done", done.toString()).putString("snooze", snooze.toString()).commit();
        if (yes) notes(c).cancel(key, 1);
        schedule(c);
    }

    /** Report er hishab lekhe ar stock komay; tick tule nile thik totota ferot dey. */
    private static void count(Context c, String key, boolean yes) throws JSONException {
        JSONObject hist = map(c, "hist"), items = map(c, "items");
        String[] p = key.split("\\|");
        JSONObject item = items.optJSONObject(p[0]), h = hist.optJSONObject(key);
        if (h == null) {
            if (item == null) return;
            h = new JSONObject().put("t", item.getString("title")).put("m", item.getBoolean("med"));
        }
        double stock = item == null ? -1 : item.optDouble("stock", -1);
        if (stock >= 0) {
            double used = yes ? Math.min(stock, item.optDouble("dose", 1)) : 0;
            item.put("stock", stock + h.optDouble("u", 0) - used);
            h.put("u", used);
        }
        hist.put(key, h.put("d", yes));
        if (!yes && LocalDateTime.parse(p[1]).isAfter(LocalDateTime.now())) hist.remove(key);
        prefs(c).edit().putString("hist", hist.toString()).putString("items", items.toString()).commit();
    }

    static synchronized void snooze(Context c, String key) throws JSONException {
        JSONObject s = map(c, "snooze").put(key, System.currentTimeMillis() + GAP), tries = map(c, "tries");
        tries.remove(key);
        prefs(c).edit().putString("tries", tries.toString()).putString("snooze", s.toString()).commit();
        notes(c).cancel(key, 1);
        schedule(c);
    }

    static PendingIntent open(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent broadcast(Context c, String action, String key) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(action).setData(Uri.fromParts("mone", key, null));
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Shudhu sobcheye kacher alarm ta set thake; bajle porer ta set hoy. */
    static synchronized void schedule(Context c) {
        LocalDateTime now = LocalDateTime.now();
        long at = Long.MAX_VALUE;
        for (Reminder r : all(c)) {
            Reminder.Event e = r.next(now, true);
            if (e != null) at = Math.min(at, millis(e.fireAt()));
        }
        JSONObject s = map(c, "snooze");
        for (String k : keys(s)) at = Math.min(at, s.optLong(k, Long.MAX_VALUE));
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pi = broadcast(c, "ring", "next");
        am.cancel(pi);
        if (at != Long.MAX_VALUE) am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, open(c)), pi);
    }

    /** Ja ja somoy hoyeche (phone bondho thakar somoy miss howa soho) shob janabe. */
    static synchronized void fire(Context c) {
        long nowMs = System.currentTimeMillis();
        long last = Math.min(prefs(c).getLong("last", 0), nowMs);
        LocalDateTime now = local(nowMs), from = local(Math.max(last, nowMs - 12 * 3_600_000L));
        JSONObject snooze = map(c, "snooze"), done = map(c, "done"), hist = map(c, "hist"), tries = map(c, "tries");
        LocalDateTime keep = now.minusDays(KEEP_DAYS), since = local(Math.max(last, nowMs - KEEP_DAYS * DAY));
        boolean again = prefs(c).getBoolean("again", true);
        String name = name(c);
        StringBuilder speech = new StringBuilder();
        for (Reminder r : all(c)) {
            for (Reminder.Event e : r.due(since, now)) {
                if (!e.before && !hist.has(e.key())) {
                    JSONObject h = new JSONObject();
                    put(h, "t", r.title); put(h, "m", r.med); put(h, "d", done.has(e.key()));
                    put(hist, e.key(), h);
                }
                if (!e.fireAt().isAfter(from) || done.has(e.key()) || (e.before && !e.at.isAfter(now))) continue;
                String text = Reminder.say(e, name, now, false) + (!e.before && r.low(now) ? " " + r.stockText() : "");
                if (again && !e.before) { put(snooze, e.key(), nowMs + GAP); put(tries, e.key(), 1); }
                show(c, e, text);
                speech.append(text).append(' ');
            }
            for (String k : keys(snooze)) {
                String[] p = k.split("\\|");
                if (!p[0].equals(r.id) || snooze.optLong(k) > nowMs) continue;
                Reminder.Event e = new Reminder.Event(r, LocalDateTime.parse(p[1]), false);
                String text = Reminder.say(e, name, now, true);
                int n = tries.optInt(k);
                if (again && n < TRIES) { put(snooze, k, nowMs + GAP); put(tries, k, n + 1); }
                show(c, e, text);
                speech.append(text).append(' ');
            }
        }
        for (String k : keys(snooze)) if (snooze.optLong(k) <= nowMs) snooze.remove(k);
        for (String k : keys(tries)) if (!snooze.has(k)) tries.remove(k);
        for (String k : keys(hist)) if (LocalDateTime.parse(k.split("\\|")[1]).isBefore(keep)) hist.remove(k);
        prefs(c).edit().putLong("last", nowMs).putString("snooze", snooze.toString())
                .putString("tries", tries.toString()).putString("hist", hist.toString()).commit();
        schedule(c);
        if (speech.length() > 0) speak(c, speech.toString());
    }

    static void speak(Context c, String text) {
        // Screen off thakle service chalu howar age phone jeno ghumiye na jay; nije nijei release hoy.
        ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "monekoro:speak").acquire(130_000L);
        try { c.startForegroundService(new Intent(c, SpeakService.class).putExtra("text", text)); }
        catch (IllegalStateException e) { Log.e("monekoro", "voice chalu holo na, notification ache", e); }
    }

    static void show(Context c, Reminder.Event e, String text) {
        NotificationChannel ch = new NotificationChannel(CHANNEL, "ওষুধ ও কাজের রিমাইন্ডার", NotificationManager.IMPORTANCE_HIGH);
        ch.enableVibration(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        notes(c).createNotificationChannel(ch);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.note).setColor(0xFF47730D)
                .setContentTitle(e.r.title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(open(c)).setAutoCancel(e.before).setOngoing(!e.before);
        if (!e.r.photo.isEmpty()) {
            byte[] jpg = android.util.Base64.decode(e.r.photo.substring(e.r.photo.indexOf(',') + 1), 0);
            b.setLargeIcon(android.graphics.BitmapFactory.decodeByteArray(jpg, 0, jpg.length));
        }
        if (e.before) b.addAction(0, "ঠিক আছে", broadcast(c, "done", e.key()));
        else b.addAction(0, e.r.med ? "খেয়েছি" : "করেছি", broadcast(c, "done", e.key()))
              .addAction(0, "১০ মিনিট পরে", broadcast(c, "snooze", e.key()));
        notes(c).notify(e.key(), 1, b.build());
    }
}
