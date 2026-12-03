package com.dailyreminder.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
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
    public void openSettings(PluginCall call) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getContext().getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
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
}
