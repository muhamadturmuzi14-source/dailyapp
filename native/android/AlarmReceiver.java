package com.dailyreminder.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import androidx.core.content.ContextCompat;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Calendar;

public class AlarmReceiver extends BroadcastReceiver {
    static SharedPreferences sp(Context c) { return c.getSharedPreferences("dr", 0); }

    static long next(JSONObject o) {
        long best = Long.MAX_VALUE;
        try {
            JSONArray d = o.getJSONArray("days");
            for (int i = 0; i < d.length(); i++) {
                Calendar k = Calendar.getInstance();
                k.set(Calendar.HOUR_OF_DAY, o.getInt("h"));
                k.set(Calendar.MINUTE, o.getInt("m"));
                k.set(Calendar.SECOND, 0);
                k.set(Calendar.MILLISECOND, 0);
                int diff = (d.getInt(i) + 1 - k.get(Calendar.DAY_OF_WEEK) + 7) % 7;
                k.add(Calendar.DAY_OF_YEAR, diff);
                if (k.getTimeInMillis() <= System.currentTimeMillis() + 1000) k.add(Calendar.DAY_OF_YEAR, 7);
                best = Math.min(best, k.getTimeInMillis());
            }
        } catch (Exception ignored) { }
        return best;
    }

    static void schedule(Context c, int id) {
        try {
            String s = sp(c).getString("a_" + id, null);
            if (s == null) return;
            long best = next(new JSONObject(s));
            if (best == Long.MAX_VALUE) return;
            int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent op = PendingIntent.getBroadcast(c, id, new Intent(c, AlarmReceiver.class).putExtra("id", id), f);
            PendingIntent show = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), f);
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE))
                    .setAlarmClock(new AlarmManager.AlarmClockInfo(best, show), op);
        } catch (Exception e) {
            sp(c).edit().putString("err", "jadwal: " + e).apply();
        }
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) {
            for (String s : sp(c).getString("ids", "").split(",")) {
                if (!s.isEmpty()) schedule(c, Integer.parseInt(s));
            }
            return;
        }
        int id = i.getIntExtra("id", 0);
        schedule(c, id);
        try {
            ContextCompat.startForegroundService(c, new Intent(c, AlarmService.class).putExtra("id", id));
        } catch (Exception e) {
            sp(c).edit().putString("err", "service: " + e).apply();
        }
    }
}
