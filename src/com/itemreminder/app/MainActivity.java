package com.itemreminder.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private LinearLayout listContainer;
    private TextView summaryView;
    private Button checkButton;
    private boolean checking;
    private boolean catchUpRunning;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Checker.ensureChannel(this);
        Scheduler.schedule(this);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        buildUi();
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        maybeCatchUpCheck();
    }

    /**
     * 补漏核实：打开 App 时若今天已过核实时间且今天还没核实过
     * （如 19:00 时关机/被系统拦截错过了），自动补跑一次。
     * 低剩余通知仍遵守冷却，不会重复轰炸。
     */
    private void maybeCatchUpCheck() {
        if (catchUpRunning || checking) return;
        if (!Scheduler.needsCatchUp(this)) return;
        catchUpRunning = true;
        new Thread(new Runnable() {
            @Override public void run() {
                final Checker.Outcome outcome = Checker.runCheck(MainActivity.this, true);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        catchUpRunning = false;
                        Toast.makeText(MainActivity.this,
                                "已补跑今天的核实：" + outcome.summary,
                                Toast.LENGTH_LONG).show();
                        refresh();
                    }
                });
            }
        }).start();
    }

    private void buildUi() {
        LinearLayout root = Ui.column(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), Ui.dp(this, 20), Ui.dp(this, 32));

        LinearLayout headerRow = Ui.row(this);
        LinearLayout titles = Ui.column(this);
        titles.addView(Ui.text(this, "物品提醒", 28, Ui.INK, true));
        summaryView = Ui.text(this, "", 14, Ui.MUTED, false);
        Ui.setMargins(summaryView, this, 0, 4, 0, 0);
        titles.addView(summaryView);
        headerRow.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button settings = Ui.secondaryButton(this, "设置");
        settings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        headerRow.addView(settings);
        root.addView(headerRow);
        root.addView(Ui.spacer(this, 18));

        LinearLayout actions = Ui.row(this);
        Button add = Ui.primaryButton(this, "＋ 新增物品");
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, EditActivity.class));
            }
        });
        actions.addView(add, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
        checkButton = Ui.secondaryButton(this, "立即核实");
        Ui.setMargins(checkButton, this, 10, 0, 0, 0);
        checkButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runCheckNow(); }
        });
        actions.addView(checkButton, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(actions);
        root.addView(Ui.spacer(this, 18));

        listContainer = Ui.column(this);
        root.addView(listContainer);
        setContentView(Ui.scroll(this, root));
    }

    private void runCheckNow() {
        if (checking) return;
        checking = true;
        checkButton.setText("核实中…");
        checkButton.setEnabled(false);
        new Thread(new Runnable() {
            @Override public void run() {
                final Checker.Outcome outcome = Checker.runCheck(MainActivity.this, true);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        checking = false;
                        checkButton.setText("立即核实");
                        checkButton.setEnabled(true);
                        Toast.makeText(MainActivity.this, outcome.summary,
                                Toast.LENGTH_LONG).show();
                        refresh();
                    }
                });
            }
        }).start();
    }

    private void refresh() {
        if (listContainer == null) return;
        listContainer.removeAllViews();
        Prefs prefs = new Prefs(this);
        double threshold = prefs.thresholdPercent();
        // 置顶分组：低于阈值的在最上面（红框），正常其次，已用完/退役垫底。
        // 每次 refresh 都按当前阈值重排：打开 App、核实完成、编辑/改阈值返回都会生效，
        // 补货/校正后剩余回升的物品自动退出置顶组。
        List<Item> items = ItemSorter.sort(Store.get(this).listAll(), threshold);

        int active = 0, low = 0;
        for (Item it : items) {
            if (it.status == 0) {
                active++;
                if (Estimator.estimate(it).percent < threshold) low++;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("共 ").append(active).append(" 件使用中");
        if (low > 0) {
            sb.append(" · ").append(low).append(" 件低于 ")
              .append(Estimator.fmtNum(threshold)).append("% 已置顶");
        }
        sb.append("\n每天 ").append(String.format(Locale.US, "%02d:%02d",
                prefs.checkHour(), prefs.checkMinute())).append(" 自动核实");
        if (!prefs.lastCheckSummary().isEmpty()) {
            sb.append(" · 上次：").append(prefs.lastCheckSummary());
        }
        summaryView.setText(sb.toString());

        if (items.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.addView(Ui.text(this, "还没有记录任何物品", 17, Ui.INK, true));
            TextView hint = Ui.text(this,
                    "点上方「新增物品」，录入牙膏、香水等消耗品，\n或 iPad、手机、塔罗牌等长寿命物品，低于 "
                            + Estimator.fmtNum(threshold) + "% 时提醒你补货/保养/更换。",
                    14, Ui.MUTED, false);
            hint.setGravity(Gravity.CENTER);
            Ui.setMargins(hint, this, 0, 8, 0, 4);
            empty.addView(hint);
            listContainer.addView(empty);
            return;
        }
        // 分组标题：有置顶物品时才显示，阈值数字随设置变化；
        // 没有置顶物品时不加任何标题，界面与原来一致。
        boolean lowHeaderShown = false;
        boolean restHeaderShown = false;
        for (Item it : items) {
            boolean isLow = ItemSorter.isLow(it, Estimator.estimate(it).percent, threshold);
            if (isLow && !lowHeaderShown) {
                listContainer.addView(sectionHeader(
                        "⚠ 低于 " + Estimator.fmtNum(threshold) + "%，需要处理（已置顶）· "
                                + low + " 件", Ui.RED));
                lowHeaderShown = true;
            } else if (!isLow && lowHeaderShown && !restHeaderShown) {
                listContainer.addView(sectionHeader("全部物品", Ui.MUTED));
                restHeaderShown = true;
            }
            listContainer.addView(itemCard(it, threshold));
        }
    }

    /** 列表分组小标题（置顶组红色、其余灰色）。 */
    private TextView sectionHeader(String text, int color) {
        TextView t = Ui.text(this, text, 15, color, true);
        Ui.setMargins(t, this, 2, 2, 0, 10);
        return t;
    }

    private View itemCard(final Item it, double threshold) {
        Estimator.Result r = Estimator.estimate(it);
        boolean finished = it.status == 1;
        boolean isLow = !finished && r.percent < threshold;
        boolean isWarn = !finished && !isLow && r.percent < threshold * 2;

        LinearLayout card = Ui.card(this);
        // 置顶组：3dp 醒目红框（正常卡片是 1dp 灰线，形成明确对比），
        // 保留极浅红底，红线是主视觉；已用完/退役永远不红框。
        if (isLow) card.setBackground(Ui.roundedStroke(Ui.RED_BG, Ui.RED, Ui.dp(this, 3), Ui.dp(this, 18)));

        LinearLayout top = Ui.row(this);
        top.addView(Ui.photoView(this, it.photoPath, 64));
        LinearLayout info = Ui.column(this);
        Ui.setMargins(info, this, 14, 0, 0, 0);
        LinearLayout nameRow = Ui.row(this);
        nameRow.addView(Ui.text(this, it.name, 18, Ui.INK, true));
        String chipText;
        int chipBg, chipFg;
        if (finished) { chipText = "已用完/退役"; chipBg = Ui.LINE; chipFg = Ui.MUTED; }
        else if (isLow) { chipText = r.lowChip; chipBg = Ui.RED; chipFg = Color.WHITE; }
        else if (isWarn) {
            chipText = Item.TYPE_DAILY.equals(it.type) ? "快用完了" : "剩余不多了";
            chipBg = Ui.AMBER_BG; chipFg = Color.parseColor("#9A6206");
        }
        else { chipText = r.sourceLabel; chipBg = Ui.TEAL_BG; chipFg = Ui.TEAL_DARK; }
        TextView chip = Ui.chip(this, chipText, chipBg, chipFg);
        Ui.setMargins(chip, this, 8, 0, 0, 0);
        nameRow.addView(chip);
        info.addView(nameRow);
        StringBuilder metaSb = new StringBuilder();
        metaSb.append(it.typeLabel());
        if (it.specAmount > 0) {
            metaSb.append(" · 规格 ").append(Estimator.fmtNum(it.specAmount)).append(it.unit);
        }
        metaSb.append(" · ").append(Estimator.fmtDate(it.purchaseDate)).append(" 购买")
              .append(" · ").append(Estimator.ageLabel(it, r));
        if (Item.TYPE_ELECTRONIC.equals(it.type) && it.batteryHealth >= 0) {
            metaSb.append(" · 电池健康 ").append(Estimator.fmtNum(it.batteryHealth)).append("%");
        }
        if (Item.TYPE_ELECTRONIC.equals(it.type) && it.warrantyDate > 0) {
            metaSb.append(" · 保修至 ").append(Estimator.fmtDate(it.warrantyDate));
        }
        TextView meta = Ui.text(this, metaSb.toString(), 13, Ui.MUTED, false);
        Ui.setMargins(meta, this, 0, 4, 0, 0);
        info.addView(meta);
        top.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pct = Ui.text(this, Math.round(r.percent) + "%", 20,
                isLow ? Ui.RED : Ui.TEAL_DARK, true);
        top.addView(pct);
        card.addView(top);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress((int) Math.round(r.percent));
        bar.setProgressDrawable(getResources().getDrawable(
                isLow ? android.R.drawable.progress_horizontal : android.R.drawable.progress_horizontal));
        if (Build.VERSION.SDK_INT >= 21) {
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(
                    isLow ? Ui.RED : (isWarn ? Ui.AMBER : Ui.TEAL)));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Ui.LINE));
        }
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8));
        barLp.topMargin = Ui.dp(this, 14);
        bar.setLayoutParams(barLp);
        card.addView(bar);

        StringBuilder detail = new StringBuilder();
        detail.append(r.remainingLabel);
        if (!r.dailyLabel.isEmpty()) detail.append(" · ").append(r.dailyLabel);
        if (!finished && !r.finishLabel.isEmpty()) {
            detail.append(" · ").append(r.finishLabel);
        }
        detail.append(" · ").append(r.sourceLabel);
        TextView detailView = Ui.text(this, detail.toString(), 13,
                isLow ? Ui.RED : Ui.MUTED, isLow);
        Ui.setMargins(detailView, this, 0, 10, 0, 0);
        card.addView(detailView);

        if ("ai".equals(it.estimateSource) && it.aiReason != null && !it.aiReason.isEmpty()) {
            String reasonText = "AI：" + it.aiReason;
            if (it.aiAction != null && !it.aiAction.trim().isEmpty()
                    && !"无需处理".equals(it.aiAction.trim())) {
                reasonText += "（建议：" + it.aiAction.trim() + "）";
            }
            TextView reason = Ui.text(this, reasonText, 13, Ui.MUTED, false);
            Ui.setMargins(reason, this, 0, 4, 0, 0);
            card.addView(reason);
        }

        // 购买来源：填了才显示这一行，没填不留空占位
        String purchaseSource = it.purchaseSourceText();
        if (!purchaseSource.isEmpty()) {
            TextView sourceView = Ui.text(this, "购买来源：" + purchaseSource,
                    13, Ui.MUTED, false);
            Ui.setMargins(sourceView, this, 0, 4, 0, 0);
            card.addView(sourceView);
        }
        // 购买链接：有就给「去补货」入口，点开当初购买的页面
        if (it.purchaseUrl != null && !it.purchaseUrl.trim().isEmpty()) {
            Button restock = Ui.secondaryButton(this, "去补货（打开购买链接）");
            Ui.setMargins(restock, this, 0, 10, 0, 0);
            restock.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openPurchaseUrl(it); }
            });
            card.addView(restock);
        }

        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, EditActivity.class);
                i.putExtra("item_id", it.id);
                startActivity(i);
            }
        });
        return card;
    }

    /** 打开购买链接补货；链接不完整时提示检查，不崩溃。 */
    private void openPurchaseUrl(Item it) {
        String url = Item.normalizePurchaseUrl(it.purchaseUrl);
        if (url == null) {
            Toast.makeText(this, "购买链接看起来不完整，请点开物品在编辑页检查后再试",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "没有找到能打开这个链接的应用", Toast.LENGTH_LONG).show();
        }
    }
}
