package com.itemreminder.app;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Foreground service that runs the daily check, so a slow AI request
 * is not cut short by the broadcast-receiver time limit.
 */
public class CheckService extends Service {
    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Checker.ensureChannel(this);
        Notification.Builder b = new Notification.Builder(this, Checker.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("物品提醒")
                .setContentText("正在核实物品剩余量/剩余寿命…")
                .setOngoing(true);
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1901, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(1901, b.build());
            }
        } catch (Exception ignored) { }
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Checker.runCheck(CheckService.this, true);
                } catch (Exception ignored) {
                } finally {
                    Scheduler.schedule(CheckService.this);
                    stopForeground(true);
                    stopSelf();
                }
            }
        }).start();
        return START_NOT_STICKY;
    }
}
