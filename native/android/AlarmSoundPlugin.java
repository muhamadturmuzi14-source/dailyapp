package com.dailyactivity.app;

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
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import androidx.activity.result.ActivityResult;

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
                NotificationChannel c = new NotificationChannel("dr_default", "Alarm DailyActivity", NotificationManager.IMPORTANCE_HIGH);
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
                v.put(MediaStore.Audio.Media.RELATIVE_PATH, "Notifications/DailyActivity");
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
        int id = sp.getInt("last", 0);
        int aid = id;
        try {
            // alarm tes memakai id sementara: kembalikan id alarm aslinya agar layar alarm bisa dibuka
            String s = sp.getString("a_" + id, null);
            if (s != null) aid = new JSONObject(s).optInt("src", id);
        } catch (Exception ignored) { }
        JSObject r = new JSObject();
        r.put("aid", aid);
        r.put("age", System.currentTimeMillis() - sp.getLong("lastT", 0));
        // hanya dianggap terbaca bila diminta (setelah layar alarm benar-benar dibuka)
        if (call.getBoolean("consume", false)) sp.edit().putLong("lastT", 0).apply();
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

    @PluginMethod
    public void pickVideo(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("video/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(call, Intent.createChooser(i, "Pilih video"), "pickVideoResult");
    }

    @ActivityCallback
    private void pickVideoResult(final PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != android.app.Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.reject("batal");
            return;
        }
        final Uri uri = result.getData().getData();
        final int maxMb = call.getInt("maxMb", 100);
        new Thread(() -> {
            try {
                String name = "video";
                long size = -1;
                android.database.Cursor c = null;
                try {
                    c = getContext().getContentResolver().query(uri, null, null, null, null);
                    if (c != null && c.moveToFirst()) {
                        int ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        int si = c.getColumnIndex(android.provider.OpenableColumns.SIZE);
                        if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni);
                        if (si >= 0 && !c.isNull(si)) size = c.getLong(si);
                    }
                } catch (Exception ignored) {
                } finally {
                    if (c != null) c.close();
                }
                if (size > 0 && size > (long) maxMb * 1024L * 1024L) {
                    call.reject("Video terlalu besar (maks " + maxMb + " MB). Pilih video yang lebih pendek.");
                    return;
                }
                java.io.File dst = new java.io.File(getContext().getFilesDir(), "vi_tmp");
                long total = 0;
                java.io.InputStream in = getContext().getContentResolver().openInputStream(uri);
                if (in == null) { call.reject("file tidak bisa dibuka"); return; }
                try (java.io.InputStream src = in; java.io.FileOutputStream out = new java.io.FileOutputStream(dst)) {
                    byte[] buf = new byte[65536];
                    int k;
                    while ((k = src.read(buf)) > 0) {
                        out.write(buf, 0, k);
                        total += k;
                        if (total > (long) maxMb * 1024L * 1024L) { throw new java.io.IOException("Video terlalu besar (maks " + maxMb + " MB)"); }
                    }
                }
                if (total == 0) { call.reject("file video kosong"); return; }
                JSObject o = new JSObject();
                o.put("name", name);
                o.put("size", total);
                call.resolve(o);
            } catch (Exception e) {
                call.reject(String.valueOf(e.getMessage()));
            }
        }).start();
    }

    @PluginMethod
    public void videoPoster(PluginCall call) {
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(new java.io.File(getContext().getFilesDir(), "vi_" + call.getString("alarmId", "tmp")).getPath());
            android.graphics.Bitmap bm = r.getFrameAtTime(500000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (bm == null) bm = r.getFrameAtTime();
            if (bm == null) { call.reject("tidak ada frame"); return; }
            int w = bm.getWidth(), h = bm.getHeight();
            float k = Math.min(1f, 640f / Math.max(w, h));
            if (k < 1f) bm = android.graphics.Bitmap.createScaledBitmap(bm, Math.round(w * k), Math.round(h * k), true);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            bm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, bo);
            JSObject o = new JSObject();
            o.put("data", "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP));
            call.resolve(o);
        } catch (Exception e) {
            call.reject(String.valueOf(e));
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }

    @PluginMethod
    public void videoCommit(PluginCall call) {
        try {
            java.io.File dir = getContext().getFilesDir();
            java.io.File src = new java.io.File(dir, "vi_" + call.getString("from", "tmp"));
            java.io.File dst = new java.io.File(dir, "vi_" + call.getString("alarmId", "0"));
            if (!src.exists()) { call.reject("file sementara tidak ada"); return; }
            if (dst.exists()) dst.delete();
            if (!src.renameTo(dst)) { copyFile(src, dst); src.delete(); }
            call.resolve();
        } catch (Exception e) { call.reject(String.valueOf(e.getMessage())); }
    }

    // ---- video latar (diputar native agar semua format yang didukung HP bisa jalan) ----
    private android.media.MediaPlayer bgMp;
    private android.view.TextureView bgTv;
    private final android.os.Handler bgH = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable bgPoll;
    private int bgLast = 0;

    private void sendSync() {
        try { getContext().startService(new Intent(getContext(), AlarmService.class).setAction("SYNC")); } catch (Exception ignored) { }
    }

    private void bgStopInternal() {
        try { if (bgPoll != null) bgH.removeCallbacks(bgPoll); } catch (Exception ignored) { }
        bgPoll = null;
        try { if (bgMp != null) bgMp.stop(); } catch (Exception ignored) { }
        try { if (bgMp != null) bgMp.release(); } catch (Exception ignored) { }
        bgMp = null;
        try { if (bgTv != null && bgTv.getParent() != null) ((android.view.ViewGroup) bgTv.getParent()).removeView(bgTv); } catch (Exception ignored) { }
        bgTv = null;
    }

    private void bgFit(android.view.TextureView tv, int vw, int vh) {
        try {
            float tw = tv.getWidth(), th = tv.getHeight();
            if (vw <= 0 || vh <= 0 || tw <= 0 || th <= 0) return;
            float s = Math.max(tw / vw, th / vh);
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(vw * s / tw, vh * s / th, tw / 2f, th / 2f);
            tv.setTransform(m);
        } catch (Exception ignored) { }
    }

    private void bgStartPoll() {
        sendSync();
        bgLast = 0;
        bgPoll = new Runnable() {
            @Override public void run() {
                try {
                    if (bgMp != null) {
                        int p = bgMp.getCurrentPosition();
                        if (p + 500 < bgLast) sendSync();
                        bgLast = p;
                        bgH.postDelayed(this, 400);
                    }
                } catch (Exception ignored) { }
            }
        };
        bgH.postDelayed(bgPoll, 400);
    }

    @PluginMethod
    public void bgStop(final PluginCall call) {
        getActivity().runOnUiThread(() -> { bgStopInternal(); call.resolve(); });
    }

    @PluginMethod
    public void bgPlay(final PluginCall call) {
        final String id = call.getString("alarmId", "0");
        final boolean muted = !Boolean.FALSE.equals(call.getBoolean("muted", true));
        final boolean sync = Boolean.TRUE.equals(call.getBoolean("sync", false));
        final java.io.File f = new java.io.File(getContext().getFilesDir(), "vi_" + id);
        if (!f.exists() || f.length() == 0) { call.reject("file video belum ada di perangkat"); return; }
        getActivity().runOnUiThread(() -> {
            try {
                bgStopInternal();
                final android.webkit.WebView wv = getBridge().getWebView();
                wv.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                final android.view.ViewGroup parent = (android.view.ViewGroup) wv.getParent();
                final android.view.TextureView tv = new android.view.TextureView(getContext());
                bgTv = tv;
                parent.addView(tv, 0, new android.view.ViewGroup.LayoutParams(-1, -1));
                final boolean[] done = {false};
                tv.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener() {
                    @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture st, int w, int h) {
                        try {
                            final android.media.MediaPlayer mp = new android.media.MediaPlayer();
                            bgMp = mp;
                            mp.setDataSource(f.getPath());
                            mp.setSurface(new android.view.Surface(st));
                            mp.setLooping(true);
                            if (muted) mp.setVolume(0f, 0f);
                            else mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
                            mp.setOnVideoSizeChangedListener((m, vw, vh) -> bgFit(tv, vw, vh));
                            mp.setOnPreparedListener(m -> {
                                try { m.start(); } catch (Exception ignored) { }
                                bgFit(tv, m.getVideoWidth(), m.getVideoHeight());
                                if (!done[0]) { done[0] = true; call.resolve(); }
                                if (sync) bgStartPoll();
                            });
                            mp.setOnErrorListener((m, what, extra) -> {
                                if (!done[0]) { done[0] = true; call.reject("pemutar video error " + what + "/" + extra); }
                                return true;
                            });
                            mp.prepareAsync();
                        } catch (Exception e) {
                            if (!done[0]) { done[0] = true; call.reject(String.valueOf(e)); }
                        }
                    }
                    @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture st, int w, int h) {
                        try { if (bgMp != null) bgFit(tv, bgMp.getVideoWidth(), bgMp.getVideoHeight()); } catch (Exception ignored) { }
                    }
                    @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture st) { return true; }
                    @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture st) { }
                });
            } catch (Exception e) { call.reject(String.valueOf(e)); }
        });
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
        r.put("fsi", Build.VERSION.SDK_INT < 34 || nm().canUseFullScreenIntent());
        r.put("ovl", Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(c));
        r.put("err", sp.getString("err", ""));
        call.resolve(r);
    }

    @PluginMethod
    public void openSetting(PluginCall call) {
        Context c = getContext();
        android.net.Uri pk = android.net.Uri.parse("package:" + c.getPackageName());
        String w = call.getString("which", "app");
        try {
            Intent i;
            if ("fsi".equals(w) && Build.VERSION.SDK_INT >= 34) i = new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", pk);
            else if ("ovl".equals(w)) i = new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pk);
            else if ("exact".equals(w) && Build.VERSION.SDK_INT >= 31) i = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pk);
            else i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pk);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            call.resolve();
        } catch (Exception e) {
            try {
                c.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pk).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                call.resolve();
            } catch (Exception e2) { call.reject(String.valueOf(e2.getMessage())); }
        }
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
            o.put("src", it.optInt("id", 0));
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
