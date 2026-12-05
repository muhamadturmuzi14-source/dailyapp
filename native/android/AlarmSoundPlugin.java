package com.dailyreminder.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import org.json.JSONObject;
import com.getcapacitor.JSArray;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Base64;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.OutputStream;

@CapacitorPlugin(name = "AlarmSound")
public class AlarmSoundPlugin extends Plugin {

    private AudioAttributes attrs() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
    }

    private NotificationManager nm() {
        return (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
    }

    @PluginMethod
    public void ensureDefault(PluginCall call) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel c = new NotificationChannel("dr_default", "Alarm DailyReminder", NotificationManager.IMPORTANCE_HIGH);
                c.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attrs());
                c.enableVibration(true);
                nm().createNotificationChannel(c);
            }
            call.resolve();
        } catch (Exception e) {
            call.reject(String.valueOf(e.getMessage()));
        }
    }

    @PluginMethod
    public void register(PluginCall call) {
        String ch = call.getString("channelId");
        String data = call.getString("data");
        if (ch == null || data == null) {
            call.reject("Data audio kosong");
            return;
        }
        String label = call.getString("label", "Alarm");
        String fileName = call.getString("fileName", "alarm.mp3");
        String mime = call.getString("mime", "audio/mpeg");
        try {
            Context ctx = getContext();
            ContentResolver r = ctx.getContentResolver();
            java.io.File af = new java.io.File(ctx.getFilesDir(), "au_" + call.getString("alarmId", "0"));
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(af)) { fo.write(Base64.decode(data, Base64.DEFAULT)); }
            deleteOld(call.getString("oldChannelId", ""), call.getString("oldUri", ""));
            Uri sound = null;
            if (Build.VERSION.SDK_INT >= 29) {
                byte[] bytes = Base64.decode(data, Base64.DEFAULT);
                ContentValues v = new ContentValues();
                v.put(MediaStore.Audio.Media.DISPLAY_NAME, ch + "_" + fileName);
                v.put(MediaStore.Audio.Media.MIME_TYPE, mime);
                v.put(MediaStore.Audio.Media.RELATIVE_PATH, "Notifications/DailyReminder");
                v.put(MediaStore.Audio.Media.IS_NOTIFICATION, 1);
                sound = r.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
                if (sound != null) {
                    try (OutputStream os = r.openOutputStream(sound)) {
                        os.write(bytes);
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel c = new NotificationChannel(ch, label, NotificationManager.IMPORTANCE_HIGH);
                if (sound != null) c.setSound(sound, attrs());
                else c.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attrs());
                c.enableVibration(true);
                nm().createNotificationChannel(c);
            }
            JSObject res = new JSObject();
            res.put("uri", sound == null ? "" : sound.toString());
            call.resolve(res);
        } catch (Exception e) {
            call.reject(String.valueOf(e.getMessage()));
        }
    }

    @PluginMethod
    public void remove(PluginCall call) {
        deleteOld(call.getString("channelId", ""), call.getString("uri", ""));
        call.resolve();
    }

    private void deleteOld(String channelId, String uri) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && channelId != null && !channelId.isEmpty()) {
                nm().deleteNotificationChannel(channelId);
            }
        } catch (Exception ignored) { }
        try {
            if (uri != null && !uri.isEmpty()) {
                getContext().getContentResolver().delete(Uri.parse(uri), null, null);
            }
        } catch (Exception ignored) { }
    }

    @PluginMethod
    public void scheduleAll(PluginCall call) {
        try {
            Context c = getContext();
            SharedPreferences sp = AlarmReceiver.sp(c);
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            for (String s : sp.getString("ids", "").split(",")) {
                if (s.isEmpty()) continue;
                int id = Integer.parseInt(s);
                am.cancel(PendingIntent.getBroadcast(c, id, new Intent(c, AlarmReceiver.class), fl));
            }
            JSArray items = call.getArray("items");
            SharedPreferences.Editor e = sp.edit();
            StringBuilder ids = new StringBuilder();
            for (int i = 0; i < items.length(); i++) {
                JSONObject o = items.getJSONObject(i);
                int id = o.getInt("id");
                String img = o.optString("img", "");
                java.io.File f = new java.io.File(c.getFilesDir(), "im_" + id);
                if (img.isEmpty()) f.delete();
                else try (java.io.FileOutputStream fo = new java.io.FileOutputStream(f)) { fo.write(Base64.decode(img, Base64.DEFAULT)); }
                o.remove("img");
                if (!o.optBoolean("vi")) new java.io.File(c.getFilesDir(), "vi_" + id).delete();
                e.putString("a_" + id, o.toString());
                ids.append(id).append(",");
            }
            e.putString("ids", ids.toString()).commit();
            for (String s : ids.toString().split(",")) if (!s.isEmpty()) AlarmReceiver.schedule(c, Integer.parseInt(s));
            call.resolve();
        } catch (Exception ex) {
            call.reject(String.valueOf(ex.getMessage()));
        }
    }

    @PluginMethod
    public void stopAlarm(PluginCall call) {
        getContext().startService(new Intent(getContext(), AlarmService.class).setAction("STOP"));
        call.resolve();
    }

    @PluginMethod
    public void lastFired(PluginCall call) {
        SharedPreferences sp = AlarmReceiver.sp(getContext());
        JSObject r = new JSObject();
        r.put("aid", sp.getInt("last", 0));
        r.put("age", System.currentTimeMillis() - sp.getLong("lastT", 0));
        sp.edit().putLong("lastT", 0).apply();
        call.resolve(r);
    }

    @PluginMethod
    public void saveAudio(PluginCall call) {
        try {
            java.io.File f = new java.io.File(getContext().getFilesDir(), "au_" + call.getString("alarmId", "0"));
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(f)) { fo.write(Base64.decode(call.getString("data", ""), Base64.DEFAULT)); }
            call.resolve();
        } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
    }

    @PluginMethod
    public void videoChunk(PluginCall call) {
        try {
            java.io.File f = new java.io.File(getContext().getFilesDir(), "vi_" + call.getString("alarmId", "0"));
            boolean first = Boolean.TRUE.equals(call.getBoolean("first", false));
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(f, !first)) {
                fo.write(Base64.decode(call.getString("data", ""), Base64.DEFAULT));
            }
            call.resolve();
        } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
    }

    @PluginMethod
    public void removeVideo(PluginCall call) {
        try {
            String id = call.getString("alarmId", "0");
            java.io.File dir = getContext().getFilesDir();
            if ("*".equals(id)) {
                java.io.File[] all = dir.listFiles();
                if (all != null) for (java.io.File f : all) if (f.getName().startsWith("vi_")) f.delete();
            } else {
                new java.io.File(dir, "vi_" + id).delete();
            }
            call.resolve();
        } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
    }

    @PluginMethod
    public void syncAudio(PluginCall call) {
        try {
            getContext().startService(new Intent(getContext(), AlarmService.class).setAction("SYNC"));
        } catch (Exception ignored) { }
        call.resolve();
    }

    private static void copyFile(java.io.File src, java.io.File dst) throws java.io.IOException {
        try (java.io.FileInputStream in = new java.io.FileInputStream(src); java.io.FileOutputStream out = new java.io.FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int k;
            while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
        }
    }

    @PluginMethod
    public void status(PluginCall call) {
        Context c = getContext();
        SharedPreferences sp = AlarmReceiver.sp(c);
        long best = Long.MAX_VALUE;
        int n = 0;
        try {
            for (String s : sp.getString("ids", "").split(",")) {
                if (s.isEmpty()) continue;
                n++;
                String a = sp.getString("a_" + s, null);
                if (a != null) best = Math.min(best, AlarmReceiver.next(new JSONObject(a)));
            }
        } catch (Exception ignored) { }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        JSObject r = new JSObject();
        r.put("n", n);
        r.put("next", best == Long.MAX_VALUE ? 0 : best);
        r.put("exact", Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms());
        r.put("notif", nm().areNotificationsEnabled());
        r.put("err", sp.getString("err", ""));
        call.resolve(r);
    }

    @PluginMethod
    public void testNow(PluginCall call) {
        try {
            Context c = getContext();
            JSObject it = call.getObject("item");
            int id = 123456789;
            String img = it.optString("img", "");
            java.io.File fi = new java.io.File(c.getFilesDir(), "im_" + id);
            if (img.isEmpty()) fi.delete();
            else try (java.io.FileOutputStream fo = new java.io.FileOutputStream(fi)) { fo.write(Base64.decode(img, Base64.DEFAULT)); }
            JSONObject o = new JSONObject(it.toString());
            o.remove("img");
            o.put("days", new org.json.JSONArray());
            java.io.File src = new java.io.File(c.getFilesDir(), "au_" + it.optInt("id", 0));
            java.io.File dst = new java.io.File(c.getFilesDir(), "au_" + id);
            if (it.optBoolean("au") && src.exists()) {
                try (java.io.FileInputStream in = new java.io.FileInputStream(src); java.io.FileOutputStream out = new java.io.FileOutputStream(dst)) {
                    byte[] buf = new byte[8192];
                    int k;
                    while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
                }
            } else o.put("au", false);
            java.io.File vsrc = new java.io.File(c.getFilesDir(), "vi_" + it.optInt("id", 0));
            java.io.File vdst = new java.io.File(c.getFilesDir(), "vi_" + id);
            if (it.optBoolean("vi") && vsrc.exists()) copyFile(vsrc, vdst);
            else { o.put("vi", false); vdst.delete(); }
            AlarmReceiver.sp(c).edit().putString("a_" + id, o.toString()).commit();
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            PendingIntent op = PendingIntent.getBroadcast(c, id, new Intent(c, AlarmReceiver.class).putExtra("id", id), fl);
            PendingIntent show = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), fl);
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE))
                    .setAlarmClock(new AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 10000, show), op);
            call.resolve();
        } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
    }
}
