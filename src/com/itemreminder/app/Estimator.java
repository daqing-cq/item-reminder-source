package com.itemreminder.app;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class Estimator {
    public static class Result {
        /** 日均损耗：日常消耗品=同单位数量/天；慢磨损按次数=次/天；其余长寿命=寿命损耗%/天。 */
        public double daily;
        /** 剩余：日常消耗品=剩余量；慢磨损按次数=剩余次数；周期更换=剩余天数；其余=剩余年数。 */
        public double remaining;
        public double percent; // 0..100 统一剩余百分比
        public int daysSincePurchase;
        public long expectedFinish; // millis, 0 = unknown
        public String sourceLabel;
        public String remainingLabel = ""; // 如「约剩 45g（37%）」「剩余寿命约60%，约还能用2.3年」
        public String dailyLabel = "";     // 如「日均约 2.5g」「日均损耗约 0.055%」
        public String finishLabel = "";    // 如「预计 2027-01-01 用完」「距建议更换还有 23 天」
        public String lowChip = "";        // 列表低剩余标签文案
        public boolean usesMode;           // 慢磨损是否按次数模式
    }

    public static int daysBetween(long fromMillis, long toMillis) {
        Calendar a = Calendar.getInstance(); a.setTimeInMillis(fromMillis); clearTime(a);
        Calendar b = Calendar.getInstance(); b.setTimeInMillis(toMillis); clearTime(b);
        long diff = b.getTimeInMillis() - a.getTimeInMillis();
        return (int) Math.round(diff / 86400000.0);
    }

    public static void clearTime(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
    }

    // ---------- 本地经验规则：日常消耗品 ----------

    /** Common-sense daily usage, in the item's own unit, per person. */
    public static double localDailyGuess(Item it) {
        String n = it.name == null ? "" : it.name;
        String u = it.unit == null ? "" : it.unit;
        double perPerson;
        if (containsAny(n, "牙膏")) perPerson = 2.5;
        else if (containsAny(n, "香水", "淡香", "古龙")) perPerson = 0.3;
        else if (containsAny(n, "洗发")) perPerson = 8;
        else if (containsAny(n, "护发素", "发膜")) perPerson = 6;
        else if (containsAny(n, "沐浴")) perPerson = 10;
        else if (containsAny(n, "洗面", "洁面")) perPerson = 1.5;
        else if (containsAny(n, "防晒")) perPerson = 1.2;
        else if (containsAny(n, "面霜", "眼霜")) perPerson = 0.8;
        else if (containsAny(n, "乳液", "身体乳", "润肤")) perPerson = 3;
        else if (containsAny(n, "精华")) perPerson = 0.4;
        else if (containsAny(n, "爽肤", "化妆水", "柔肤")) perPerson = 2;
        else if (containsAny(n, "漱口")) perPerson = 20;
        else if (containsAny(n, "洗手液")) perPerson = 6;
        else if (containsAny(n, "洗衣液", "洗衣")) perPerson = 25;
        else if (containsAny(n, "洗洁精")) perPerson = 8;
        else if (containsAny(n, "纸巾", "抽纸", "卫生纸", "卷纸")) perPerson = "包".equals(u) || "卷".equals(u) ? 0.25 : 12;
        else if (containsAny(n, "湿巾")) perPerson = 3;
        else if (containsAny(n, "药", "维生素", "钙片", "胶囊", "保健")) perPerson = 1;
        else if (containsAny(n, "咖啡")) perPerson = "包".equals(u) || "袋".equals(u) ? 1 : 12;
        else if (containsAny(n, "茶叶")) perPerson = 5;
        else if (containsAny(n, "猫粮", "狗粮")) perPerson = 60;
        else if (containsAny(n, "猫砂")) perPerson = 250;
        else if ("ml".equalsIgnoreCase(u) || "毫升".equals(u)) perPerson = 5;
        else if ("l".equalsIgnoreCase(u) || "升".equals(u)) perPerson = 0.05;
        else if ("g".equalsIgnoreCase(u) || "克".equals(u)) perPerson = 3;
        else if ("kg".equalsIgnoreCase(u) || "千克".equals(u)) perPerson = 0.05;
        else if ("片".equals(u) || "粒".equals(u) || "颗".equals(u)) perPerson = 1;
        else if ("包".equals(u) || "袋".equals(u) || "盒".equals(u)) perPerson = 0.2;
        else if ("瓶".equals(u) || "支".equals(u) || "罐".equals(u)) perPerson = 0.05;
        else if ("抽".equals(u) || "张".equals(u)) perPerson = 10;
        else perPerson = Math.max(it.specAmount / 45.0, 0.01); // assume ~45 days by default
        return perPerson * Math.max(1, it.people);
    }

    // ---------- 本地经验规则：长寿命物品 ----------

    /** 使用强度对损耗速度的影响：轻度 0.75、正常 1、重度 1.4。 */
    public static double intensityFactor(Item it) {
        if ("light".equals(it.usageIntensity)) return 0.75;
        if ("heavy".equals(it.usageIntensity)) return 1.4;
        return 1.0;
    }

    /** 本地规则的预计寿命（年）。用户填了 expectedLifeYears 时优先用用户的。 */
    public static double defaultLifeYears(Item it) {
        String n = (it.name == null ? "" : it.name).toLowerCase(Locale.US);
        if (Item.TYPE_ELECTRONIC.equals(it.type)) {
            if (containsAny(n, "ipad", "平板")) return 5;          // iPad/平板约 4-5 年
            if (containsAny(n, "手机", "iphone")) return 4;        // 手机约 3-4 年
            if (containsAny(n, "笔记本", "macbook", "电脑")) return 5;
            if (containsAny(n, "耳机", "airpods")) return 2.5;     // 耳机约 2-3 年
            if (containsAny(n, "手表", "watch")) return 3;         // 智能手表约 3 年
            if (containsAny(n, "相机")) return 6;
            if (containsAny(n, "游戏机", "switch", "ps5", "ps4", "xbox")) return 6;
            if (containsAny(n, "电视", "显示器")) return 8;
            if (containsAny(n, "充电宝")) return 3;
            if (containsAny(n, "kindle", "阅读器", "电纸书")) return 6;
            if (containsAny(n, "键盘", "鼠标")) return 5;
            return 4;
        }
        if (Item.TYPE_SLOW.equals(it.type)) {
            if (containsAny(n, "鞋")) return 1.5;                  // 鞋约 1-2 年
            if (containsAny(n, "衣", "羽绒服", "外套", "裤", "裙", "衬衫", "毛衣", "卫衣",
                    "大衣", "夹克", "袜子", "帽子", "围巾", "手套")) return 3; // 衣物约 2-5 年
            if (containsAny(n, "包", "钱包", "皮带", "行李箱")) return 4;
            if (containsAny(n, "书籍", "图书", "小说", "漫画")) return 15; // 书籍/收藏以十年计
            if (containsAny(n, "乐器", "吉他", "钢琴", "小提琴", "尤克里里")) return 10;
            if (containsAny(n, "家具", "沙发", "床垫", "桌椅", "椅子", "桌子")) return 10;
            if (containsAny(n, "工具")) return 8;
            if (containsAny(n, "塔罗", "扑克", "桌游")) return 8;
            return 5;
        }
        return 5; // 其他长期物品默认 5 年，用户可改
    }

    public static double lifeYears(Item it) {
        return it.expectedLifeYears > 0 ? it.expectedLifeYears : defaultLifeYears(it);
    }

    /** 有效寿命天数：预计寿命 / 使用强度系数。 */
    public static double effectiveLifeDays(Item it) {
        return lifeYears(it) * 365.0 / intensityFactor(it);
    }

    /** 慢磨损是否按「使用次数」模式：用户填了总次数/频率，或塔罗/扑克/桌游类默认按次数。 */
    public static boolean slowUsesMode(Item it) {
        if (!Item.TYPE_SLOW.equals(it.type)) return false;
        if (it.totalUses > 0 || it.usesPerWeek > 0) return true;
        String n = it.name == null ? "" : it.name;
        return containsAny(n, "塔罗", "扑克", "桌游");
    }

    /** 慢磨损预计总可用次数（本地默认值，用户填了优先）。 */
    public static double totalUses(Item it) {
        if (it.totalUses > 0) return it.totalUses;
        String n = it.name == null ? "" : it.name;
        String note = it.note == null ? "" : it.note;
        double base;
        if (containsAny(n, "塔罗")) base = 1500;       // 塔罗牌正常洗牌抽牌量级
        else if (containsAny(n, "扑克")) base = 500;
        else if (containsAny(n, "桌游")) base = 800;
        else base = 1000;
        // 保存/使用习惯影响：有牌套、保存良好更久；裸牌、潮湿环境更短
        if (containsAny(note, "牌套", "保存良好", "干燥", "套了套", "塑封")) base *= 1.5;
        if (containsAny(note, "裸牌", "潮湿", "暴晒", "经常摔")) base *= 0.7;
        return base;
    }

    /** 慢磨损使用频率（次/周，本地默认值，用户填了优先）。 */
    public static double usesPerWeek(Item it) {
        if (it.usesPerWeek > 0) return it.usesPerWeek;
        String n = it.name == null ? "" : it.name;
        String note = it.note == null ? "" : it.note;
        if (containsAny(note, "每天")) return 7;
        if (containsAny(n, "塔罗")) return 3;
        if (containsAny(n, "扑克", "桌游")) return 1;
        return 2;
    }

    /** 周期更换品的建议更换周期（天，本地默认值，用户填了优先）。 */
    public static int replaceCycleDays(Item it) {
        if (it.replaceCycleDays > 0) return it.replaceCycleDays;
        String n = it.name == null ? "" : it.name;
        if (containsAny(n, "牙刷头")) return 90;
        if (containsAny(n, "隐形眼镜", "美瞳")) return 30;
        if (containsAny(n, "空调滤")) return 90;
        if (containsAny(n, "净水", "滤水")) return 180;
        if (containsAny(n, "滤芯", "滤网")) return 90;
        return 90;
    }

    private static boolean containsAny(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }

    // ---------- 统一估算 ----------

    public static Result estimate(Item it) {
        return estimate(it, System.currentTimeMillis());
    }

    public static Result estimate(Item it, long now) {
        Result r = new Result();
        r.daysSincePurchase = Math.max(0, daysBetween(it.purchaseDate, now));
        boolean useAi = "ai".equals(it.estimateSource) && it.aiCheckedAt > 0
                && (it.aiPercent >= 0 || it.aiRemaining >= 0 || it.aiDaily > 0);
        boolean correctionFresh = it.correctionAmount >= 0 && it.correctionDate > 0
                && (it.aiCheckedAt == 0 || it.correctionDate >= it.aiCheckedAt);

        if (Item.TYPE_DAILY.equals(it.type)) {
            estimateDaily(it, r, now, useAi, correctionFresh);
        } else if (Item.TYPE_PERIODIC.equals(it.type)) {
            estimatePeriodic(it, r, now, useAi, correctionFresh);
        } else if (Item.TYPE_SLOW.equals(it.type) && slowUsesMode(it)) {
            r.usesMode = true;
            estimateSlowUses(it, r, now, useAi, correctionFresh);
        } else {
            estimateByLife(it, r, now, useAi, correctionFresh);
        }

        if (it.status == 1) {
            r.percent = 0;
            r.remaining = 0;
        }
        r.percent = clamp(r.percent, 0, 100);

        if (useAi && !correctionFresh) r.sourceLabel = "AI估算";
        else if (correctionFresh || it.manualDaily > 0) r.sourceLabel = "手动校正";
        else r.sourceLabel = "本地估算";

        buildLabels(it, r);
        return r;
    }

    private static void estimateDaily(Item it, Result r, long now,
                                      boolean useAi, boolean correctionFresh) {
        if (useAi && it.aiDaily > 0) r.daily = it.aiDaily;
        else if (it.manualDaily > 0) r.daily = it.manualDaily;
        else r.daily = localDailyGuess(it);

        double remaining;
        if (correctionFresh) {
            int d = Math.max(0, daysBetween(it.correctionDate, now));
            remaining = it.correctionAmount - r.daily * d;
        } else if (useAi && it.aiRemaining >= 0) {
            int d = Math.max(0, daysBetween(it.aiCheckedAt, now));
            remaining = it.aiRemaining - r.daily * d;
        } else if (useAi && it.aiPercent >= 0 && it.specAmount > 0) {
            int d = Math.max(0, daysBetween(it.aiCheckedAt, now));
            remaining = it.aiPercent / 100.0 * it.specAmount - r.daily * d;
        } else {
            remaining = it.specAmount - r.daily * r.daysSincePurchase;
        }
        r.remaining = clamp(remaining, 0, Math.max(it.specAmount, 0));
        r.percent = it.specAmount > 0 ? r.remaining / it.specAmount * 100.0 : 0;
        if (r.daily > 0 && it.status == 0) {
            r.expectedFinish = addDays(now, r.remaining / r.daily);
        }
    }

    /** 电子设备 / 其他长期 / 慢磨损按年限：按寿命损耗估算。 */
    private static void estimateByLife(Item it, Result r, long now,
                                       boolean useAi, boolean correctionFresh) {
        double lifeDays = effectiveLifeDays(it);
        double wearPerDay = 100.0 / lifeDays; // %/天
        if (useAi && it.aiDailyWearPercent > 0) wearPerDay = it.aiDailyWearPercent;
        r.daily = wearPerDay;

        double percent;
        if (correctionFresh) {
            int d = Math.max(0, daysBetween(it.correctionDate, now));
            percent = it.correctionAmount - wearPerDay * d; // 校正值即剩余百分比
        } else if (useAi && it.aiPercent >= 0) {
            int d = Math.max(0, daysBetween(it.aiCheckedAt, now));
            percent = it.aiPercent - wearPerDay * d;
        } else {
            percent = 100.0 - wearPerDay * r.daysSincePurchase;
            // 电池健康度修正：健康度越低，剩余寿命打折越多（80% 时约打 94 折）
            if (Item.TYPE_ELECTRONIC.equals(it.type) && it.batteryHealth >= 0) {
                double f = 0.7 + 0.3 * clamp(it.batteryHealth, 0, 100) / 100.0;
                percent *= f;
            }
        }
        r.percent = clamp(percent, 0, 100);
        double daysLeft = wearPerDay > 0 ? r.percent / wearPerDay : 0;
        r.remaining = daysLeft / 365.0; // 剩余年数
        if (it.status == 0) {
            r.expectedFinish = (useAi && !correctionFresh && it.aiEndDate > 0)
                    ? it.aiEndDate : addDays(now, daysLeft);
        }
    }

    /** 慢磨损按次数：如塔罗牌，剩余表达为剩余可用次数/磨损程度。 */
    private static void estimateSlowUses(Item it, Result r, long now,
                                         boolean useAi, boolean correctionFresh) {
        double total = totalUses(it);
        double perDay = usesPerWeek(it) / 7.0 * intensityFactor(it);
        r.daily = perDay; // 次/天

        double remainingUses;
        if (correctionFresh) {
            int d = Math.max(0, daysBetween(it.correctionDate, now));
            remainingUses = it.correctionAmount - perDay * d; // 校正值即剩余次数
        } else if (useAi && it.aiRemaining >= 0) {
            int d = Math.max(0, daysBetween(it.aiCheckedAt, now));
            remainingUses = it.aiRemaining - perDay * d;
        } else if (useAi && it.aiPercent >= 0) {
            int d = Math.max(0, daysBetween(it.aiCheckedAt, now));
            remainingUses = it.aiPercent / 100.0 * total - perDay * d;
        } else {
            remainingUses = total - perDay * r.daysSincePurchase;
        }
        r.remaining = clamp(remainingUses, 0, total);
        r.percent = total > 0 ? r.remaining / total * 100.0 : 0;
        if (perDay > 0 && it.status == 0) {
            r.expectedFinish = (useAi && !correctionFresh && it.aiEndDate > 0)
                    ? it.aiEndDate : addDays(now, r.remaining / perDay);
        }
    }

    /** 周期更换品：按更换周期倒计时。 */
    private static void estimatePeriodic(Item it, Result r, long now,
                                         boolean useAi, boolean correctionFresh) {
        int cycle = replaceCycleDays(it);
        r.daily = cycle > 0 ? 100.0 / cycle : 0; // %/天

        double daysLeft;
        if (correctionFresh) {
            int d = Math.max(0, daysBetween(it.correctionDate, now));
            daysLeft = it.correctionAmount - d; // 校正值即剩余天数
        } else if (useAi && it.aiPercent >= 0) {
            int d = Math.max(0, daysBetween(it.aiCheckedAt, now));
            daysLeft = it.aiPercent / 100.0 * cycle - d;
        } else {
            daysLeft = cycle - r.daysSincePurchase;
        }
        r.remaining = daysLeft; // 可为负，表示已超期
        r.percent = cycle > 0 ? clamp(daysLeft / cycle * 100.0, 0, 100) : 0;
        if (it.status == 0) {
            r.expectedFinish = addDays(now, Math.max(0, daysLeft));
        }
    }

    private static long addDays(long now, double days) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        clearTime(c);
        c.add(Calendar.DAY_OF_YEAR, (int) Math.ceil(days));
        return c.getTimeInMillis();
    }

    // ---------- 人话标签 ----------

    private static void buildLabels(Item it, Result r) {
        long pct = Math.round(r.percent);
        if (Item.TYPE_DAILY.equals(it.type)) {
            r.remainingLabel = "约剩 " + fmtNum(r.remaining) + it.unit + "（" + pct + "%）";
            r.dailyLabel = "日均约 " + fmtNum(r.daily) + it.unit;
            r.finishLabel = r.expectedFinish > 0
                    ? "预计 " + fmtDate(r.expectedFinish) + " 用完" : "";
            r.lowChip = "即将耗尽，请尽快补货";
        } else if (Item.TYPE_PERIODIC.equals(it.type)) {
            long daysLeft = Math.round(r.remaining);
            r.remainingLabel = daysLeft >= 0
                    ? "距建议更换还有 " + daysLeft + " 天（" + pct + "%）"
                    : "已超过建议更换时间 " + (-daysLeft) + " 天";
            r.dailyLabel = "更换周期约 " + replaceCycleDays(it) + " 天";
            r.finishLabel = r.expectedFinish > 0
                    ? "建议 " + fmtDate(r.expectedFinish) + " 前更换" : "";
            r.lowChip = "接近建议更换时间";
        } else if (r.usesMode) {
            r.remainingLabel = "约剩 " + fmtNum(r.remaining) + " 次可用 / 磨损约 "
                    + Math.round(100 - r.percent) + "%";
            r.dailyLabel = "每周约用 " + fmtNum(usesPerWeek(it)) + " 次";
            r.finishLabel = r.expectedFinish > 0
                    ? "预计 " + fmtDate(r.expectedFinish) + " 磨损到需更换" : "";
            r.lowChip = "磨损较高，建议保养或更换";
        } else if (Item.TYPE_ELECTRONIC.equals(it.type)) {
            r.remainingLabel = "剩余寿命约 " + pct + "%，约还能用 " + fmtYears(r.remaining);
            r.dailyLabel = "日均损耗约 " + fmtSmallPercent(r.daily) + "%";
            r.finishLabel = r.expectedFinish > 0
                    ? "预计 " + fmtDate(r.expectedFinish) + " 左右考虑维修/换新" : "";
            r.lowChip = "剩余寿命较低";
        } else if (Item.TYPE_SLOW.equals(it.type)) {
            r.remainingLabel = "磨损约 " + Math.round(100 - r.percent)
                    + "%，约还能用 " + fmtYears(r.remaining);
            r.dailyLabel = "日均损耗约 " + fmtSmallPercent(r.daily) + "%";
            r.finishLabel = r.expectedFinish > 0
                    ? "预计 " + fmtDate(r.expectedFinish) + " 左右考虑保养/更换" : "";
            r.lowChip = "磨损较高，建议保养或更换";
        } else {
            r.remainingLabel = "剩余寿命约 " + pct + "%，约还能用 " + fmtYears(r.remaining);
            r.dailyLabel = "日均损耗约 " + fmtSmallPercent(r.daily) + "%";
            r.finishLabel = r.expectedFinish > 0
                    ? "预计 " + fmtDate(r.expectedFinish) + " 左右到期" : "";
            r.lowChip = "剩余寿命较低";
        }
    }

    /** 低剩余通知文案（按类型分型；填了购买来源时带上「当初在哪里买的」）。 */
    public static String notifyText(Item it, Result r) {
        long pct = Math.round(r.percent);
        String text;
        if (Item.TYPE_DAILY.equals(it.type)) {
            text = it.name + " 即将耗尽，请尽快补货（估算剩余约 "
                    + fmtNum(r.remaining) + it.unit + "，" + pct + "%）";
        } else if (Item.TYPE_ELECTRONIC.equals(it.type)) {
            text = it.name + " 剩余寿命较低（约 " + pct + "%，约还能用 " + fmtYears(r.remaining)
                    + "），建议备份数据并考虑维修/换新";
        } else if (Item.TYPE_SLOW.equals(it.type)) {
            text = it.name + " 磨损较高（剩余约 " + pct + "%），建议保养或考虑更换";
        } else if (Item.TYPE_PERIODIC.equals(it.type)) {
            long daysLeft = Math.round(r.remaining);
            text = daysLeft >= 0
                    ? it.name + " 已接近建议更换时间（还剩约 " + daysLeft + " 天）"
                    : it.name + " 已超过建议更换时间 " + (-daysLeft) + " 天，请尽快更换";
        } else {
            text = it.name + " 剩余寿命较低（约 " + pct + "%，约还能用 " + fmtYears(r.remaining)
                    + "），建议考虑更换";
        }
        String source = it.purchaseSourceText();
        if (!source.isEmpty()) {
            text += "（当初在" + source + "购买）";
        }
        return text;
    }

    public static double clamp(double v, double lo, double hi) {
        if (Double.isNaN(v)) return lo;
        return Math.max(lo, Math.min(hi, v));
    }

    public static String fmtNum(double v) {
        if (Math.abs(v - Math.round(v)) < 0.005) return String.valueOf(Math.round(v));
        if (Math.abs(v) < 1) return trim(String.format(Locale.US, "%.2f", v));
        if (Math.abs(v) < 10) return trim(String.format(Locale.US, "%.1f", v));
        return String.valueOf(Math.round(v));
    }

    /** 很小的百分比不要四舍五入成 0：0.055% 显示为 0.055，0.005 显示为 0.005。 */
    public static String fmtSmallPercent(double v) {
        if (v <= 0) return "0";
        if (v >= 1) return fmtNum(v);
        if (v >= 0.1) return trim(String.format(Locale.US, "%.2f", v));
        if (v >= 0.01) return trim(String.format(Locale.US, "%.3f", v));
        return trim(String.format(Locale.US, "%.4f", v));
    }

    public static String fmtYears(double years) {
        if (years <= 0) return "0 年";
        if (years < 1) return Math.max(1, Math.round(years * 12)) + " 个月";
        return trim(String.format(Locale.US, "%.1f", years)) + " 年";
    }

    private static String trim(String s) {
        while (s.contains(".") && s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    public static String fmtDate(long millis) {
        if (millis <= 0) return "—";
        return new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date(millis));
    }

    /** 已使用时长的人话表达：长寿命物品显示「已使用约 2.1 年」。 */
    public static String ageLabel(Item it, Result r) {
        if (it.isLongLived() && r.daysSincePurchase >= 365) {
            return "已使用约 " + trim(String.format(Locale.US, "%.1f",
                    r.daysSincePurchase / 365.0)) + " 年";
        }
        return "已购买 " + r.daysSincePurchase + " 天";
    }
}
