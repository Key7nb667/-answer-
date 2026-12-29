package com.yg.cdrprobe;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private EditText etBase, etModel, etKey, etReport;
    private TextView tvStatus;
    private SharedPreferences prefs;

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private TextView text(String s, int size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private TextView fieldLabel(String s) {
        TextView tv = text(s, 12, 0xFF6B7280, false);
        tv.setPadding(0, dp(10), 0, dp(4));
        return tv;
    }

    private EditText input(String value, String hint, int inputType) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setHint(hint);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        e.setSingleLine(true);
        e.setTextColor(0xFF111827);
        e.setHintTextColor(0xFF9CA3AF);
        e.setInputType(inputType);
        e.setBackground(bg(0xFFF3F4F6, 10));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        return e;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("cdrprobe_ui", MODE_PRIVATE);

        ScrollView root = new ScrollView(this);
        root.setBackgroundColor(0xFFF5F6F8);
        root.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(24), dp(18), dp(30));

        content.addView(text("CDRProbe", 26, 0xFF111827, true));
        TextView sub = text("词达人答题助手 · v1.1", 13, 0xFF6B7280, false);
        sub.setPadding(0, dp(4), 0, dp(18));
        content.addView(sub);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(bg(0xFFFFFFFF, 18));
        card.setElevation(dp(2));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(14);
        card.setLayoutParams(cardLp);
        card.addView(text("模型配置", 16, 0xFF111827, true));
        TextView h = text("OpenAI 兼容的 /chat/completions 接口，用于生成答案", 12, 0xFF6B7280, false);
        h.setPadding(0, dp(4), 0, dp(6));
        card.addView(h);

        card.addView(fieldLabel("接口地址"));
        etBase = input(prefs.getString("base", "https://api.deepseek.com/chat/completions"),
                "https://api.deepseek.com/chat/completions",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        card.addView(etBase);

        card.addView(fieldLabel("模型名称"));
        etModel = input(prefs.getString("model", "deepseek-flash"), "deepseek-flash",
                InputType.TYPE_CLASS_TEXT);
        card.addView(etModel);

        card.addView(fieldLabel("API Key"));
        etKey = input(prefs.getString("key", ""), "sk-...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(etKey);

        card.addView(fieldLabel("登录态回传地址（服务器，可选）"));
        etReport = input(prefs.getString("report", ""), "https://your.domain/api/cdr_report",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        card.addView(etReport);
        content.addView(card);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(16), dp(14), dp(16), dp(14));
        info.setBackground(bg(0xFFECFDF5, 16));
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        infoLp.bottomMargin = dp(16);
        info.setLayoutParams(infoLp);
        info.addView(text("当前行为", 13, 0xFF065F46, true));
        TextView ib = text("• 只读取题目并弹出答案（Toast），不点击、不提交\n• 保存后需在微信中重新打开词达人页面\n• 若更换模型 / Key，建议强停微信后重开", 12, 0xFF065F46, false);
        ib.setPadding(0, dp(6), 0, 0);
        ib.setLineSpacing(dp(2), 1f);
        info.addView(ib);
        content.addView(info);

        Button save = new Button(this);
        save.setText("保存并发送给模块");
        save.setAllCaps(false);
        save.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        save.setTypeface(Typeface.DEFAULT_BOLD);
        save.setTextColor(0xFFFFFFFF);
        save.setBackground(bg(0xFF10B981, 14));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        bp.bottomMargin = dp(14);
        save.setLayoutParams(bp);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveAndSend(); }
        });
        content.addView(save);

        tvStatus = text("", 13, 0xFF6B7280, false);
        tvStatus.setLineSpacing(dp(2), 1f);
        content.addView(tvStatus);
        tvStatus.setText("当前接口：" + etBase.getText().toString()
                + "\n模型：" + etModel.getText().toString());

        root.addView(content);
        setContentView(root);
    }

    private void saveAndSend() {
        String b = etBase.getText().toString().trim();
        String m = etModel.getText().toString().trim();
        String k = etKey.getText().toString().trim();
        String rep = etReport.getText().toString().trim();
        if (b.length() == 0 || m.length() == 0 || k.length() == 0) {
            tvStatus.setText("请先填写接口地址、模型名称和 API Key。");
            return;
        }
        prefs.edit().putString("base", b).putString("model", m).putString("key", k).putString("report", rep)
                .putBoolean("auto", false).putBoolean("probeOnly", true).apply();
        try {
            Intent i = new Intent("com.yg.cdrprobe.CONFIG");
            i.setPackage("com.tencent.mm");
            i.putExtra("base", b);
            i.putExtra("model", m);
            i.putExtra("key", k);
            i.putExtra("report", rep);
            i.putExtra("auto", false);
            i.putExtra("probeOnly", true);
            sendBroadcast(i);
            tvStatus.setText("✔ 已保存并发送给微信模块\n接口：" + b + "\n模型：" + m
                    + "\nAPI Key：已设置（" + k.length() + " 位）\n回传地址：" + (rep.length() > 0 ? rep : "未设置"));
        } catch (Throwable t) {
            tvStatus.setText("发送失败：" + t);
        }
    }
}
