package com.itemreminder.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class AiConfigActivity extends Activity {
    private EditText providerInput, baseUrlInput, apiKeyInput, modelInput;
    private Spinner formatSpinner;
    private TextView resultView;
    private Button testButton;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Prefs prefs = new Prefs(this);

        LinearLayout root = Ui.column(this);
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 24), Ui.dp(this, 20), Ui.dp(this, 32));
        root.addView(Ui.header(this, "AI 接口配置",
                "填好后保存即可使用，API Key 会加密保存在本机", true));

        root.addView(Ui.label(this, "供应商名字"));
        providerInput = Ui.input(this, "供应商名字", prefs.provider(), InputType.TYPE_CLASS_TEXT);
        root.addView(providerInput);

        root.addView(Ui.label(this, "Base URL"));
        baseUrlInput = Ui.input(this, "https://api.example.com/v1", prefs.baseUrl(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        root.addView(baseUrlInput);

        root.addView(Ui.label(this, "API 格式"));
        formatSpinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_dropdown_item, Prefs.FORMAT_LABELS);
        formatSpinner.setAdapter(adapter);
        formatSpinner.setBackground(Ui.roundedStroke(android.graphics.Color.WHITE, Ui.LINE,
                Ui.dp(this, 1), Ui.dp(this, 12)));
        formatSpinner.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        for (int i = 0; i < Prefs.FORMATS.length; i++) {
            if (Prefs.FORMATS[i].equals(prefs.format())) formatSpinner.setSelection(i);
        }
        formatSpinner.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(formatSpinner);

        TextView formatHint = Ui.text(this,
                "anthropic：请求 {Base URL}/messages\n"
                        + "chat completions：请求 {Base URL}/chat/completions\n"
                        + "responses：请求 {Base URL}/responses\n"
                        + "Base URL 末尾不用加斜杠；如果填的是完整接口地址，也不会重复拼接。",
                13, Ui.MUTED, false);
        Ui.setMargins(formatHint, this, 0, 8, 0, 0);
        root.addView(formatHint);

        root.addView(Ui.label(this, "API Key"));
        apiKeyInput = Ui.input(this, "输入 API Key", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(apiKeyInput);
        if (prefs.hasApiKey()) {
            TextView saved = Ui.text(this, "已保存 API Key（加密存储），留空则不修改，输入新 Key 则覆盖。",
                    13, Ui.MUTED, false);
            Ui.setMargins(saved, this, 0, 6, 0, 0);
            root.addView(saved);
        }

        root.addView(Ui.label(this, "AI 模型"));
        modelInput = Ui.input(this, "模型 ID", prefs.model(), InputType.TYPE_CLASS_TEXT);
        root.addView(modelInput);

        Button save = Ui.primaryButton(this, "保存");
        Ui.setMargins(save, this, 0, 26, 0, 0);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (saveConfig(prefs, true)) finish();
            }
        });
        root.addView(save);

        testButton = Ui.secondaryButton(this, "测试连接");
        Ui.setMargins(testButton, this, 0, 12, 0, 0);
        testButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { testConnection(prefs); }
        });
        root.addView(testButton);

        resultView = Ui.text(this, "", 14, Ui.MUTED, false);
        Ui.setMargins(resultView, this, 0, 14, 0, 0);
        root.addView(resultView);

        if (prefs.aiConfigured() || prefs.hasApiKey()) {
            Button clear = Ui.dangerButton(this, "清除 AI 配置");
            Ui.setMargins(clear, this, 0, 20, 0, 0);
            clear.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    new AlertDialog.Builder(AiConfigActivity.this)
                            .setTitle("清除 AI 配置？")
                            .setMessage("供应商、Base URL、API Key 和模型都会被删除，之后将使用本地估算。")
                            .setNegativeButton("取消", null)
                            .setPositiveButton("清除", new DialogInterface.OnClickListener() {
                                @Override public void onClick(DialogInterface d, int which) {
                                    prefs.clearAi();
                                    Toast.makeText(AiConfigActivity.this, "已清除",
                                            Toast.LENGTH_SHORT).show();
                                    finish();
                                }
                            })
                            .show();
                }
            });
            root.addView(clear);
        }

        setContentView(Ui.scroll(this, root));
    }

    private String selectedFormat() {
        int pos = formatSpinner.getSelectedItemPosition();
        if (pos < 0 || pos >= Prefs.FORMATS.length) pos = 1;
        return Prefs.FORMATS[pos];
    }

    private AiClient.Config currentConfig(Prefs prefs) {
        AiClient.Config cfg = new AiClient.Config();
        cfg.provider = providerInput.getText().toString().trim();
        cfg.baseUrl = baseUrlInput.getText().toString().trim();
        cfg.format = selectedFormat();
        String key = apiKeyInput.getText().toString().trim();
        cfg.apiKey = key.isEmpty() ? prefs.apiKey() : key;
        cfg.model = modelInput.getText().toString().trim();
        return cfg;
    }

    private boolean saveConfig(Prefs prefs, boolean toast) {
        AiClient.Config cfg = currentConfig(prefs);
        if (cfg.baseUrl.isEmpty()) { showResult("请填写 Base URL", true); return false; }
        if (!cfg.baseUrl.startsWith("http://") && !cfg.baseUrl.startsWith("https://")) {
            showResult("Base URL 应以 https:// 或 http:// 开头", true);
            return false;
        }
        if (cfg.model.isEmpty()) { showResult("请填写模型 ID", true); return false; }
        if (cfg.apiKey.isEmpty()) { showResult("请输入 API Key", true); return false; }
        prefs.saveAi(cfg.provider, cfg.baseUrl, cfg.format,
                apiKeyInput.getText().toString().trim(), cfg.model);
        if (prefs.apiKey().isEmpty()) {
            showResult("API Key 加密保存失败，请重试", true);
            return false;
        }
        if (toast) Toast.makeText(this, "AI 接口配置已保存", Toast.LENGTH_SHORT).show();
        return true;
    }

    private void testConnection(final Prefs prefs) {
        final AiClient.Config cfg = currentConfig(prefs);
        if (!cfg.complete()) {
            showResult("请先填完整 Base URL、API Key 和模型 ID，再测试连接。", true);
            return;
        }
        testButton.setEnabled(false);
        testButton.setText("测试中…");
        showResult("正在连接 " + AiClient.endpoint(cfg.baseUrl, cfg.format) + " …", false);
        new Thread(new Runnable() {
            @Override public void run() {
                String message;
                boolean error;
                try {
                    String reply = AiClient.testConnection(cfg);
                    message = "连接成功，模型已响应" + (reply.isEmpty() ? "" : "：" + reply)
                            + "\n记得点「保存」让配置生效。";
                    error = false;
                } catch (AiClient.AiException e) {
                    message = "连接失败：" + e.getMessage();
                    error = true;
                }
                final String msg = message;
                final boolean isError = error;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        testButton.setEnabled(true);
                        testButton.setText("测试连接");
                        showResult(msg, isError);
                    }
                });
            }
        }).start();
    }

    private void showResult(String s, boolean error) {
        resultView.setText(s);
        resultView.setTextColor(error ? Ui.RED : Ui.TEAL_DARK);
    }
}
