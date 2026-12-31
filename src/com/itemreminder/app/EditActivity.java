package com.itemreminder.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Calendar;

public class EditActivity extends Activity {
    private static final int REQ_PHOTO = 42;
    private static final String[] UNITS_DAILY =
            {"ml", "g", "片", "包", "瓶", "支", "个", "粒", "盒", "袋", "卷", "抽", "kg", "L", "自定义…"};
    private static final String[] UNITS_ELECTRONIC =
            {"GB", "TB", "英寸", "个", "台", "自定义…"};
    private static final String[] UNITS_SLOW =
            {"张", "副", "件", "本", "双", "个", "套", "自定义…"};
    private static final String[] UNITS_PERIODIC =
            {"个", "支", "副", "片", "盒", "自定义…"};
    private static final String[] UNITS_OTHER =
            {"个", "件", "套", "自定义…"};
    private static final String[] COMMON_SOURCES =
            {"京东", "淘宝", "天猫", "拼多多", "美团", "抖音商城", "官网", "线下门店", "药店", "超市"};
    private static final String[] INTENSITY_LABELS = {"轻度", "正常", "重度"};
    private static final String[] INTENSITY_VALUES = {"light", "normal", "heavy"};

    private Item item;
    private boolean isNew;
    private String photoPath = "";
    private long purchaseDate;
    private long warrantyDate;
    private boolean typeManuallyChanged;
    private boolean suppressTypeListener;

