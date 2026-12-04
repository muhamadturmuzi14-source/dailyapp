package com.dailyreminder.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import org.json.JSONObject;
import java.io.File;

public class AlarmService extends Service {
    private MediaPlayer mp;
    private Vibrator vb;
    private final Handler h = new Handler(Looper.getMainLooper());

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent in, int fl, int sid) {
        if (in != null && "STOP".equals(in.getAction())) { stopSelf(); return START_NOT_STICKY; }
        int id = in == null ? 0 : in.getIntExtra("id", 0);
        try {
            JSONObject o = new JSONObject(AlarmReceiver.sp(this).getString("a_" + id, "{}"));
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel c = new NotificationChannel("dr_alarm", "Alarm DailyReminder", NotificationManager.IMPORTANCE_HIGH);
                c.setSound(null, null);
                nm.createNotificationChannel(c);
            }
            int f = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
            Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(this, id, open, f);
            PendingIntent stop = PendingIntent.getService(this, id, new Intent(this, AlarmService.class).setAction("STOP"), f);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "dr_alarm") : new Notification.Builder(this);
            b.setSmallIcon(getApplicationInfo().icon).setContentTitle(o.optString("title")).setContentText(o.optString("body"))
                    .setContentIntent(pi).setFullScreenIntent(pi, true).setCategory(Notification.CATEGORY_ALARM).setOngoing(true)
                    .addAction(new Notification.Action.Builder(0, "Matikan", stop).build());
            File im = new File(getFilesDir(), "im_" + id);
            if (im.exists()) {
                Bitmap bm = BitmapFactory.decodeFile(im.getPath());
                if (bm != null) b.setLargeIcon(bm).setStyle(new Notification.BigPictureStyle().bigPicture(bm).bigLargeIcon((Bitmap) null));
            }
            Notification n = b.build();
            if (Build.VERSION.SDK_INT >= 29) startForeground(id + 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(id + 1, n);
            AlarmReceiver.sp(this).edit().putInt("last", id).putLong("lastT", System.currentTimeMillis()).apply();

            AudioAttributes aa = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            mp = new MediaPlayer();
            mp.setAudioAttributes(aa);
            File au = new File(getFilesDir(), "au_" + id);
            if (o.optBoolean("au") && au.exists()) mp.setDataSource(au.getPath());
            else mp.setDataSource(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
            mp.setLooping(true);
            mp.prepare();
            mp.start();
            if (o.optBoolean("vib") && Build.VERSION.SDK_INT >= 26) {
                vb = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                vb.vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 600}, 0));
            }
            int dur = o.optInt("dur", 60);
            if (dur > 0) h.postDelayed(this::stopSelf, dur * 1000L);
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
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
