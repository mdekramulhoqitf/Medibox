package bd.monekoro;

import android.content.*;
import android.util.Log;
import org.json.JSONException;

public final class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = String.valueOf(i.getAction());
        try {
            if (a.equals("done") || a.equals("snooze")) {
                c.stopService(new Intent(c, SpeakService.class));
                String key = i.getData().getSchemeSpecificPart();
                if (a.equals("done")) Alarms.done(c, key, true); else Alarms.snooze(c, key);
            } else Alarms.fire(c);
        } catch (JSONException e) { Log.e("monekoro", a, e); }
    }
}