    private EditText nameInput, specInput, customUnitInput, peopleInput, noteInput;
    private EditText purchaseSourceInput, purchaseUrlInput;
    private EditText manualDailyInput, correctionInput;
    private EditText lifeYearsInput, batteryInput, totalUsesInput, usesPerWeekInput, cycleInput;
    private Spinner typeSpinner, unitSpinner, intensitySpinner;
    private TextView dateView, warrantyView, typeHintView;
    private TextView specLabel, noteLabel, correctionLabel, lifeLabel;
    private LinearLayout peopleSection, manualDailySection, lifeSection, intensitySection;
    private LinearLayout electronicSection, slowSection, periodicSection;
    private ImageView photoPreview;
    private Button restockButton;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long id = getIntent().getLongExtra("item_id", -1);
        item = id > 0 ? Store.get(this).getById(id) : null;
        isNew = item == null;
        if (isNew) {
            item = new Item();
            Calendar c = Calendar.getInstance();
            Estimator.clearTime(c);
            item.purchaseDate = c.getTimeInMillis();
        }
        // 编辑已有物品时不自动改类型；新建时随名称自动预选
        typeManuallyChanged = !isNew;
        photoPath = item.photoPath == null ? "" : item.photoPath;
        purchaseDate = item.purchaseDate;
        warrantyDate = item.warrantyDate;
        buildUi();
    }

    private String selectedType() {
        int pos = typeSpinner == null ? 0 : typeSpinner.getSelectedItemPosition();
        if (pos < 0 || pos >= Item.TYPES.length) pos = 0;
        return Item.TYPES[pos];
    }

    private String[] unitsFor(String type) {
        if (Item.TYPE_ELECTRONIC.equals(type)) return UNITS_ELECTRONIC;
        if (Item.TYPE_SLOW.equals(type)) return UNITS_SLOW;
        if (Item.TYPE_PERIODIC.equals(type)) return UNITS_PERIODIC;
        if (Item.TYPE_OTHER.equals(type)) return UNITS_OTHER;
        return UNITS_DAILY;
    }

    private Spinner makeSpinner(String[] options) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item, options);
        sp.setAdapter(adapter);
        sp.setBackground(Ui.roundedStroke(android.graphics.Color.WHITE, Ui.LINE,
                Ui.dp(this, 1), Ui.dp(this, 12)));
        sp.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
        return sp;
    }

    private void buildUi() {
        LinearLayout root = Ui.column(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), Ui.dp(this, 20), Ui.dp(this, 32));
        root.addView(Ui.header(this, isNew ? "新增物品" : "编辑物品",
                "牙膏、香水等日常消耗品，iPad、手机、塔罗牌等能用很久的物品都能记", true));

        // Photo
        root.addView(Ui.label(this, "照片（可选）"));
        LinearLayout photoRow = Ui.row(this);
        photoPreview = Ui.photoView(this, photoPath, 84);
        photoRow.addView(photoPreview);
        Button pick = Ui.secondaryButton(this, photoPath.isEmpty() ? "从相册选择照片" : "更换照片");
        Ui.setMargins(pick, this, 14, 0, 0, 0);
        pick.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pickPhoto(); }
        });
        photoRow.addView(pick);
        root.addView(photoRow);

        root.addView(Ui.label(this, "名称"));
        nameInput = Ui.input(this, "例如：牙膏 / iPad / 塔罗牌 / 净水器滤芯", item.name,
                InputType.TYPE_CLASS_TEXT);
        root.addView(nameInput);
        nameInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (typeManuallyChanged) return;
                String inferred = Item.inferType(s.toString());
                if (!inferred.equals(selectedType())) {
                    suppressTypeListener = true;
                    typeSpinner.setSelection(Item.indexOfType(inferred));
                    suppressTypeListener = false;
                    applyTypeUi();
                } else {
                    updateDefaultHints();
                }
            }
        });

        root.addView(Ui.label(this, "商品类型"));
        typeSpinner = makeSpinner(Item.TYPE_LABELS);
        suppressTypeListener = true;
        typeSpinner.setSelection(Item.indexOfType(item.type));
        suppressTypeListener = false;
        root.addView(typeSpinner);
        typeHintView = Ui.text(this, "", 13, Ui.MUTED, false);
        Ui.setMargins(typeHintView, this, 2, 6, 0, 0);
        root.addView(typeHintView);
        typeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (!suppressTypeListener) typeManuallyChanged = true;
                applyTypeUi();
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });

        specLabel = Ui.label(this, "规格（总量）");
        root.addView(specLabel);
        LinearLayout specRow = Ui.row(this);
        specInput = Ui.input(this, "例如：100",
                item.specAmount > 0 ? Estimator.fmtNum(item.specAmount) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        specRow.addView(specInput, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        unitSpinner = makeSpinner(unitsFor(item.type));
        LinearLayout.LayoutParams spinnerLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        spinnerLp.leftMargin = Ui.dp(this, 10);
        specRow.addView(unitSpinner, spinnerLp);
        root.addView(specRow);

        customUnitInput = Ui.input(this, "自定义单位", "", InputType.TYPE_CLASS_TEXT);
        Ui.setMargins(customUnitInput, this, 0, 10, 0, 0);
        root.addView(customUnitInput);
        unitSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                String[] units = unitsFor(selectedType());
                customUnitInput.setVisibility(
                        pos == units.length - 1 ? View.VISIBLE : View.GONE);
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        selectUnit(item.unit);

        root.addView(Ui.label(this, "购买日期"));
        dateView = dateField(purchaseDate, new View.OnClickListener() {
            @Override public void onClick(View v) { pickDate(false); }
        });
        root.addView(dateView);

        // 购买来源（所有类型都可填，补货提醒时带上当初在哪里买的）
        root.addView(Ui.label(this, "购买来源（可选，补货时提醒当初在哪里买的）"));
        purchaseSourceInput = Ui.input(this, "如：京东 / 淘宝 / 线下超市 / 药店",
                item.purchaseSource == null ? "" : item.purchaseSource,
                InputType.TYPE_CLASS_TEXT);
        root.addView(purchaseSourceInput);
        // 常用来源快捷选择：点选即填入，仍可再改成具体店铺名
        for (int rowStart = 0; rowStart < COMMON_SOURCES.length; rowStart += 5) {
            LinearLayout chipRow = Ui.row(this);
            Ui.setMargins(chipRow, this, 0, 8, 0, 0);
            for (int i = rowStart; i < Math.min(rowStart + 5, COMMON_SOURCES.length); i++) {
                final String source = COMMON_SOURCES[i];
                TextView chip = Ui.chip(this, source, Ui.TEAL_BG, Ui.TEAL_DARK);
                chip.setGravity(android.view.Gravity.CENTER);
                chip.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
                LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i > rowStart) chipLp.leftMargin = Ui.dp(this, 8);
                chip.setLayoutParams(chipLp);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        purchaseSourceInput.setText(source);
                        purchaseSourceInput.setSelection(source.length());
                    }
                });
                chipRow.addView(chip);
            }
            root.addView(chipRow);
        }
        root.addView(Ui.label(this, "购买链接（可选）"));
        purchaseUrlInput = Ui.input(this, "选填：商品链接，补货时一键打开",
                item.purchaseUrl == null ? "" : item.purchaseUrl,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        root.addView(purchaseUrlInput);

        // 日常消耗品：使用人数
        peopleSection = Ui.column(this);
        peopleSection.addView(Ui.label(this, "使用人数"));
        peopleInput = Ui.input(this, "例如：1", String.valueOf(Math.max(1, item.people)),
                InputType.TYPE_CLASS_NUMBER);
        peopleSection.addView(peopleInput);
        root.addView(peopleSection);

        // 长寿命：预计寿命（电子/慢磨损/其他长期）
        lifeSection = Ui.column(this);
        lifeLabel = Ui.label(this, "预计使用寿命（年，可选）");
        lifeSection.addView(lifeLabel);
        lifeYearsInput = Ui.input(this, "",
                item.expectedLifeYears > 0 ? Estimator.fmtNum(item.expectedLifeYears) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        lifeSection.addView(lifeYearsInput);
        root.addView(lifeSection);

        // 使用强度
        intensitySection = Ui.column(this);
        intensitySection.addView(Ui.label(this, "使用强度"));
        intensitySpinner = makeSpinner(INTENSITY_LABELS);
        intensitySpinner.setSelection(intensityIndex(item.usageIntensity));
        intensitySection.addView(intensitySpinner);
        root.addView(intensitySection);

        // 电子设备：电池健康度 + 保修
        electronicSection = Ui.column(this);
        electronicSection.addView(Ui.label(this, "电池健康度 %（可选，在系统设置里能看到）"));
        batteryInput = Ui.input(this, "例如：88",
                item.batteryHealth >= 0 ? Estimator.fmtNum(item.batteryHealth) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        electronicSection.addView(batteryInput);
        electronicSection.addView(Ui.label(this, "保修到期日（可选）"));
        LinearLayout warrantyRow = Ui.row(this);
        warrantyView = dateField(warrantyDate, new View.OnClickListener() {
            @Override public void onClick(View v) { pickDate(true); }
        });
        warrantyRow.addView(warrantyView, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clearWarranty = Ui.secondaryButton(this, "清除");
        Ui.setMargins(clearWarranty, this, 10, 0, 0, 0);
        clearWarranty.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                warrantyDate = 0;
                warrantyView.setText("未填写（点此选择）");
            }
        });
        warrantyRow.addView(clearWarranty);
        electronicSection.addView(warrantyRow);
        root.addView(electronicSection);

        // 慢磨损：总可用次数 + 使用频率
        slowSection = Ui.column(this);
        slowSection.addView(Ui.label(this, "预计总可用次数（可选，塔罗/扑克/桌游按次数磨损）"));
        totalUsesInput = Ui.input(this, "",
                item.totalUses > 0 ? Estimator.fmtNum(item.totalUses) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        slowSection.addView(totalUsesInput);
        slowSection.addView(Ui.label(this, "使用频率（次/周，可选）"));
        usesPerWeekInput = Ui.input(this, "",
                item.usesPerWeek > 0 ? Estimator.fmtNum(item.usesPerWeek) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        slowSection.addView(usesPerWeekInput);
        root.addView(slowSection);

        // 周期更换：更换周期
        periodicSection = Ui.column(this);
        periodicSection.addView(Ui.label(this, "建议更换周期（天，可选）"));
        cycleInput = Ui.input(this, "",
                item.replaceCycleDays > 0 ? String.valueOf(item.replaceCycleDays) : "",
                InputType.TYPE_CLASS_NUMBER);
        periodicSection.addView(cycleInput);
        root.addView(periodicSection);

        noteLabel = Ui.label(this, "使用习惯备注（可选，帮助 AI 估算）");
        root.addView(noteLabel);
        noteInput = Ui.input(this, "", item.note,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        noteInput.setMinLines(2);
        root.addView(noteInput);

        // 日常消耗品：日均消耗
        manualDailySection = Ui.column(this);
        manualDailySection.addView(Ui.label(this, "日均消耗（可选，不填则自动估算）"));
        manualDailyInput = Ui.input(this, "与规格同单位，例如：2.5",
                item.manualDaily > 0 ? Estimator.fmtNum(item.manualDaily) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        manualDailySection.addView(manualDailyInput);
        root.addView(manualDailySection);

        correctionLabel = Ui.label(this, "手动校正当前剩余量（可选）");
        root.addView(correctionLabel);
        correctionInput = Ui.input(this, "",
                item.correctionAmount >= 0 ? Estimator.fmtNum(item.correctionAmount) : "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        root.addView(correctionInput);

        Button save = Ui.primaryButton(this, isNew ? "保存" : "保存修改");
        Ui.setMargins(save, this, 0, 26, 0, 0);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { save(); }
        });
        root.addView(save);

        if (!isNew) {
            LinearLayout row1 = Ui.row(this);
            Ui.setMargins(row1, this, 0, 12, 0, 0);
            restockButton = Ui.secondaryButton(this, restockLabel(item.type));
            restockButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { restock(); }
            });
            row1.addView(restockButton, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button finished = Ui.secondaryButton(this, item.status == 1 ? "恢复使用中" : "标记已用完/退役");
            Ui.setMargins(finished, this, 10, 0, 0, 0);
            finished.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    item.status = item.status == 1 ? 0 : 1;
                    Store.get(EditActivity.this).save(item);
                    Toast.makeText(EditActivity.this,
                            item.status == 1 ? "已标记为用完/退役" : "已恢复为使用中",
                            Toast.LENGTH_SHORT).show();
                    finish();
                }
            });
            row1.addView(finished, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            root.addView(row1);

            Button delete = Ui.dangerButton(this, "删除这件物品");
            Ui.setMargins(delete, this, 0, 12, 0, 0);
            delete.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDelete(); }
            });
            root.addView(delete);
        }

        setContentView(Ui.scroll(this, root));
        applyTypeUi();
    }

    private TextView dateField(long millis, View.OnClickListener listener) {
        TextView tv = Ui.text(this,
                millis > 0 ? Estimator.fmtDate(millis) : "未填写（点此选择）", 16, Ui.INK, false);
        tv.setBackground(Ui.roundedStroke(android.graphics.Color.WHITE, Ui.LINE,
                Ui.dp(this, 1), Ui.dp(this, 12)));
        tv.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        tv.setOnClickListener(listener);
        return tv;
    }

    private int intensityIndex(String v) {
        for (int i = 0; i < INTENSITY_VALUES.length; i++) {
            if (INTENSITY_VALUES[i].equals(v)) return i;
        }
        return 1;
    }

    private String restockLabel(String type) {
        if (Item.TYPE_PERIODIC.equals(type)) return "已更换（重新计时）";
        if (Item.TYPE_ELECTRONIC.equals(type)) return "已换新（重新计时）";
        if (Item.TYPE_SLOW.equals(type)) return "已换新/保养（重置磨损）";
        if (Item.TYPE_OTHER.equals(type)) return "已换新（重新计时）";
        return "已补货（重新开始）";
    }

    private void selectUnit(String unit) {
        String[] units = unitsFor(selectedType());
        int idx = -1;
        for (int i = 0; i < units.length - 1; i++) {
            if (units[i].equals(unit)) { idx = i; break; }
        }
        if (idx >= 0) {
            unitSpinner.setSelection(idx);
            customUnitInput.setText("");
            customUnitInput.setVisibility(View.GONE);
        } else if (unit != null && !unit.isEmpty()
                && !Item.TYPE_DAILY.equals(selectedType()) && isNew) {
            unitSpinner.setSelection(0);
            customUnitInput.setVisibility(View.GONE);
        } else if (unit != null && !unit.isEmpty()) {
            unitSpinner.setSelection(units.length - 1);
            customUnitInput.setText(unit);
            customUnitInput.setVisibility(View.VISIBLE);
        } else {
            unitSpinner.setSelection(0);
            customUnitInput.setVisibility(View.GONE);
        }
    }

    private String selectedUnit() {
        String[] units = unitsFor(selectedType());
        int pos = unitSpinner.getSelectedItemPosition();
        if (pos < 0) pos = 0;
        if (pos == units.length - 1) {
            String custom = customUnitInput.getText().toString().trim();
            return custom.isEmpty() ? "个" : custom;
        }
        return units[pos];
    }

    /** 类型切换后，字段显隐、标签、单位选项、提示文案随之变化。 */
    private void applyTypeUi() {
        if (typeSpinner == null) return;
        String type = selectedType();
        boolean daily = Item.TYPE_DAILY.equals(type);
        boolean electronic = Item.TYPE_ELECTRONIC.equals(type);
        boolean slow = Item.TYPE_SLOW.equals(type);
        boolean periodic = Item.TYPE_PERIODIC.equals(type);

        peopleSection.setVisibility(daily ? View.VISIBLE : View.GONE);
        manualDailySection.setVisibility(daily ? View.VISIBLE : View.GONE);
        lifeSection.setVisibility(!daily && !periodic ? View.VISIBLE : View.GONE);
        intensitySection.setVisibility(!daily && !periodic ? View.VISIBLE : View.GONE);
        electronicSection.setVisibility(electronic ? View.VISIBLE : View.GONE);
        slowSection.setVisibility(slow ? View.VISIBLE : View.GONE);
        periodicSection.setVisibility(periodic ? View.VISIBLE : View.GONE);
        if (restockButton != null) restockButton.setText(restockLabel(type));

        // 单位选项随类型换（保留当前已选单位如果新列表里也有）
        String currentUnit = null;
        try { currentUnit = selectedUnit(); } catch (Exception ignored) { }
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item, unitsFor(type));
        unitSpinner.setAdapter(adapter);
        selectUnit(currentUnit != null ? currentUnit : item.unit);

        if (daily) {
            typeHintView.setText("按规格数量消耗估算，如牙膏 120g、香水 100ml、药品 30片，周期几天到几个月。");
            specLabel.setText("规格（总量）");
            specInput.setHint("例如：100");
            customUnitInput.setHint("自定义单位，例如：毫升 / 克 / 颗");
            noteLabel.setText("使用习惯备注（可选，帮助 AI 估算）");
            noteInput.setHint("例如：每天早晚各一次 / 每周用 3 次 / 每天 2 片");
            correctionLabel.setText("手动校正当前剩余量（可选）");
            correctionInput.setHint("现在实际还剩多少，与规格同单位");
        } else if (electronic) {
            typeHintView.setText("按预计寿命 + 电池/性能老化 + 软件支持周期估剩余寿命，不用填毫升克数。");
            specLabel.setText("规格信息（可选，如存储容量）");
            specInput.setHint("例如：256（可不填）");
            customUnitInput.setHint("自定义单位，例如：GB / 英寸");
            noteLabel.setText("使用习惯备注（可选，帮助 AI 估算）");
            noteInput.setHint("例如：每天重度游戏 / 主要办公看视频 / 已换过电池");
            correctionLabel.setText("手动校正剩余寿命 %（可选）");
            correctionInput.setHint("你觉得还剩百分之多少寿命，0-100");
        } else if (slow) {
            typeHintView.setText("按使用次数磨损或年限老化估算。塔罗牌的 78 张只是规格，剩余看可用次数/磨损。");
            specLabel.setText("规格信息（可选，如塔罗牌 78 张）");
            specInput.setHint("例如：78（可不填）");
            customUnitInput.setHint("自定义单位，例如：张 / 副 / 件");
            noteLabel.setText("保存/使用习惯备注（可选，帮助 AI 估算）");
            noteInput.setHint("例如：套了牌套、干燥存放 / 每天洗牌 / 经常穿");
            correctionLabel.setText("手动校正剩余次数或剩余 %（可选）");
            correctionInput.setHint("按次数模式填剩余次数；按年限填剩余百分比");
        } else if (periodic) {
            typeHintView.setText("按建议更换周期倒计时，如滤芯、牙刷头、隐形眼镜。");
            specLabel.setText("规格/数量（可选）");
            specInput.setHint("例如：1（可不填）");
            customUnitInput.setHint("自定义单位，例如：个 / 支 / 副");
            noteLabel.setText("使用习惯备注（可选，帮助 AI 估算）");
            noteInput.setHint("例如：家里水质硬 / 每天佩戴 10 小时");
            correctionLabel.setText("手动校正距更换剩余天数（可选）");
            correctionInput.setHint("你觉得还能用多少天");
        } else {
            typeHintView.setText("自定义预计寿命的长周期物品，如家具、工具等兜底类型。");
            specLabel.setText("规格信息（可选）");
            specInput.setHint("可不填");
            customUnitInput.setHint("自定义单位");
            noteLabel.setText("使用习惯备注（可选，帮助 AI 估算）");
            noteInput.setHint("例如：使用频率、存放环境、保养情况");
            correctionLabel.setText("手动校正剩余寿命 %（可选）");
            correctionInput.setHint("你觉得还剩百分之多少寿命，0-100");
        }
        updateDefaultHints();
    }

    /** 把本地规则默认值写进输入框提示，用户不填就用默认值。 */
    private void updateDefaultHints() {
        if (lifeYearsInput == null) return;
        Item probe = new Item();
        probe.name = nameInput == null ? "" : nameInput.getText().toString().trim();
        probe.type = selectedType();
        probe.note = noteInput == null ? "" : noteInput.getText().toString();
        lifeYearsInput.setHint("留空按本地规则约 "
                + Estimator.fmtNum(Estimator.defaultLifeYears(probe)) + " 年（如半年填 0.5）");
        totalUsesInput.setHint("留空按本地规则约 "
                + Estimator.fmtNum(Estimator.totalUses(probe)) + " 次");
        usesPerWeekInput.setHint("留空按本地规则约每周 "
                + Estimator.fmtNum(Estimator.usesPerWeek(probe)) + " 次");
        cycleInput.setHint("留空按本地规则约 " + Estimator.replaceCycleDays(probe) + " 天");
    }

    private void pickDate(final boolean warranty) {
        long current = warranty ? warrantyDate : purchaseDate;
        Calendar c = Calendar.getInstance();
        if (current > 0) c.setTimeInMillis(current);
        DatePickerDialog dialog = new DatePickerDialog(this,
                new DatePickerDialog.OnDateSetListener() {
                    @Override public void onDateSet(DatePicker view, int year, int month, int day) {
                        Calendar picked = Calendar.getInstance();
                        picked.set(year, month, day);
                        Estimator.clearTime(picked);
                        if (warranty) {
                            warrantyDate = picked.getTimeInMillis();
                            warrantyView.setText(Estimator.fmtDate(warrantyDate));
                        } else {
                            purchaseDate = picked.getTimeInMillis();
                            dateView.setText(Estimator.fmtDate(purchaseDate));
                        }
                    }
                }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        if (!warranty) dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private void pickPhoto() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_PHOTO);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开相册选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PHOTO || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        try {
            File dir = new File(getFilesDir(), "photos");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, "photo_" + System.currentTimeMillis() + ".jpg");
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) throw new Exception("无法读取所选图片");
            OutputStream os = new FileOutputStream(out);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            os.close();
            in.close();
            photoPath = out.getAbsolutePath();
            Bitmap bmp = Ui.loadBitmap(photoPath, 300);
            if (bmp != null) {
                photoPreview.setImageBitmap(bmp);
                photoPreview.clearColorFilter();
            }
            Toast.makeText(this, "照片已保存", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "保存照片失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private Double parseDouble(EditText e) {
        String s = e.getText().toString().trim();
        if (s.isEmpty()) return null;
        try { return Double.parseDouble(s); } catch (NumberFormatException ex) { return null; }
    }

    private void save() {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) { toast("请填写名称"); nameInput.requestFocus(); return; }
        String type = selectedType();
        boolean daily = Item.TYPE_DAILY.equals(type);

        Double spec = parseDouble(specInput);
        if (daily && (spec == null || spec <= 0)) {
            toast("请填写有效的规格数量（大于 0）"); specInput.requestFocus(); return;
        }
        if (spec != null && spec < 0) {
            toast("规格不能为负数"); specInput.requestFocus(); return;
        }
        int people = 1;
        try { people = Math.max(1, Integer.parseInt(peopleInput.getText().toString().trim())); }
        catch (Exception ignored) { }
        Double manualDaily = daily ? parseDouble(manualDailyInput) : null;
        Double correction = parseDouble(correctionInput);
        Double lifeYears = parseDouble(lifeYearsInput);
        if (lifeYears != null && lifeYears <= 0) {
            toast("预计寿命应大于 0 年"); lifeYearsInput.requestFocus(); return;
        }
        Double battery = parseDouble(batteryInput);
        if (battery != null && (battery < 0 || battery > 100)) {
            toast("电池健康度应在 0 到 100 之间"); batteryInput.requestFocus(); return;
        }
        Double totalUses = parseDouble(totalUsesInput);
        Double usesPerWeek = parseDouble(usesPerWeekInput);
        Double cycle = parseDouble(cycleInput);
        if (correction != null) {
            if (daily && spec != null && (correction < 0 || correction > spec)) {
                toast("校正剩余量应在 0 到规格总量之间"); correctionInput.requestFocus(); return;
            }
            if ((Item.TYPE_ELECTRONIC.equals(type) || Item.TYPE_OTHER.equals(type))
                    && (correction < 0 || correction > 100)) {
                toast("校正剩余寿命应在 0 到 100 之间"); correctionInput.requestFocus(); return;
            }
            if (correction < 0) {
                toast("校正值不能为负数"); correctionInput.requestFocus(); return;
            }
        }

        boolean typeChanged = !type.equals(item.type);
        item.name = name;
        item.type = type;
        item.photoPath = photoPath;
        item.specAmount = spec == null ? 0 : spec;
        item.unit = selectedUnit();
        item.purchaseDate = purchaseDate;
        item.purchaseSource = purchaseSourceInput.getText().toString().trim();
        item.purchaseUrl = purchaseUrlInput.getText().toString().trim();
        item.people = people;
        item.note = noteInput.getText().toString().trim();
        item.manualDaily = manualDaily == null ? 0 : Math.max(0, manualDaily);
        item.expectedLifeYears = lifeYears == null ? 0 : lifeYears;
        int intensityPos = intensitySpinner.getSelectedItemPosition();
        item.usageIntensity = INTENSITY_VALUES[
                intensityPos < 0 || intensityPos >= INTENSITY_VALUES.length ? 1 : intensityPos];
        item.batteryHealth = Item.TYPE_ELECTRONIC.equals(type) && battery != null ? battery : -1;
        item.warrantyDate = Item.TYPE_ELECTRONIC.equals(type) ? warrantyDate : 0;
        item.totalUses = Item.TYPE_SLOW.equals(type) && totalUses != null
                ? Math.max(0, totalUses) : 0;
        item.usesPerWeek = Item.TYPE_SLOW.equals(type) && usesPerWeek != null
                ? Math.max(0, usesPerWeek) : 0;
        item.replaceCycleDays = Item.TYPE_PERIODIC.equals(type) && cycle != null
                ? Math.max(0, (int) Math.round(cycle)) : 0;

        if (typeChanged) {
            // 类型变了，旧的 AI 估算与校正语义不再适用，清掉重新估算
            item.aiDaily = 0;
            item.aiRemaining = -1;
            item.aiPercent = -1;
            item.aiDailyWearPercent = 0;
            item.aiRemainingLabel = "";
            item.aiEndDate = 0;
            item.aiAction = "";
            item.aiReason = "";
            item.aiCheckedAt = 0;
            item.lastNotifiedAt = 0;
        }
        if (correction != null) {
            if (item.correctionAmount != correction || typeChanged) {
                Calendar c = Calendar.getInstance();
                Estimator.clearTime(c);
                item.correctionDate = c.getTimeInMillis();
            }
            item.correctionAmount = correction;
            item.estimateSource = "manual";
        } else {
            item.correctionAmount = -1;
            item.correctionDate = 0;
            if (!"ai".equals(item.estimateSource) || typeChanged) {
                item.estimateSource = item.manualDaily > 0 ? "manual" : "local";
            }
        }
        Store.get(this).save(item);
        Scheduler.schedule(this);
        toast("已保存");
        finish();
    }

    private void restock() {
        // 补货默认还是在老地方买：保留购买来源与链接（含表单里刚改还没保存的）
        if (purchaseSourceInput != null) {
            item.purchaseSource = purchaseSourceInput.getText().toString().trim();
        }
        if (purchaseUrlInput != null) {
            item.purchaseUrl = purchaseUrlInput.getText().toString().trim();
        }
        Calendar c = Calendar.getInstance();
        Estimator.clearTime(c);
        item.purchaseDate = c.getTimeInMillis();
        item.status = 0;
        item.correctionAmount = -1;
        item.correctionDate = 0;
        item.aiDaily = 0;
        item.aiRemaining = -1;
        item.aiPercent = -1;
        item.aiDailyWearPercent = 0;
        item.aiRemainingLabel = "";
        item.aiEndDate = 0;
        item.aiAction = "";
        item.aiReason = "";
        item.aiCheckedAt = 0;
        item.lastNotifiedAt = 0;
        if (Item.TYPE_ELECTRONIC.equals(item.type)) {
            item.batteryHealth = -1;
            item.warrantyDate = 0;
        }
        item.estimateSource = item.manualDaily > 0 ? "manual" : "local";
        Store.get(this).save(item);
        toast(Item.TYPE_DAILY.equals(item.type)
                ? "已补货，剩余量已重置为满格" : "已重置，重新开始计时");
        finish();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("删除「" + item.name + "」？")
                .setMessage("删除后无法恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        if (item.photoPath != null && !item.photoPath.isEmpty()) {
                            new File(item.photoPath).delete();
                        }
                        Store.get(EditActivity.this).delete(item.id);
                        toast("已删除");
                        finish();
                    }
                })
                .show();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
