package com.itemreminder.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Checker {
    public static final String CHANNEL_ID = "restock_reminders";
    private static final Object LOCK = new Object();

    /** 是否已忽略电池优化（后台核实不受电池优化限制）。 */
    public static boolean isIgnoringBatteryOptimizations(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }

    /**
     * 用前台服务跑核实（闹钟/开机补跑共用）。返回 false 表示系统不允许
     * 从后台启动前台服务，调用方应改用 goAsync 线程直接核实。
     */
    public static boolean startCheckService(Context context) {
        Context app = context.getApplicationContext();
        try {
            Intent service = new Intent(app, CheckService.class);
            if (Build.VERSION.SDK_INT >= 26) app.startForegroundService(service);
            else app.startService(service);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static class Outcome {
        public String summary;
        public int lowCount;
        public boolean aiUsed;
    }

    /**
     * Verify all active items (AI if configured, local estimate otherwise),
     * persist the estimates and notify for items below the threshold.
     * Must be called off the main thread.
     */
    public static Outcome runCheck(Context context, boolean notify) {
        // 闹钟、开机补跑、打开 App 补跑、手动核实可能撞在一起，串行化避免重复通知
        synchronized (LOCK) {
            return runCheckLocked(context, notify);
        }
    }

    private static Outcome runCheckLocked(Context context, boolean notify) {
        Context c = context.getApplicationContext();
        Store store = Store.get(c);
        Prefs prefs = new Prefs(c);
        List<Item> items = store.listActive();
        Outcome out = new Outcome();
        long now = System.currentTimeMillis();

        if (items.isEmpty()) {
            out.summary = "没有需要核实的物品";
            prefs.setLastCheck(now, out.summary);
            return out;
        }

        String aiError = null;
        if (prefs.aiConfigured()) {
            try {
                List<AiClient.AiResult> results =
                        AiClient.checkItems(AiClient.configFrom(prefs), items);
                Map<Long, AiClient.AiResult> byId = new HashMap<Long, AiClient.AiResult>();
                for (AiClient.AiResult r : results) byId.put(r.id, r);
                int updated = 0;
                for (Item it : items) {
                    AiClient.AiResult r = byId.get(it.id);
                    if (r == null) continue;
                    if (r.daily > 0) it.aiDaily = r.daily;
                    if (r.percent >= 0) it.aiPercent = Estimator.clamp(r.percent, 0, 100);
                    if (r.dailyWearPercent > 0) it.aiDailyWearPercent = r.dailyWearPercent;
                    if (Item.TYPE_DAILY.equals(it.type)) {
                        if (r.remaining >= 0) {
                            it.aiRemaining = Estimator.clamp(r.remaining, 0, it.specAmount);
                            if (it.specAmount > 0) {
                                it.aiPercent = it.aiRemaining / it.specAmount * 100.0;
                            }
                        } else if (r.percent >= 0 && it.specAmount > 0) {
                            it.aiRemaining = it.aiPercent / 100.0 * it.specAmount;
                        }
                    } else if (r.remaining >= 0) {
                        // 慢磨损按次数时为剩余可用次数；其余长寿命物品可空
                        it.aiRemaining = Math.max(0, r.remaining);
                    }
                    it.aiRemainingLabel = r.remainingLabel == null ? "" : r.remainingLabel;
                    it.aiEndDate = r.endDate;
                    it.aiAction = r.action == null ? "" : r.action;
                    it.aiReason = r.reason == null ? "" : r.reason;
                    it.aiCheckedAt = now;
                    it.estimateSource = "ai";
                    store.save(it);
                    updated++;
                }
                if (updated > 0) {
                    out.aiUsed = true;
                } else {
                    aiError = "AI 返回结果未匹配任何物品";
                }
            } catch (AiClient.AiException e) {
                aiError = e.getMessage();
            }
        }

        if (!out.aiUsed) {
            // Local fallback: keep manual corrections, otherwise label as local estimate.
            for (Item it : items) {
                it.estimateSource = (it.correctionAmount >= 0 || it.manualDaily > 0)
                        ? "manual" : "local";
                store.save(it);
            }
        }

        double threshold = prefs.thresholdPercent();
        int low = 0;
        int suppressed = 0;
        for (Item it : store.listActive()) {
            Estimator.Result r = Estimator.estimate(it, now);
            if (r.percent < threshold) {
                low++;
                if (notify) {
                    // 通知冷却：日常消耗品 3 天、周期更换 7 天、长寿命物品 30 天，
                    // 避免长寿命物品低于阈值后每天 19:00 重复轰炸；手动立即核实同样遵守。
                    long cooldownMs = it.notifyCooldownDays() * 86400000L;
                    if (it.lastNotifiedAt == 0 || now - it.lastNotifiedAt >= cooldownMs) {
                        notifyLow(c, it, r);
                        it.lastNotifiedAt = now;
                        store.save(it);
                    } else {
                        suppressed++;
                    }
                }
            } else if (it.lastNotifiedAt != 0) {
                // 已回升到阈值以上（如已补货/换新），清掉冷却，下次再低时可立即提醒
                it.lastNotifiedAt = 0;
                store.save(it);
            }
        }
        out.lowCount = low;

        StringBuilder sb = new StringBuilder();
        sb.append(out.aiUsed ? "AI核实完成" : "本地估算完成");
        sb.append("，共 ").append(items.size()).append(" 件");
        if (low > 0) sb.append("，").append(low).append(" 件低于提醒阈值");
        if (suppressed > 0) sb.append("（").append(suppressed).append(" 件在通知冷却期内，未重复提醒）");
        if (aiError != null) sb.append("（AI核实失败，已改用本地估算：").append(aiError).append("）");
        else if (!prefs.aiConfigured()) sb.append("（未配置 AI 接口）");
        out.summary = sb.toString();
        prefs.setLastCheck(now, out.summary);
        return out;
    }

    public static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm =
                    (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                        "物品到期提醒", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("物品剩余量/剩余寿命低于阈值时提醒补货、保养、维修或更换");
                nm.createNotificationChannel(ch);
            }
        }
    }

    private static void notifyLow(Context c, Item it, Estimator.Result r) {
        ensureChannel(c);
        Intent intent = new Intent(c, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, (int) it.id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = Estimator.notifyText(it, r);
        if (it.aiAction != null && !it.aiAction.trim().isEmpty()
                && !"无需处理".equals(it.aiAction.trim())) {
            text += "（AI 建议：" + it.aiAction.trim() + "）";
        }
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(c, CHANNEL_ID);
        else b = new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_dialog_alert)
         .setContentTitle("物品提醒")
         .setContentText(text)
         .setStyle(new Notification.BigTextStyle().bigText(text))
         .setContentIntent(pi)
         .setAutoCancel(true);
        // 填了购买链接时，通知上加「去补货」按钮直达当初购买的页面；
        // 点通知本体仍打开 App。链接不合法时不加按钮，不影响通知本身与冷却。
        String url = Item.normalizePurchaseUrl(it.purchaseUrl);
        if (url != null) {
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            PendingIntent viewPi = PendingIntent.getActivity(c, (int) (200000 + it.id), view,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            b.addAction(android.R.drawable.ic_menu_send, "去补货", viewPi);
        }
        NotificationManager nm =
                (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try { nm.notify((int) (1000 + it.id), b.build()); }
            catch (SecurityException ignored) { }
        }
    }
}
