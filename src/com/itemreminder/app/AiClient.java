package com.itemreminder.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class AiClient {

    public static class Config {
        public String provider = "";
        public String baseUrl = "";
        public String format = Prefs.FORMAT_CHAT;
        public String apiKey = "";
        public String model = "";

        public boolean complete() {
            return baseUrl != null && !baseUrl.trim().isEmpty()
                    && model != null && !model.trim().isEmpty()
                    && apiKey != null && !apiKey.trim().isEmpty();
        }
    }

    public static class AiResult {
        public long id;
        public double daily; // 日常消耗品：日均消耗（同规格单位）
        public double remaining; // 剩余量/剩余次数，-1 = AI 未给
        public double percent; // 剩余百分比，-1 = AI 未给
        public double dailyWearPercent; // 长寿命物品：日均寿命损耗 %/天
        public String remainingLabel = ""; // 如「约2.3年」「约800次」
        public long endDate; // 预计用完/到期日期 millis，0 = AI 未给
        public String action = ""; // 补货/保养/维修/换新/更换
        public String reason = "";
    }

    public static class AiException extends Exception {
        public AiException(String msg) { super(msg); }
    }

    public static Config configFrom(Prefs p) {
        Config c = new Config();
        c.provider = p.provider();
        c.baseUrl = p.baseUrl();
        c.format = p.format();
        c.apiKey = p.apiKey();
        c.model = p.model();
        return c;
    }

    /** Resolve the full endpoint, tolerating a base URL that already ends with it. */
    public static String endpoint(String baseUrl, String format) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        String suffix;
        if (Prefs.FORMAT_ANTHROPIC.equals(format)) suffix = "/messages";
        else if (Prefs.FORMAT_RESPONSES.equals(format)) suffix = "/responses";
        else suffix = "/chat/completions";
        String lower = base.toLowerCase(Locale.US);
        if (lower.endsWith(suffix)) return base;
        // User pasted a different full endpoint: strip it before appending ours.
        String[] known = {"/chat/completions", "/responses", "/messages"};
        for (String k : known) {
            if (lower.endsWith(k)) {
                base = base.substring(0, base.length() - k.length());
                break;
            }
        }
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base + suffix;
    }

    /** Send one prompt, return the model's text. Throws AiException with a readable message. */
    public static String chat(Config cfg, String systemPrompt, String userPrompt) throws AiException {
        if (!cfg.complete()) throw new AiException("AI 接口未配置完整（需要 Base URL、API Key 和模型 ID）");
        String url = endpoint(cfg.baseUrl, cfg.format);
        JSONObject body = new JSONObject();
        try {
            body.put("model", cfg.model.trim());
            if (Prefs.FORMAT_ANTHROPIC.equals(cfg.format)) {
                body.put("max_tokens", 2048);
                if (systemPrompt != null && !systemPrompt.isEmpty()) body.put("system", systemPrompt);
                JSONArray msgs = new JSONArray();
                msgs.put(new JSONObject().put("role", "user").put("content", userPrompt));
                body.put("messages", msgs);
            } else if (Prefs.FORMAT_RESPONSES.equals(cfg.format)) {
                String input = (systemPrompt == null || systemPrompt.isEmpty())
                        ? userPrompt : systemPrompt + "\n\n" + userPrompt;
                body.put("input", input);
            } else {
                JSONArray msgs = new JSONArray();
                if (systemPrompt != null && !systemPrompt.isEmpty()) {
                    msgs.put(new JSONObject().put("role", "system").put("content", systemPrompt));
                }
                msgs.put(new JSONObject().put("role", "user").put("content", userPrompt));
                body.put("messages", msgs);
                body.put("temperature", 0.2);
            }
        } catch (Exception e) {
            throw new AiException("构造请求失败：" + e.getMessage());
        }

        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("Accept", "application/json");
            if (Prefs.FORMAT_ANTHROPIC.equals(cfg.format)) {
                conn.setRequestProperty("x-api-key", cfg.apiKey.trim());
                conn.setRequestProperty("anthropic-version", "2023-06-01");
            } else {
                conn.setRequestProperty("Authorization", "Bearer " + cfg.apiKey.trim());
            }
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.close();

            int code = conn.getResponseCode();
            String text = readAll(code >= 200 && code < 300
                    ? conn.getInputStream() : conn.getErrorStream());
            if (code < 200 || code >= 300) {
                throw new AiException("HTTP " + code + "：" + briefError(text));
            }
            return extractText(cfg.format, text);
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            String msg = e.getMessage();
            throw new AiException("网络请求失败" + (msg == null ? "" : "：" + msg));
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        char[] buf = new char[4096];
        int n;
        while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        r.close();
        return sb.toString();
    }

    private static String briefError(String text) {
        if (text == null || text.trim().isEmpty()) return "服务器无响应内容";
        try {
            JSONObject o = new JSONObject(text);
            JSONObject err = o.optJSONObject("error");
            if (err != null) {
                String m = err.optString("message", "");
                if (!m.isEmpty()) return truncate(m);
                String t = err.optString("type", "");
                if (!t.isEmpty()) return truncate(t);
            }
            String m = o.optString("message", "");
            if (!m.isEmpty()) return truncate(m);
        } catch (Exception ignored) { }
        return truncate(text.trim());
    }

    private static String truncate(String s) {
        s = s.replaceAll("\\s+", " ");
        return s.length() > 200 ? s.substring(0, 200) + "…" : s;
    }

    static String extractText(String format, String responseJson) throws AiException {
        try {
            JSONObject o = new JSONObject(responseJson);
            if (Prefs.FORMAT_ANTHROPIC.equals(format)) {
                JSONArray content = o.optJSONArray("content");
                if (content != null) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < content.length(); i++) {
                        JSONObject part = content.optJSONObject(i);
                        if (part != null && "text".equals(part.optString("type"))) {
                            sb.append(part.optString("text", ""));
                        }
                    }
                    if (sb.length() > 0) return sb.toString();
                }
            } else if (Prefs.FORMAT_RESPONSES.equals(format)) {
                String direct = o.optString("output_text", "");
                if (!direct.isEmpty()) return direct;
                JSONArray output = o.optJSONArray("output");
                if (output != null) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < output.length(); i++) {
                        JSONObject item = output.optJSONObject(i);
                        if (item == null) continue;
                        JSONArray content = item.optJSONArray("content");
                        if (content == null) continue;
                        for (int j = 0; j < content.length(); j++) {
                            JSONObject part = content.optJSONObject(j);
                            if (part != null) {
                                String t = part.optString("text", "");
                                if (!t.isEmpty()) sb.append(t);
                            }
                        }
                    }
                    if (sb.length() > 0) return sb.toString();
                }
            } else {
                JSONArray choices = o.optJSONArray("choices");
                if (choices != null && choices.length() > 0) {
                    JSONObject first = choices.optJSONObject(0);
                    if (first != null) {
                        JSONObject msg = first.optJSONObject("message");
                        if (msg != null) {
                            Object content = msg.opt("content");
                            if (content instanceof String && !((String) content).isEmpty()) {
                                return (String) content;
                            }
                            if (content instanceof JSONArray) {
                                StringBuilder sb = new StringBuilder();
                                JSONArray arr = (JSONArray) content;
                                for (int i = 0; i < arr.length(); i++) {
                                    JSONObject part = arr.optJSONObject(i);
                                    if (part != null) sb.append(part.optString("text", ""));
                                }
                                if (sb.length() > 0) return sb.toString();
                            }
                        }
                        String t = first.optString("text", "");
                        if (!t.isEmpty()) return t;
                    }
                }
            }
        } catch (Exception e) {
            throw new AiException("解析 AI 响应失败：" + truncate(responseJson == null ? "" : responseJson));
        }
        throw new AiException("AI 响应中没有可用的文本内容");
    }

    /** Ask the AI to estimate every active item. Returns parsed results. */
    public static List<AiResult> checkItems(Config cfg, List<Item> items) throws AiException {
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        sb.append("以下是用户记录的物品列表，包含日常消耗品和能使用很久的长寿命物品，")
          .append("请逐件按其商品类型估算当前剩余百分比和预计用完/到期时间。\n");
        sb.append("必须遵守的分型规则：\n");
        sb.append("1. 日常消耗品（牙膏、香水、药品等）：按规格数量消耗估算日均消耗和剩余量，")
          .append("考虑品类正常用量、使用人数与习惯备注；备注写了具体用法（如每天几片）时优先按备注。\n");
        sb.append("2. 电子设备（iPad、手机、电脑、耳机等）：不要按 ml/g 等数量消耗估算。")
          .append("综合已使用年限、预计使用寿命、电池健康度与老化、性能与系统/软件支持周期、")
          .append("使用强度（轻度/正常/重度），估算剩余寿命百分比和约还能用几年。")
          .append("参考量级：手机约3-4年、iPad/平板约4-5年、笔记本约5年、耳机约2-3年、")
          .append("智能手表约3年、相机约6年；重度使用应缩短。\n");
        sb.append("3. 慢磨损/收藏用品（塔罗牌、扑克、桌游、衣物、书籍等）：按使用次数磨损")
          .append("或年限老化估算。塔罗牌的「78张」只是规格信息，不会一张张减少，")
          .append("剩余应表达为剩余可用次数或磨损程度；考虑使用频率（次/周）和保存条件")
          .append("（如是否有牌套、存放环境、是否每天洗牌）。\n");
        sb.append("4. 周期更换品（滤芯、牙刷头、隐形眼镜等）：按建议更换周期倒计时，")
          .append("剩余百分比 = 距建议更换天数 / 更换周期天数。\n");
        sb.append("5. 其他长期物品：按预计寿命（年）与使用强度估算剩余寿命。\n\n");
        // 注意：购买来源与购买链接是隐私信息、估算也不需要，绝不拼进 prompt。
        for (Item it : items) {
            Estimator.Result cur = Estimator.estimate(it, now);
            sb.append("- id=").append(it.id)
              .append("，名称=").append(it.name)
              .append("，商品类型=").append(it.typeLabel());
            if (it.specAmount > 0) {
                sb.append("，规格=").append(Estimator.fmtNum(it.specAmount)).append(it.unit);
            }
            sb.append("，购买日期=").append(Estimator.fmtDate(it.purchaseDate))
              .append("，距今购买天数=").append(cur.daysSincePurchase);
            if (Item.TYPE_DAILY.equals(it.type)) {
                sb.append("，使用人数=").append(Math.max(1, it.people));
                if (it.manualDaily > 0) {
                    sb.append("，用户填写的日均消耗=")
                      .append(Estimator.fmtNum(it.manualDaily)).append(it.unit);
                }
            } else if (Item.TYPE_PERIODIC.equals(it.type)) {
                sb.append("，建议更换周期=").append(Estimator.replaceCycleDays(it)).append("天");
            } else {
                sb.append("，预计使用寿命=").append(Estimator.fmtNum(Estimator.lifeYears(it)))
                  .append("年，使用强度=").append(it.intensityLabel());
                if (Item.TYPE_ELECTRONIC.equals(it.type)) {
                    if (it.batteryHealth >= 0) {
                        sb.append("，电池健康度=").append(Estimator.fmtNum(it.batteryHealth)).append("%");
                    }
                    if (it.warrantyDate > 0) {
                        sb.append("，保修到期日=").append(Estimator.fmtDate(it.warrantyDate));
                    }
                }
                if (Item.TYPE_SLOW.equals(it.type) && Estimator.slowUsesMode(it)) {
                    sb.append("，预计总可用次数=").append(Estimator.fmtNum(Estimator.totalUses(it)))
                      .append("次，使用频率=每周").append(Estimator.fmtNum(Estimator.usesPerWeek(it)))
                      .append("次");
                }
            }
            if (it.note != null && !it.note.trim().isEmpty()) {
                sb.append("，使用习惯备注=").append(it.note.trim());
            }
            if (it.correctionAmount >= 0) {
                sb.append("，用户在").append(Estimator.fmtDate(it.correctionDate))
                  .append("手动校正过剩余（校正值=").append(Estimator.fmtNum(it.correctionAmount))
                  .append("，日常消耗品为剩余量、长寿命为剩余百分比或剩余次数、周期更换为剩余天数）");
            }
            sb.append("，当前本地估算=").append(cur.remainingLabel).append("\n");
        }
        sb.append("\n只返回一个 JSON 数组，不要任何解释文字，不要 markdown 代码块。");
        sb.append("数组每项格式：{\"id\":数字,\"remaining_percent\":数字,")
          .append("\"remaining_amount\":数字或null,\"remaining_label\":\"如约2.3年/约800次/约45g\",")
          .append("\"daily_consumption\":数字,\"daily_wear_percent\":数字,")
          .append("\"estimated_end_date\":\"yyyy-MM-dd\",\"action\":\"补货/保养/维修/换新/更换/无需处理\",")
          .append("\"reason\":\"简短中文理由\"}。");
        sb.append("remaining_percent 为 0-100；日常消耗品的 daily_consumption 与 remaining_amount ")
          .append("单位必须与规格单位一致、remaining_amount 不超过规格总量；")
          .append("慢磨损按次数时 remaining_amount 为剩余可用次数；")
          .append("电子设备/其他长期物品 remaining_amount 可为 null，daily_wear_percent 为日均寿命损耗百分比")
          .append("（可以是很小的数，如 0.055，不要四舍五入成 0）；reason 不超过 40 个字。");

        String reply = chat(cfg,
                "你是一个严谨的家庭物品剩余寿命估算助手，懂日常消耗品用量，也懂电子设备、"
                        + "塔罗牌等长寿命物品的磨损规律，只输出 JSON。",
                sb.toString());
        return parseResults(reply);
    }

    static List<AiResult> parseResults(String reply) throws AiException {
        String s = reply == null ? "" : reply.trim();
        // Tolerate markdown code fences.
        if (s.startsWith("```")) {
            int firstNl = s.indexOf('\n');
            if (firstNl >= 0) s = s.substring(firstNl + 1);
            if (s.endsWith("```")) s = s.substring(0, s.length() - 3);
            s = s.trim();
        }
        int start = s.indexOf('[');
        int end = s.lastIndexOf(']');
        if (start < 0 || end <= start) {
            throw new AiException("AI 未返回有效的 JSON 数组：" + truncate(s));
        }
        s = s.substring(start, end + 1);
        List<AiResult> out = new ArrayList<AiResult>();
        try {
            JSONArray arr = new JSONArray(s);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                AiResult r = new AiResult();
                r.id = o.optLong("id", -1);
                r.daily = o.optDouble("daily_consumption", 0);
                r.remaining = o.isNull("remaining_amount")
                        ? -1 : o.optDouble("remaining_amount", -1);
                double pct = o.isNull("remaining_percent")
                        ? -1 : o.optDouble("remaining_percent", -1);
                r.percent = pct < 0 ? -1 : Estimator.clamp(pct, 0, 100);
                r.dailyWearPercent = o.optDouble("daily_wear_percent", 0);
                r.remainingLabel = o.optString("remaining_label", "");
                r.action = o.optString("action", "");
                r.reason = o.optString("reason", "");
                String endDate = o.optString("estimated_end_date", "");
                if (endDate != null && !endDate.trim().isEmpty()) {
                    try {
                        java.util.Date d = new java.text.SimpleDateFormat(
                                "yyyy-MM-dd", Locale.US).parse(endDate.trim());
                        if (d != null) r.endDate = d.getTime();
                    } catch (Exception ignored) { }
                }
                if (r.id > 0) out.add(r);
            }
        } catch (Exception e) {
            throw new AiException("解析 AI 核实结果失败：" + e.getMessage());
        }
        if (out.isEmpty()) throw new AiException("AI 核实结果为空");
        return out;
    }

    /** Lightweight connectivity test. Returns the model's short reply. */
    public static String testConnection(Config cfg) throws AiException {
        String reply = chat(cfg, "", "只回复 OK 两个字母，不要其他内容。");
        return reply == null ? "" : reply.trim();
    }
}
