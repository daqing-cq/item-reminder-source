package com.itemreminder.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(final Context context, Intent intent) {
        final Context app = context.getApplicationContext();
        Scheduler.schedule(app);
        // 补漏核实：开机时若今天已过核实时间且今天还没核实过
        // （如 19:00 时关机错过了），开机后自动补跑一次。
        // 低剩余通知仍遵守冷却，不会重复轰炸。
        if (Scheduler.needsCatchUp(app) && !Checker.startCheckService(app)) {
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
