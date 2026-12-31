package com.itemreminder.app;

public class Item {
    // 商品类型
    public static final String TYPE_DAILY = "daily";         // 日常消耗品
    public static final String TYPE_ELECTRONIC = "electronic"; // 电子设备
    public static final String TYPE_SLOW = "slow_wear";      // 慢磨损/收藏用品
    public static final String TYPE_PERIODIC = "periodic";   // 周期更换品
    public static final String TYPE_OTHER = "other_long";    // 其他长期物品

    public static final String[] TYPES =
            {TYPE_DAILY, TYPE_ELECTRONIC, TYPE_SLOW, TYPE_PERIODIC, TYPE_OTHER};
    public static final String[] TYPE_LABELS =
            {"日常消耗品", "电子设备", "慢磨损/收藏用品", "周期更换品", "其他长期物品"};

    public long id;
    public String name = "";
    public String type = TYPE_DAILY;
    public String photoPath = "";
    public double specAmount;
    public String unit = "ml";
    public long purchaseDate; // millis, local midnight-ish
    public String purchaseSource = ""; // 购买来源（选填，如京东自营/楼下超市），补货提醒用
    public String purchaseUrl = ""; // 购买链接（选填），补货时一键打开
    public int people = 1;
    public String note = "";
    public double manualDaily; // 0 = unset, 日常消耗品的日均消耗
    // 手动校正：日常消耗品=剩余量；电子/其他长期=剩余百分比；慢磨损=剩余次数（按次数模式）
    // 或剩余百分比（按年限模式）；周期更换=剩余天数。-1 = unset
    public double correctionAmount = -1;
    public long correctionDate;
    public int status; // 0 active, 1 finished
    public double aiDaily; // 日常消耗品：AI 日均消耗（同规格单位）
    public double aiRemaining = -1; // 日常消耗品：AI 剩余量；慢磨损：AI 剩余次数（可空 -1）
    public double aiPercent = -1; // AI 剩余百分比 0..100，-1 = unset
    public double aiDailyWearPercent; // 长寿命物品：AI 日均寿命损耗 %/天
    public String aiRemainingLabel = ""; // 如「约2.3年」「约800次」
    public long aiEndDate; // AI 预计用完/到期日期 millis，0 = unset
    public String aiAction = ""; // 补货/保养/维修/换新/更换 等建议
    public String aiReason = "";
    public long aiCheckedAt;
    public String estimateSource = "local"; // local / ai / manual
    public long createdAt;
    public long updatedAt;

    // 长寿命物品字段（0 / -1 / 空 = 未填，用本地规则默认值）
    public double expectedLifeYears; // 预计使用寿命（年）
    public String usageIntensity = "normal"; // light / normal / heavy
    public double batteryHealth = -1; // 电池健康度 %，-1 = 未填
    public long warrantyDate; // 保修到期日 millis，0 = 未填
    public double totalUses; // 慢磨损：预计总可用次数
    public double usesPerWeek; // 慢磨损：使用频率（次/周）
    public int replaceCycleDays; // 周期更换：建议更换周期（天）
    public long lastNotifiedAt; // 上次低剩余通知时间（冷却用）

    /** 购买来源去空白后的文本，空字符串表示未填。 */
    public String purchaseSourceText() {
        return purchaseSource == null ? "" : purchaseSource.trim();
    }

