package com.itemreminder.app;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    public static final String FORMAT_ANTHROPIC = "anthropic";
    public static final String FORMAT_CHAT = "chat_completions";
    public static final String FORMAT_RESPONSES = "responses";
    public static final String[] FORMATS = {FORMAT_ANTHROPIC, FORMAT_CHAT, FORMAT_RESPONSES};
    public static final String[] FORMAT_LABELS = {"anthropic", "chat completions", "responses"};

    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public String provider() { return sp.getString("ai_provider", ""); }
    public String baseUrl() { return sp.getString("ai_base_url", ""); }
    public String format() { return sp.getString("ai_format", FORMAT_CHAT); }
    public String model() { return sp.getString("ai_model", ""); }
    public String apiKey() { return Crypto.decrypt(sp.getString("ai_api_key_enc", "")); }
    public boolean hasApiKey() { return !sp.getString("ai_api_key_enc", "").isEmpty(); }

    public boolean aiConfigured() {
        return !baseUrl().trim().isEmpty() && !model().trim().isEmpty() && !apiKey().isEmpty();
    }

    public void saveAi(String provider, String baseUrl, String format, String apiKey, String model) {
        SharedPreferences.Editor e = sp.edit();
        e.putString("ai_provider", provider.trim());
        e.putString("ai_base_url", baseUrl.trim());
        e.putString("ai_format", format);
        e.putString("ai_model", model.trim());
        if (apiKey != null && !apiKey.isEmpty()) {
            e.putString("ai_api_key_enc", Crypto.encrypt(apiKey.trim()));
        }
        e.apply();
    }

    public void clearAi() {
        sp.edit().remove("ai_provider").remove("ai_base_url").remove("ai_format")
                .remove("ai_model").remove("ai_api_key_enc").apply();
    }

    public int checkHour() { return sp.getInt("check_hour", 19); }
    public int checkMinute() { return sp.getInt("check_minute", 0); }
    public void setCheckTime(int h, int m) {
        sp.edit().putInt("check_hour", h).putInt("check_minute", m).apply();
    }

    public double thresholdPercent() {
        return Double.longBitsToDouble(sp.getLong("threshold_percent",
                Double.doubleToLongBits(15.0)));
    }
    public void setThresholdPercent(double v) {
        sp.edit().putLong("threshold_percent", Double.doubleToLongBits(v)).apply();
    }

    public long lastCheckAt() { return sp.getLong("last_check_at", 0); }
    public String lastCheckSummary() { return sp.getString("last_check_summary", ""); }
    public void setLastCheck(long at, String summary) {
        sp.edit().putLong("last_check_at", at).putString("last_check_summary", summary).apply();
    }

    public static String formatLabel(String format) {
        for (int i = 0; i < FORMATS.length; i++) {
            if (FORMATS[i].equals(format)) return FORMAT_LABELS[i];
        }
        return format == null ? "" : format;
    }
}
