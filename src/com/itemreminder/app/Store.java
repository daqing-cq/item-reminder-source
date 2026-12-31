package com.itemreminder.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class Store extends SQLiteOpenHelper {
    private static Store instance;

    public static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private Store(Context c) { super(c, "item_reminder.db", null, 3); }

    private static final String CREATE_SQL =
            "CREATE TABLE items(" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT," +
            "name TEXT NOT NULL, photo_path TEXT, spec_amount REAL NOT NULL, unit TEXT NOT NULL," +
            "purchase_date INTEGER NOT NULL, people INTEGER NOT NULL DEFAULT 1, note TEXT," +
            "manual_daily REAL NOT NULL DEFAULT 0, correction_amount REAL NOT NULL DEFAULT -1," +
            "correction_date INTEGER NOT NULL DEFAULT 0, status INTEGER NOT NULL DEFAULT 0," +
            "ai_daily REAL NOT NULL DEFAULT 0, ai_remaining REAL NOT NULL DEFAULT -1," +
            "ai_reason TEXT, ai_checked_at INTEGER NOT NULL DEFAULT 0," +
            "estimate_source TEXT NOT NULL DEFAULT 'local'," +
            "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL," +
            // v2: 商品类型与长寿命物品字段
            "type TEXT NOT NULL DEFAULT 'daily'," +
            "expected_life_years REAL NOT NULL DEFAULT 0," +
            "usage_intensity TEXT NOT NULL DEFAULT 'normal'," +
            "battery_health REAL NOT NULL DEFAULT -1," +
            "warranty_date INTEGER NOT NULL DEFAULT 0," +
            "total_uses REAL NOT NULL DEFAULT 0," +
            "uses_per_week REAL NOT NULL DEFAULT 0," +
            "replace_cycle_days INTEGER NOT NULL DEFAULT 0," +
            "last_notified_at INTEGER NOT NULL DEFAULT 0," +
            "ai_percent REAL NOT NULL DEFAULT -1," +
            "ai_daily_wear_percent REAL NOT NULL DEFAULT 0," +
            "ai_remaining_label TEXT," +
            "ai_end_date INTEGER NOT NULL DEFAULT 0," +
            "ai_action TEXT," +
            // v3: 购买来源与购买链接（选填，补货提醒用，不发给 AI）
            "purchase_source TEXT NOT NULL DEFAULT ''," +
            "purchase_url TEXT NOT NULL DEFAULT '')";

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_SQL);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        if (oldV < 2) {
            // v1 -> v2：新增列给默认值，保留已有物品/照片；老物品按名称推断类型。
            String[] alters = {
                "ALTER TABLE items ADD COLUMN type TEXT NOT NULL DEFAULT 'daily'",
                "ALTER TABLE items ADD COLUMN expected_life_years REAL NOT NULL DEFAULT 0",
                "ALTER TABLE items ADD COLUMN usage_intensity TEXT NOT NULL DEFAULT 'normal'",
                "ALTER TABLE items ADD COLUMN battery_health REAL NOT NULL DEFAULT -1",
                "ALTER TABLE items ADD COLUMN warranty_date INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE items ADD COLUMN total_uses REAL NOT NULL DEFAULT 0",
                "ALTER TABLE items ADD COLUMN uses_per_week REAL NOT NULL DEFAULT 0",
                "ALTER TABLE items ADD COLUMN replace_cycle_days INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE items ADD COLUMN last_notified_at INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE items ADD COLUMN ai_percent REAL NOT NULL DEFAULT -1",
                "ALTER TABLE items ADD COLUMN ai_daily_wear_percent REAL NOT NULL DEFAULT 0",
                "ALTER TABLE items ADD COLUMN ai_remaining_label TEXT",
                "ALTER TABLE items ADD COLUMN ai_end_date INTEGER NOT NULL DEFAULT 0",
                "ALTER TABLE items ADD COLUMN ai_action TEXT",
            };
            for (String sql : alters) db.execSQL(sql);
            Cursor c = db.query("items", new String[]{"id", "name"}, null, null, null, null, null);
            try {
                while (c.moveToNext()) {
                    ContentValues v = new ContentValues();
                    v.put("type", Item.inferType(c.getString(1)));
                    db.update("items", v, "id=?", new String[]{String.valueOf(c.getLong(0))});
                }
            } finally { c.close(); }
        }
        if (oldV < 3) {
            // v2 -> v3：购买来源/链接两列默认空字符串，已有物品与设置原样保留。
            db.execSQL("ALTER TABLE items ADD COLUMN purchase_source TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE items ADD COLUMN purchase_url TEXT NOT NULL DEFAULT ''");
        }
    }

    private ContentValues values(Item it) {
        ContentValues v = new ContentValues();
        v.put("name", it.name);
        v.put("photo_path", it.photoPath);
        v.put("spec_amount", it.specAmount);
        v.put("unit", it.unit);
        v.put("purchase_date", it.purchaseDate);
        v.put("people", Math.max(1, it.people));
        v.put("note", it.note);
        v.put("manual_daily", it.manualDaily);
        v.put("correction_amount", it.correctionAmount);
        v.put("correction_date", it.correctionDate);
        v.put("status", it.status);
        v.put("ai_daily", it.aiDaily);
        v.put("ai_remaining", it.aiRemaining);
        v.put("ai_reason", it.aiReason);
        v.put("ai_checked_at", it.aiCheckedAt);
        v.put("estimate_source", it.estimateSource);
        v.put("created_at", it.createdAt);
        v.put("updated_at", it.updatedAt);
        v.put("type", it.type == null ? Item.TYPE_DAILY : it.type);
        v.put("expected_life_years", it.expectedLifeYears);
        v.put("usage_intensity", it.usageIntensity == null ? "normal" : it.usageIntensity);
        v.put("battery_health", it.batteryHealth);
        v.put("warranty_date", it.warrantyDate);
        v.put("total_uses", it.totalUses);
        v.put("uses_per_week", it.usesPerWeek);
        v.put("replace_cycle_days", it.replaceCycleDays);
        v.put("last_notified_at", it.lastNotifiedAt);
        v.put("ai_percent", it.aiPercent);
        v.put("ai_daily_wear_percent", it.aiDailyWearPercent);
        v.put("ai_remaining_label", it.aiRemainingLabel);
        v.put("ai_end_date", it.aiEndDate);
        v.put("ai_action", it.aiAction);
        v.put("purchase_source", it.purchaseSource == null ? "" : it.purchaseSource);
        v.put("purchase_url", it.purchaseUrl == null ? "" : it.purchaseUrl);
        return v;
    }

    public long save(Item it) {
        SQLiteDatabase db = getWritableDatabase();
        it.updatedAt = System.currentTimeMillis();
        if (it.id <= 0) {
            it.createdAt = it.updatedAt;
            it.id = db.insert("items", null, values(it));
        } else {
            db.update("items", values(it), "id=?", new String[]{String.valueOf(it.id)});
        }
        return it.id;
    }

    public void delete(long id) {
        getWritableDatabase().delete("items", "id=?", new String[]{String.valueOf(id)});
    }

    private Item fromCursor(Cursor c) {
        Item it = new Item();
        it.id = c.getLong(c.getColumnIndexOrThrow("id"));
        it.name = c.getString(c.getColumnIndexOrThrow("name"));
        it.photoPath = c.getString(c.getColumnIndexOrThrow("photo_path"));
        if (it.photoPath == null) it.photoPath = "";
        it.specAmount = c.getDouble(c.getColumnIndexOrThrow("spec_amount"));
        it.unit = c.getString(c.getColumnIndexOrThrow("unit"));
        it.purchaseDate = c.getLong(c.getColumnIndexOrThrow("purchase_date"));
        it.people = c.getInt(c.getColumnIndexOrThrow("people"));
        it.note = c.getString(c.getColumnIndexOrThrow("note"));
        if (it.note == null) it.note = "";
        it.manualDaily = c.getDouble(c.getColumnIndexOrThrow("manual_daily"));
        it.correctionAmount = c.getDouble(c.getColumnIndexOrThrow("correction_amount"));
        it.correctionDate = c.getLong(c.getColumnIndexOrThrow("correction_date"));
        it.status = c.getInt(c.getColumnIndexOrThrow("status"));
        it.aiDaily = c.getDouble(c.getColumnIndexOrThrow("ai_daily"));
        it.aiRemaining = c.getDouble(c.getColumnIndexOrThrow("ai_remaining"));
        it.aiReason = c.getString(c.getColumnIndexOrThrow("ai_reason"));
        if (it.aiReason == null) it.aiReason = "";
        it.aiCheckedAt = c.getLong(c.getColumnIndexOrThrow("ai_checked_at"));
        it.estimateSource = c.getString(c.getColumnIndexOrThrow("estimate_source"));
        if (it.estimateSource == null) it.estimateSource = "local";
        it.createdAt = c.getLong(c.getColumnIndexOrThrow("created_at"));
        it.updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"));
        it.type = optString(c, "type", Item.TYPE_DAILY);
        if (it.type.isEmpty()) it.type = Item.TYPE_DAILY;
        it.expectedLifeYears = optDouble(c, "expected_life_years", 0);
        it.usageIntensity = optString(c, "usage_intensity", "normal");
        if (it.usageIntensity.isEmpty()) it.usageIntensity = "normal";
        it.batteryHealth = optDouble(c, "battery_health", -1);
        it.warrantyDate = optLong(c, "warranty_date", 0);
        it.totalUses = optDouble(c, "total_uses", 0);
        it.usesPerWeek = optDouble(c, "uses_per_week", 0);
        it.replaceCycleDays = (int) optLong(c, "replace_cycle_days", 0);
        it.lastNotifiedAt = optLong(c, "last_notified_at", 0);
        it.aiPercent = optDouble(c, "ai_percent", -1);
        it.aiDailyWearPercent = optDouble(c, "ai_daily_wear_percent", 0);
        it.aiRemainingLabel = optString(c, "ai_remaining_label", "");
        it.aiEndDate = optLong(c, "ai_end_date", 0);
        it.aiAction = optString(c, "ai_action", "");
        it.purchaseSource = optString(c, "purchase_source", "");
        it.purchaseUrl = optString(c, "purchase_url", "");
        return it;
    }

    public List<Item> listAll() {
        List<Item> out = new ArrayList<Item>();
        Cursor c = getReadableDatabase().query("items", null, null, null, null, null,
                "status ASC, purchase_date ASC, id ASC");
        try { while (c.moveToNext()) out.add(fromCursor(c)); } finally { c.close(); }
        return out;
    }

    public List<Item> listActive() {
        List<Item> out = new ArrayList<Item>();
        Cursor c = getReadableDatabase().query("items", null, "status=0", null, null, null,
                "purchase_date ASC, id ASC");
        try { while (c.moveToNext()) out.add(fromCursor(c)); } finally { c.close(); }
        return out;
    }

    public Item getById(long id) {
        Cursor c = getReadableDatabase().query("items", null, "id=?",
                new String[]{String.valueOf(id)}, null, null, null);
        try { return c.moveToFirst() ? fromCursor(c) : null; } finally { c.close(); }
    }

    private static String optString(Cursor c, String col, String def) {
        int i = c.getColumnIndex(col);
        if (i < 0) return def;
        String v = c.getString(i);
        return v == null ? def : v;
    }

    private static double optDouble(Cursor c, String col, double def) {
        int i = c.getColumnIndex(col);
        return i < 0 ? def : c.getDouble(i);
    }

    private static long optLong(Cursor c, String col, long def) {
        int i = c.getColumnIndex(col);
        return i < 0 ? def : c.getLong(i);
    }
}