    /**
     * 把用户填的购买链接规范化为可打开的 http(s) URL。
     * 没写协议前缀时自动补 https://；空白或明显不是链接（如纯中文、无域名）
     * 时返回 null，调用方应提示用户检查，而不是拦截保存。
     */
    public static String normalizePurchaseUrl(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty()) return null;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) return null;
        }
        String lower = s.toLowerCase(java.util.Locale.US);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            if (s.contains("://")) return null; // 其他协议不直接打开
            s = "https://" + s;
            lower = s.toLowerCase(java.util.Locale.US);
        }
        String rest = s.substring(lower.startsWith("https://") ? 8 : 7);
        if (rest.isEmpty()) return null;
        int cut = rest.length();
        for (char sep : new char[]{'/', '?', '#', ':'}) {
            int idx = rest.indexOf(sep);
            if (idx >= 0 && idx < cut) cut = idx;
        }
        String host = rest.substring(0, cut).toLowerCase(java.util.Locale.US);
        if (host.isEmpty()) return null;
        if (!"localhost".equals(host) && !host.contains(".")) return null;
        if (host.startsWith(".") || host.endsWith(".") || host.contains("..")) return null;
        for (int i = 0; i < host.length(); i++) {
            char ch = host.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')
                    || ch == '-' || ch == '.' || ch > 127; // 允许中文域名
            if (!ok) return null;
        }
        return s;
    }

    public boolean isLongLived() {
        return !TYPE_DAILY.equals(type);
    }

    public String typeLabel() {
        return labelOf(type);
    }

    public static String labelOf(String type) {
        for (int i = 0; i < TYPES.length; i++) {
            if (TYPES[i].equals(type)) return TYPE_LABELS[i];
        }
        return TYPE_LABELS[0];
    }

    public static int indexOfType(String type) {
        for (int i = 0; i < TYPES.length; i++) {
            if (TYPES[i].equals(type)) return i;
        }
        return 0;
    }

    /** 低剩余通知冷却天数：日常消耗品 3 天，周期更换 7 天，长寿命物品 30 天。 */
    public int notifyCooldownDays() {
        if (TYPE_DAILY.equals(type)) return 3;
        if (TYPE_PERIODIC.equals(type)) return 7;
        return 30;
    }

    public String intensityLabel() {
        if ("light".equals(usageIntensity)) return "轻度";
        if ("heavy".equals(usageIntensity)) return "重度";
        return "正常";
    }

    /** 根据名称关键词推断商品类型（用户可在表单里改）。顺序：周期更换 > 电子 > 慢磨损 > 日常。 */
    public static String inferType(String name) {
        String n = name == null ? "" : name.toLowerCase(java.util.Locale.US);
        if (containsAny(n, "滤芯", "滤网", "牙刷头", "电动牙刷头", "隐形眼镜", "美瞳",
                "净水器滤", "空调滤", "滤水", "替换头", "刀头", "滤棉", "净化器滤")) {
            return TYPE_PERIODIC;
        }
        if (containsAny(n, "ipad", "平板", "手机", "iphone", "电脑", "笔记本", "macbook",
                "耳机", "airpods", "手表", "watch", "相机", "游戏机", "switch", "ps5", "ps4",
                "xbox", "键盘", "鼠标", "充电宝", "音箱", "电视", "显示器", "无人机",
                "kindle", "阅读器", "投影仪", "路由器", "打印机", "电纸书")) {
            return TYPE_ELECTRONIC;
        }
        if (containsAny(n, "塔罗", "扑克", "桌游", "乐器", "吉他", "钢琴", "小提琴", "尤克里里",
                "书籍", "图书", "小说", "漫画", "衣", "羽绒服", "外套", "裤", "裙", "衬衫",
                "毛衣", "卫衣", "T恤", "大衣", "夹克", "袜子", "鞋", "包", "工具", "家具", "沙发",
                "桌椅", "椅子", "桌子", "床垫", "玩具", "手办", "模型", "眼镜框", "墨镜",
                "手表带", "行李箱", "背包", "钱包", "皮带", "帽子", "围巾", "手套")) {
            return TYPE_SLOW;
        }
        // 日常消耗品关键词与未知名称都归日常消耗品（兼容旧数据，用户可改类型）
        return TYPE_DAILY;
    }

    static boolean containsAny(String s, String... keys) {
        for (String k : keys) if (s.contains(k)) return true;
        return false;
    }
}
