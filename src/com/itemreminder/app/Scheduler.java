package com.itemreminder.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

public class Scheduler {
    private static final int REQUEST_CODE = 1900;

    public static boolean canExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    public static long nextTriggerMillis(Context c) {
        Prefs p = new Prefs(c);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, p.checkHour());
        cal.set(Calendar.MINUTE, p.checkMinute());
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal.getTimeInMillis();
    }

    /** Today's scheduled check time (millis). */
    public static long todayTriggerMillis(Context c) {
        Prefs p = new Prefs(c);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, p.checkHour());
        cal.set(Calendar.MINUTE, p.checkMinute());
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    /**
     * 补漏核实判断：今天已过核实时间、且今天的定时核实还没跑过
     * （上次核实早于今天的核实时间），说明 19:00 时可能关机或被系统拦截错过了。
     */
    public static boolean needsCatchUp(Context c) {
        return needsCatchUp(System.currentTimeMillis(),
                todayTriggerMillis(c), new Prefs(c).lastCheckAt());
    }

    static boolean needsCatchUp(long now, long todayTrigger, long lastCheckAt) {
        return now >= todayTrigger && lastCheckAt < todayTrigger;
    }

    /** Schedule the next daily check. Falls back to an inexact alarm without exact permission. */
    public static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent intent = new Intent(c, AlarmReceiver.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, REQUEST_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long trigger = nextTriggerMillis(c);
        try {
            if (canExact(c)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
            }
        } catch (SecurityException e) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
            } catch (Exception ignored) { }
        }
    }
}
