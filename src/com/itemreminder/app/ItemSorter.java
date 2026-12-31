package com.itemreminder.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 列表分组排序（1.3）：低于规定量（提醒阈值）的物品置顶、红框提醒。
 *
 * 分组规则（所有商品类型统一，按统一剩余百分比判断）：
 *   第 0 组（置顶）：使用中且剩余百分比 < 阈值，组内按剩余百分比升序，
 *                    百分比相同按预计用完日期早的在前（未知日期垫后）。
 *   第 1 组：使用中且剩余百分比 >= 阈值，按剩余百分比升序（同上 tie-break）。
 *   第 2 组：已用完/退役，永远在最下面（即使剩余 0% 也不置顶）。
 *
 * 纯 Java 实现（不依赖 Android），方便 JVM 逻辑自检。
 */
public class ItemSorter {

    /** 分组编号：0=置顶（低于阈值），1=正常使用中，2=已用完/退役。 */
    public static int groupOf(Item it, double percent, double threshold) {
        if (it.status == 1) return 2;
        return percent < threshold ? 0 : 1;
    }

    public static boolean isLow(Item it, double percent, double threshold) {
        return groupOf(it, percent, threshold) == 0;
    }

    /** 置顶组（低于阈值且使用中）的件数。 */
    public static int countLow(List<Item> items, double threshold) {
        int n = 0;
        for (Item it : items) {
            if (isLow(it, Estimator.estimate(it).percent, threshold)) n++;
        }
        return n;
    }

    /**
     * 返回按分组规则排好序的新列表（不修改入参顺序）。
     * 每件物品只估算一次，排序比较时复用缓存结果。
     */
    public static List<Item> sort(List<Item> items, final double threshold) {
        final Map<Item, Estimator.Result> cache = new HashMap<Item, Estimator.Result>();
        for (Item it : items) cache.put(it, Estimator.estimate(it));

        List<Item> sorted = new ArrayList<Item>(items);
        Collections.sort(sorted, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                Estimator.Result ra = cache.get(a);
                Estimator.Result rb = cache.get(b);
                int ga = groupOf(a, ra.percent, threshold);
                int gb = groupOf(b, rb.percent, threshold);
                if (ga != gb) return ga - gb;
                int byPercent = Double.compare(ra.percent, rb.percent);
                if (byPercent != 0) return byPercent;
                long fa = ra.expectedFinish > 0 ? ra.expectedFinish : Long.MAX_VALUE;
                long fb = rb.expectedFinish > 0 ? rb.expectedFinish : Long.MAX_VALUE;
                if (fa != fb) return fa < fb ? -1 : 1;
                // 最后按创建时间稳定排序，避免同值物品顺序跳动
                if (a.createdAt != b.createdAt) return a.createdAt < b.createdAt ? -1 : 1;
                return a.id < b.id ? -1 : (a.id > b.id ? 1 : 0);
            }
        });
        return sorted;
    }
}
