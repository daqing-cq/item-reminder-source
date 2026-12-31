package com.itemreminder.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.NumberPicker;
import android.widget.Toast;

import java.util.Locale;

public class SettingsActivity extends Activity {
    private LinearLayout container;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = Ui.column(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), Ui.dp(this, 20), Ui.dp(this, 32));
        root.addView(Ui.header(this, "设置", null, true));
        container = Ui.column(this);
        root.addView(container);
        setContentView(Ui.scroll(this, root));
    }

    @Override protected void onResume() {
        super.onResume();
        rebuild();
    }

    private View entry(String title, String subtitle, View.OnClickListener click) {
        LinearLayout card = Ui.card(this);
        LinearLayout row = Ui.row(this);
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.text(this, title, 16, Ui.INK, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = Ui.text(this, subtitle, 13, Ui.MUTED, false);
            Ui.setMargins(sub, this, 0, 4, 0, 0);
            texts.addView(sub);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (click != null) row.addView(Ui.text(this, "›", 22, Ui.MUTED, false));
        card.addView(row);
        if (click != null) card.setOnClickListener(click);
        return card;
    }

    private void rebuild() {
        container.removeAllViews();
        final Prefs prefs = new Prefs(this);

        String aiSummary;
        if (prefs.aiConfigured()) {
            String provider = prefs.provider().isEmpty() ? "已配置" : prefs.provider();
            aiSummary = provider + " · " + prefs.model() + " · " + Prefs.formatLabel(prefs.format());
        } else {
            aiSummary = "未配置，点此填写供应商、Base URL、API Key 和模型";
        }
        container.addView(entry("AI 接口", aiSummary, new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, AiConfigActivity.class));
            }
        }));

        String timeText = String.format(Locale.US, "每天 %02d:%02d 自动核实全部物品",
                prefs.checkHour(), prefs.checkMinute());
        container.addView(entry("每日核实时间", timeText, new View.OnClickListener() {
            @Override public void onClick(View v) { pickCheckTime(prefs); }
        }));

        container.addView(entry("提醒阈值",
                "剩余量/剩余寿命低于 " + Estimator.fmtNum(prefs.thresholdPercent()) + "% 时发通知（日常消耗品冷却3天、长寿命物品冷却30天）",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { pickThreshold(prefs); }
                }));

        // ---- 后台运行保障 ----
        TextView bgHeader = Ui.text(this, "后台运行保障", 18, Ui.INK, true);
        Ui.setMargins(bgHeader, this, 2, 18, 0, 8);
        container.addView(bgHeader);
        String checkTime = String.format(Locale.US, "%02d:%02d",
                prefs.checkHour(), prefs.checkMinute());
        container.addView(entry("App 关掉后还会核实吗？",
                "① 从最近任务里划掉 App：不影响。每天 " + checkTime
                        + " 系统闹钟会把 App 唤醒，自动核实并在需要时发通知，你不用打开 App。\n"
                        + "② 在系统设置里「强制停止」App：闹钟会被系统取消，不会核实，"
                        + "必须重新打开一次 App 才会恢复。\n"
                        + "③ 小米、华为、OPPO、vivo 等国产系统可能会限制后台：请按下面几项"
                        + "允许自启动、后台运行并忽略电池优化，否则核实可能延迟或不执行。\n"
                        + "另外：如果 " + checkTime + " 时手机关机或被系统拦截错过了核实，"
                        + "下次开机或打开 App 时会自动补跑一次。",
                null));

        // Battery optimization
        boolean ignoringBattery = Checker.isIgnoringBatteryOptimizations(this);
        container.addView(entry("电池优化",
                ignoringBattery
                        ? "已忽略电池优化，后台核实不受限制"
                        : "未忽略，系统可能推迟后台核实。点此申请忽略电池优化",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { requestIgnoreBattery(); }
                }));

        // Notification permission
        boolean notifGranted = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
        container.addView(entry("通知权限",
                notifGranted ? "已允许，剩余量过低时会发系统通知" : "未允许，点此授权，否则收不到到期提醒",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (Build.VERSION.SDK_INT >= 33) {
                            requestPermissions(new String[]{
                                    Manifest.permission.POST_NOTIFICATIONS}, 2);
                        } else {
                            toast("当前系统版本无需单独授权通知");
                        }
                    }
                }));

        // Exact alarm permission
        boolean exact = Scheduler.canExact(this);
        container.addView(entry("精确闹钟权限",
                exact ? "已允许，每天准点核实"
                      : "未允许，将使用非精确闹钟（可能延迟）。点此前往系统设置授权",
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (Build.VERSION.SDK_INT >= 31 && !Scheduler.canExact(SettingsActivity.this)) {
                            try {
                                Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:" + getPackageName()));
                                startActivity(i);
                            } catch (Exception e) {
                                toast("无法打开系统设置，请手动在系统设置中允许「闹钟和提醒」");
                            }
                        } else {
                            toast("精确闹钟已允许");
                        }
                    }
                }));

        // Autostart guidance (no unified system entry across ROMs)
        container.addView(entry("自启动 / 后台运行（国产系统必看）",
                "系统没有统一的跳转入口，请手动设置：系统设置 → 应用 → 物品提醒 → "
                        + "打开「自启动」和「后台运行 / 允许后台活动」（各品牌叫法不同："
                        + "小米在「应用管理→权限→自启动」，华为在「应用启动管理」，"
                        + "OPPO/vivo 在「应用管理→自启动/后台运行」）。点此打开本应用的系统设置页。",
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openAppSettings(); }
                }));

        final Button checkNow = Ui.primaryButton(this, "立即核实一次");
        Ui.setMargins(checkNow, this, 0, 8, 0, 12);
        checkNow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                checkNow.setEnabled(false);
                checkNow.setText("核实中…");
                new Thread(new Runnable() {
                    @Override public void run() {
                        final Checker.Outcome o = Checker.runCheck(SettingsActivity.this, true);
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                checkNow.setEnabled(true);
                                checkNow.setText("立即核实一次");
                                toast(o.summary);
                                rebuild();
                            }
                        });
                    }
                }).start();
            }
        });
        container.addView(checkNow);

        String last = prefs.lastCheckAt() > 0
                ? "上次核实：" + Estimator.fmtDate(prefs.lastCheckAt()) + " · " + prefs.lastCheckSummary()
                : "尚未核实过";
        TextView note = Ui.text(this, last
                + "\n\n说明：未配置 AI 或 AI 调用失败时，会用本地经验值估算并标注「本地估算」。",
                13, Ui.MUTED, false);
        container.addView(note);
    }

    private void requestIgnoreBattery() {
        if (Checker.isIgnoringBatteryOptimizations(this)) {
            toast("已忽略电池优化，后台核实不受限制");
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception e2) {
                toast("无法打开电池优化设置，请在系统设置中把本应用设为「不优化/无限制」");
                openAppSettings();
            }
        }
    }

    private void openAppSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            toast("无法打开系统设置，请手动到 系统设置 → 应用 → 物品提醒 里设置");
        }
    }

    /** 每日核实时间：数字滚轮选择（小时 00-23、分钟 00-59），不用钟表表盘。 */
    private void pickCheckTime(final Prefs prefs) {
        NumberPicker.Formatter twoDigits = new NumberPicker.Formatter() {
            @Override public String format(int value) {
                return String.format(Locale.US, "%02d", value);
            }
        };
        final NumberPicker hourPicker = new NumberPicker(this);
        hourPicker.setMinValue(0);
        hourPicker.setMaxValue(23);
        hourPicker.setValue(prefs.checkHour());
        hourPicker.setFormatter(twoDigits);
        hourPicker.setWrapSelectorWheel(true);
        hourPicker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);

        final NumberPicker minutePicker = new NumberPicker(this);
        minutePicker.setMinValue(0);
        minutePicker.setMaxValue(59);
        minutePicker.setValue(prefs.checkMinute());
        minutePicker.setFormatter(twoDigits);
        minutePicker.setWrapSelectorWheel(true);
        minutePicker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);

        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 4));
        row.addView(hourPicker);
        TextView colon = Ui.text(this, ":", 24, Ui.INK, true);
        Ui.setMargins(colon, this, 6, 0, 6, 0);
        row.addView(colon);
        row.addView(minutePicker);

        LinearLayout content = Ui.column(this);
        content.addView(row);
        TextView hint = Ui.text(this, "24 小时制，滚动数字选择时和分", 13, Ui.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        content.addView(hint);

        new AlertDialog.Builder(this)
                .setTitle("每日核实时间")
                .setView(content)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        int hour = hourPicker.getValue();
                        int minute = minutePicker.getValue();
                        prefs.setCheckTime(hour, minute);
                        Scheduler.schedule(SettingsActivity.this);
                        toast(String.format(Locale.US, "已设为每天 %02d:%02d 核实", hour, minute));
                        rebuild();
                    }
                })
                .show();
    }

    private void pickThreshold(final Prefs prefs) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(Estimator.fmtNum(prefs.thresholdPercent()));
        input.setHint("例如：15");
        input.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 8));
        new AlertDialog.Builder(this)
                .setTitle("提醒阈值（%）")
                .setMessage("剩余百分比低于此值时发通知：日常消耗品提醒补货，电子设备提醒备份/维修/换新，慢磨损提醒保养/更换，周期更换品提醒更换。")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        try {
                            double v = Double.parseDouble(input.getText().toString().trim());
                            if (v <= 0 || v >= 100) throw new NumberFormatException();
                            prefs.setThresholdPercent(v);
                            toast("阈值已设为 " + Estimator.fmtNum(v) + "%");
                            rebuild();
                        } catch (Exception e) {
                            toast("请输入 0 到 100 之间的数字");
                        }
                    }
                })
                .show();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
