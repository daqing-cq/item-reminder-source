package com.itemreminder.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(final Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        Scheduler.schedule(app); // next day, regardless of check outcome
        if (!Checker.startCheckService(app)) {
            // Foreground-service start not allowed (e.g. inexact alarm on some ROMs):
            // fall back to doing the check inline.
            final PendingResult pending = goAsync();
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        Checker.runCheck(app, true);
                    } catch (Exception ignored) {
                    } finally {
                        pending.finish();
                    }
                }
            }).start();
        }
    }
}
