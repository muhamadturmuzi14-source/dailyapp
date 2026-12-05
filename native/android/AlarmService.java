package com.dailyreminder.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.widget.RemoteViews;
import android.os.Vibrator;
import org.json.JSONObject;
import java.io.File;

public class AlarmService extends Service {
    private MediaPlayer mp;
    private Vibrator vb;
    private boolean active = false;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override
    public IBinder onBind(Intent i) { return null; }

    private void err(String s) { AlarmReceiver.sp(this).edit().putString("err", s).apply(); }

    @Override
    public int onStartCommand(Intent in, int fl, int sid) {
        if (in != null && "STOP".equals(in.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (in != null && "SYNC".equals(in.getAction())) {
            // layar alarm menampilkan video: samakan awal audio dengan video
            try { if (mp != null) mp.seekTo(0); else if (!active) stopSelf(); } catch (Exception ignored) { }
            return START_NOT_STICKY;
        }
        active = true;
        int id = in == null ? 0 : in.getIntExtra("id", 0);
        err("");
        JSONObject o;
        try { o = new JSONObject(AlarmReceiver.sp(this).getString("a_" + id, "{}")); } catch (Exception e) { o = new JSONObject(); }
        boolean fg = false;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel c = new NotificationChannel("dr_alarm", "Alarm DailyReminder", NotificationManager.IMPORTANCE_HIGH);
                c.setSound(null, null);
                c.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                nm.createNotificationChannel(c);
            }
            int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, id, open, f);
            PendingIntent stop = PendingIntent.getService(this, id, new Intent(this, AlarmService.class).setAction("STOP"), f);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "dr_alarm") : new Notification.Builder(this);
            String title = o.optString("title", "");
            b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title.isEmpty() ? "Waktunya bergerak" : title)
                    .setContentText(o.optString("body", "Ketuk untuk membuka")).setContentIntent(pi).setFullScreenIntent(pi, true)
                    .setCategory(Notification.CATEGORY_ALARM).setOngoing(true).setVisibility(Notification.VISIBILITY_PUBLIC)
                    .addAction(new Notification.Action.Builder(0, "Matikan", stop).build());
            try {
                File im = new File(getFilesDir(), "im_" + id);
                Bitmap bm = im.exists() ? BitmapFactory.decodeFile(im.getPath()) : null;
                if (bm != null) {
                    b.setLargeIcon(bm);
                    if (o.optBoolean("vi") && Build.VERSION.SDK_INT >= 24) {
                        // video: frame video jadi latar notifikasi, teks di atasnya
                        int w = Math.min(bm.getWidth(), 480);
                        Bitmap sm = w == bm.getWidth() ? bm : Bitmap.createScaledBitmap(bm, w, Math.max(1, bm.getHeight() * w / bm.getWidth()), true);
                        RemoteViews rv = new RemoteViews(getPackageName(), R.layout.notif_video);
                        rv.setImageViewBitmap(R.id.nv_img, sm);
                        rv.setTextViewText(R.id.nv_title, title.isEmpty() ? "Waktunya bergerak" : title);
                        rv.setTextViewText(R.id.nv_text, o.optString("body", "Ketuk untuk memutar video"));
                        b.setStyle(new Notification.DecoratedCustomViewStyle()).setCustomBigContentView(rv).setCustomHeadsUpContentView(rv);
                    } else {
                        b.setStyle(new Notification.BigPictureStyle().bigPicture(bm).bigLargeIcon((Bitmap) null));
                    }
                }
            } catch (Exception e) { err("gambar: " + e); }
            Notification n = b.build();
            try {
                if (Build.VERSION.SDK_INT >= 29) startForeground(id + 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
                else startForeground(id + 1, n);
                fg = true;
            } catch (Exception e) {
                err("foreground: " + e);
                nm.notify(id + 1, n);
            }
            AlarmReceiver.sp(this).edit().putInt("last", id).putLong("lastT", System.currentTimeMillis()).apply();
        } catch (Exception e) { err("notifikasi: " + e); }

        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) < max * 3 / 5) {
                try { am.setStreamVolume(AudioManager.STREAM_ALARM, max * 3 / 5, 0); } catch (Exception ignored) { }
            }
            File au = new File(getFilesDir(), "au_" + id);
            File vi = new File(getFilesDir(), "vi_" + id);
            boolean hasAu = o.optBoolean("au") && au.exists() && au.length() > 0;
            boolean hasVi = o.optBoolean("vi") && vi.exists() && vi.length() > 0;
            String vm = o.optString("vm", "video");
            String path = null;
            boolean silent = false;
            if (hasVi && "off".equals(vm)) silent = true;                          // video & audio dimatikan
            else if (hasVi && "video".equals(vm) && hasAudioTrack(vi)) path = vi.getPath(); // suara video menimpa audio pilihan
            else if (hasAu) path = au.getPath();                                   // audio pilihan
            if (!silent) {
                mp = new MediaPlayer();
                mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
                if (path != null) {
                    mp.setDataSource(path);
                } else {
                    Uri def = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM);
                    if (def == null) def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                    if (def == null) def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                    if (def == null) def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                    mp.setDataSource(this, def);
                }
                mp.setLooping(true);
                mp.prepare();
                mp.start();
            }
        } catch (Exception e) { err("suara: " + e); }

        try {
            if (o.optBoolean("vib") && Build.VERSION.SDK_INT >= 26) {
                vb = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                vb.vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 600}, 0));
            }
        } catch (Exception ignored) { }
        int dur = o.optInt("dur", 60);
        if (dur > 0) h.postDelayed(this::stopSelf, dur * 1000L);
        return START_NOT_STICKY;
    }

    private boolean hasAudioTrack(File f) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(f.getPath());
            return "yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
        } catch (Exception e) {
            return false;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }

    @Override
    public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        try { if (mp != null) { mp.stop(); mp.release(); } } catch (Exception ignored) { }
        if (vb != null) vb.cancel();
        stopForeground(true);
        super.onDestroy();
    }
}
