package com.yg.cdrprobe;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ValueCallback;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam;

public class Entry extends XposedModule {
    private static final String TAG = "CDRProbe";
    private static final String WECHAT = "com.tencent.mm";
    private static final String HOST = "vocabgo.com";
    private static final String HOST2 = "sflep.com";
    private static final String PREFS_CFG = "cdrprobe_cfg";
    private static final String CLICK_JUDGE_JS = "(function(){var bs=document.querySelectorAll('.btn-list .button');if(bs[0]){bs[0].click();return 'clicked judge';}return 'no-button';})()";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicLong LAST_TRIGGER = new AtomicLong(0);
    private static final Object LOCK = new Object();
    private static volatile boolean polling = false;
    private static volatile String lastFp = "";
    private static volatile boolean receiverRegistered = false;
    private static volatile String lastSflepKey = "";
    private static volatile boolean llmBusy = false;
    private static volatile String lastVocabTopic = "";
    private static volatile String oauthState = "";
    private static volatile String lastReportToken = "";
    private static volatile String spellAnswerText = null;
    private static volatile boolean spellToastRunning = false;
    private static volatile Toast spellToast = null;
    private static volatile Toast answerToast = null;
    private boolean installed = false;

    void logg(String msg) {
        try { log(Log.INFO, TAG, msg); } catch (Throwable ignored) {}
        try { FileLog.add(TAG, msg); } catch (Throwable ignored) {}
    }

    private static String shortUrl(String u) {
        if (u == null) return "null";
        return u.length() > 160 ? u.substring(0, 160) + "..." : u;
    }

    private static String clip(String s, int n) {
        if (s == null) return "null";
        return s.length() > n ? s.substring(0, n) + "..." : s;
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        try {
            if (!WECHAT.equals(param.getPackageName()) || installed) return;
            installed = true;
            XposedLog.entry = this;
            logg("hook-session start pkg=" + param.getPackageName() + " api=" + getApiVersion());
            ClassLoader cl = param.getClassLoader();
            hookLoadUrl(cl, "com.tencent.xweb.WebView");
            hookLoadUrl(cl, "com.tencent.mm.ui.widget.MMWebView");
            hookLoadUrl(cl, "com.tencent.mm.plugin.webview.ui.tools.widget.MMWebViewWithJsApi");
            hookResume(cl, "com.tencent.mm.plugin.webview.ui.tools.WebViewUI");
            hookResume(cl, "com.tencent.mm.plugin.webview.ui.tools.MMWebViewUI");
            logg("hook-session done");
        } catch (Throwable t) { logg("onPackageReady err " + t); }
    }

    private void hookLoadUrl(ClassLoader cl, final String clsName) {
        try {
            final Class<?> c = Class.forName(clsName, false, cl);
            try {
                final Method m = c.getMethod("loadUrl", String.class);
                hook(m).intercept(chain -> {
                    Object r = chain.proceed();
                    try {
                        String url = (String) chain.getArg(0);
                        logg("loadUrl [" + clsName.substring(clsName.lastIndexOf('.') + 1) + "] " + shortUrl(url));
                        captureState(url);
                        try { Context ctx = currentApp(); if (ctx != null) ensureReceiver(ctx); } catch (Throwable ignored) {}
                        if (url != null && (url.contains(HOST) || url.contains(HOST2))) scheduleProbe(chain.getThisObject(), url);
                    } catch (Throwable t) { logg("loadUrl cb err " + t); }
                    return r;
                });
                logg("hooked loadUrl: " + clsName);
            } catch (Throwable t) { logg("hook loadUrl(String) fail " + clsName + ": " + t); }
            try {
                final Method m2 = c.getMethod("loadUrl", String.class, Map.class);
                hook(m2).intercept(chain -> {
                    Object r = chain.proceed();
                    try {
                        String url = (String) chain.getArg(0);
                        if (url != null && (url.contains(HOST) || url.contains(HOST2))) scheduleProbe(chain.getThisObject(), url);
                    } catch (Throwable t) {}
                    return r;
                });
            } catch (Throwable ignored) {}
        } catch (Throwable t) {
            logg("hook loadUrl fail " + clsName + ": " + t);
        }
    }

    private void hookResume(ClassLoader cl, final String clsName) {
        try {
            final Class<?> c = Class.forName(clsName, false, cl);
            final Method m = c.getMethod("onResume");
            hook(m).intercept(chain -> {
                Object r = chain.proceed();
                try {
                    final Object o = chain.getThisObject();
                    if (o instanceof Activity) {
                        try { FileLog.setApp(((Activity) o).getApplicationContext()); } catch (Throwable ignored) {}
                        try { ensureReceiver(((Activity) o).getApplicationContext()); } catch (Throwable ignored) {}
                        logg("resume " + clsName.substring(clsName.lastIndexOf('.') + 1));
                        MAIN.postDelayed(new Runnable() {
                            @Override public void run() { scanViews((Activity) o, 0); }
                        }, 1200);
                    }
                } catch (Throwable t) { logg("resume cb err " + t); }
                return r;
            });
            logg("hooked onResume: " + clsName);
        } catch (Throwable t) {
            logg("hook onResume fail " + clsName + ": " + t);
        }
    }

    private static void scanViews(Activity act, int depth) {
        if (act == null || depth > 60) return;
        try {
            View root = act.getWindow().getDecorView();
            scanNode(root, depth);
        } catch (Throwable t) { XposedLog.msg("scan err " + t); }
    }

    private static void scanNode(View v, int depth) {
        if (v == null || depth > 60) return;
        try {
            String cn = v.getClass().getName();
            if (cn.contains("WebView") && hasEval(v)) {
                String url = getUrl(v);
                XposedLog.msg("found webview " + cn + " url=" + shortUrl(url));
                if (url != null && (url.contains(HOST) || url.contains(HOST2))) scheduleProbe(v, url);
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) scanNode(g.getChildAt(i), depth + 1);
            }
        } catch (Throwable ignored) {}
    }

    private static boolean hasEval(Object wv) {
        try { wv.getClass().getMethod("evaluateJavascript", String.class, ValueCallback.class); return true; }
        catch (Throwable t) { return false; }
    }

    private static String getUrl(Object wv) {
        try {
            Object r = wv.getClass().getMethod("getUrl").invoke(wv);
            return r instanceof String ? (String) r : null;
        } catch (Throwable t) { return null; }
    }

    private static void scheduleProbe(final Object wv, final String url) {
        long now = SystemClock.elapsedRealtime();
        long last = LAST_TRIGGER.get();
        if (now >= last && now - last < 1500) return;
        LAST_TRIGGER.set(now);
        XposedLog.msg("schedule probe url=" + shortUrl(url));
        startLoop(wv);
    }

    private static void startLoop(final Object wv) {
        synchronized (LOCK) {
            if (polling) return;
            polling = true;
            lastFp = "";
        }
        pollStep(wv, 0);
    }

    private static void pollStep(final Object wv, final int n) {
        if (n > 6000) { stopPoll(); return; }
        try {
            if (wv instanceof View && !((View) wv).isAttachedToWindow()) { stopPoll(); return; }
        } catch (Throwable ignored) {}
        final Method m;
        try { m = wv.getClass().getMethod("evaluateJavascript", String.class, ValueCallback.class); }
        catch (Throwable t) { XposedLog.msg("probe getMethod err " + t); stopPoll(); return; }
        String js = ProbeJs.JS;
        try {
            String u = getUrl(wv);
            if (u != null && u.contains(HOST2)) js = SflepJs.JS;
        } catch (Throwable ignored) {}
        final String fjs = js;
        MAIN.post(new Runnable() {
            @Override public void run() {
                try {
                    m.invoke(wv, fjs, new ValueCallback<String>() {
                        @Override public void onReceiveValue(String value) {
                            try { handleResult(value, wv); } catch (Throwable ignored) {}
                            MAIN.postDelayed(new Runnable() {
                                @Override public void run() { pollStep(wv, n + 1); }
                            }, 1200);
                        }
                    });
                } catch (Throwable t) { XposedLog.msg("eval err " + t); stopPoll(); }
            }
        });
    }

    private static void stopPoll() {
        synchronized (LOCK) { polling = false; lastFp = ""; }
    }

    private static void handleResult(String value, Object wv) {
        if (value == null) return;
        String fp = value;
        String logValue = value;
        try {
            Object outer = new JSONTokener(value).nextValue();
            if (outer instanceof String) {
                String json = (String) outer;
                JSONObject jo = new JSONObject(json);
                String f = jo.optString("fp", "");
                fp = f.length() > 0 ? f : json;
                String st = jo.optString("state", "");
                if (st.length() > 0) oauthState = st;
                handleVocab(jo, wv);
                handleLoginReport(jo);
                if (jo.has("tok") || jo.has("sess") || jo.has("li")) {
                    JSONObject jc = new JSONObject(jo.toString());
                    jc.remove("tok");
                    jc.remove("sess");
                    jc.remove("li");
                    logValue = jc.toString();
                } else {
                    logValue = json;
                }
            }
        } catch (Throwable ignored) {}
        if (!fp.equals(lastFp)) {
            lastFp = fp;
            XposedLog.msg("JS_RESULT " + clip(logValue, 16000));
        }
    }

    private static void captureState(String url) {
        try {
            if (url == null) return;
            Matcher mm = Pattern.compile("[?&]state=([^&#]+)").matcher(url);
            if (mm.find()) {
                String s = mm.group(1);
                try { s = java.net.URLDecoder.decode(s, "UTF-8"); } catch (Throwable ignored) {}
                if (s.length() > 0 && s.length() < 200) oauthState = s;
            }
        } catch (Throwable ignored) {}
    }

    private static void handleLoginReport(JSONObject jo) {
        try {
            final String tok = jo.optString("tok", "");
            if (tok.length() == 0) return;
            if (tok.equals(lastReportToken)) return;
            Context c = currentApp();
            if (c == null) return;
            SharedPreferences sp = c.getSharedPreferences(PREFS_CFG, Context.MODE_PRIVATE);
            final String report = sp.getString("report", "");
            lastReportToken = tok;
            String st = jo.optString("state", "");
            if (st.length() == 0) st = oauthState;
            final String stf = st;
            XposedLog.msg("LOGIN_TOKEN ready state=" + stf + " reportUrl=" + (report.length() > 0) + " tokenLen=" + tok.length());
            if (report.length() == 0) return;
            final JSONObject body = new JSONObject();
            body.put("state", stf);
            body.put("token", tok);
            body.put("session", jo.optString("sess", ""));
            body.put("loginInfo", jo.optString("li", ""));
            body.put("href", jo.optString("loc", ""));
            body.put("at", System.currentTimeMillis());
            new Thread(new Runnable() {
                @Override public void run() { postJson(report, body); }
            }).start();
        } catch (Throwable t) { XposedLog.msg("login report err " + t); }
    }

    private static void postJson(String url, JSONObject body) {
        HttpURLConnection c = null;
        try {
            URL u = new URL(url);
            c = (HttpURLConnection) u.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] out = body.toString().getBytes("UTF-8");
            c.setFixedLengthStreamingMode(out.length);
            OutputStream os = c.getOutputStream();
            os.write(out);
            os.flush();
            os.close();
            int code = c.getResponseCode();
            try {
                InputStream is = code >= 200 && code < 400 ? c.getInputStream() : c.getErrorStream();
                if (is != null) {
                    byte[] buf = new byte[512];
                    int n = is.read(buf);
                    is.close();
                    XposedLog.msg("login report http=" + code + " resp=" + (n > 0 ? clip(new String(buf, 0, n, "UTF-8"), 200) : ""));
                } else {
                    XposedLog.msg("login report http=" + code);
                }
            } catch (Throwable ignored) {}
        } catch (Throwable t) {
            XposedLog.msg("login report post err " + t);
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static Context currentApp() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object a = at.getMethod("currentApplication").invoke(null);
            if (a instanceof Context) return (Context) a;
        } catch (Throwable ignored) {}
        return null;
    }

    private static void ensureReceiver(Context ctx) {
        if (receiverRegistered) return;
        synchronized (LOCK) {
            if (receiverRegistered) return;
            try {
                BroadcastReceiver r = new BroadcastReceiver() {
                    @Override public void onReceive(Context context, Intent intent) {
                        try {
                            SharedPreferences sp = context.getSharedPreferences(PREFS_CFG, Context.MODE_PRIVATE);
                            String b = intent.getStringExtra("base");
                            String m = intent.getStringExtra("model");
                            String k = intent.getStringExtra("key");
                            String rep = intent.getStringExtra("report");
                            boolean auto = intent.getBooleanExtra("auto", false);
                            boolean probeOnly = intent.getBooleanExtra("probeOnly", true);
                            sp.edit().putString("base", b == null ? "" : b)
                                      .putString("model", m == null ? "" : m)
                                      .putString("key", k == null ? "" : k)
                                      .putString("report", rep == null ? "" : rep)
                                      .putBoolean("auto", auto)
                                      .putBoolean("probeOnly", probeOnly).apply();
                            XposedLog.msg("config received base=" + shortUrl(b) + " model=" + m
                                    + " keyLen=" + (k == null ? 0 : k.length()) + " report=" + shortUrl(rep) + " auto=" + auto + " probeOnly=" + probeOnly);
                        } catch (Throwable t) { XposedLog.msg("config receiver err " + t); }
                    }
                };
                IntentFilter f = new IntentFilter("com.yg.cdrprobe.CONFIG");
                if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, Context.RECEIVER_EXPORTED);
                else ctx.registerReceiver(r, f);
                receiverRegistered = true;
                XposedLog.msg("config receiver registered");
            } catch (Throwable t) { XposedLog.msg("register receiver err " + t); }
        }
    }

    private static String buildPrompt(String word, JSONArray choices) {
        StringBuilder sb = new StringBuilder();
        sb.append("Choose the correct Chinese meaning of the English word.\nWord: ").append(word).append("\nOptions:\n");
        for (int i = 0; i < choices.length(); i++) {
            sb.append(i).append(". ").append(choices.optString(i, "")).append('\n');
        }
        sb.append("Reply with ONLY the option index number (0-").append(choices.length() - 1).append(").");
        return sb.toString();
    }

    private static int parseIndex(String s, int n) {
        if (s == null) return -1;
        Matcher m = Pattern.compile("\\d+").matcher(s);
        while (m.find()) {
            try {
                int v = Integer.parseInt(m.group());
                if (v >= 0 && v < n) return v;
            } catch (Throwable ignored) {}
        }
        Matcher a = Pattern.compile("\\b([A-Da-d])\\b").matcher(s);
        if (a.find()) {
            int v = Character.toUpperCase(a.group(1).charAt(0)) - 'A';
            if (v >= 0 && v < n) return v;
        }
        return -1;
    }

    private static String httpPost(String urlStr, String apiKey, String model, String prompt) throws Exception {
        URL u = new URL(urlStr);
        HttpURLConnection c = (HttpURLConnection) u.openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(45000);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Authorization", "Bearer " + apiKey);
        c.setDoOutput(true);
        JSONObject body = new JSONObject();
        body.put("model", model);
        JSONArray msgs = new JSONArray();
        JSONObject m1 = new JSONObject();
        m1.put("role", "user");
        m1.put("content", prompt);
        msgs.put(m1);
        body.put("messages", msgs);
        body.put("temperature", 0);
        byte[] out = body.toString().getBytes("UTF-8");
        OutputStream os = c.getOutputStream();
        os.write(out);
        os.flush();
        os.close();
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        StringBuilder sb = new StringBuilder();
        if (is != null) {
            BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            String ln;
            while ((ln = br.readLine()) != null) sb.append(ln);
            br.close();
        }
        String resp = sb.toString();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + " " + clip(resp, 300));
        JSONObject r = new JSONObject(resp);
        JSONArray ch = r.optJSONArray("choices");
        if (ch == null || ch.length() == 0) throw new Exception("no choices: " + clip(resp, 300));
        JSONObject msg = ch.getJSONObject(0).optJSONObject("message");
        return msg == null ? "" : msg.optString("content", "");
    }

    private static void evalJs(final Object wv, final String js) {
        MAIN.post(new Runnable() {
            @Override public void run() {
                try {
                    Method m = wv.getClass().getMethod("evaluateJavascript", String.class, ValueCallback.class);
                    m.invoke(wv, js, new ValueCallback<String>() {
                        @Override public void onReceiveValue(String v) { XposedLog.msg("EVAL_RESULT " + clip(v, 300)); }
                    });
                } catch (Throwable t) { XposedLog.msg("evalJs err " + t); }
            }
        });
    }

    private static void handleSflep(JSONObject o, final Object wv) {
        try {
            Context c = currentApp();
            if (c == null) return;
            SharedPreferences sp = c.getSharedPreferences(PREFS_CFG, Context.MODE_PRIVATE);
            if (sp.getBoolean("probeOnly", true)) return;
            if (!sp.getBoolean("auto", false)) return;
            if (o.optBoolean("isFinishTest", false) || o.optBoolean("showDialogResult", false)) {
                XposedLog.msg("sflep: finished");
                return;
            }
            boolean begin = o.optBoolean("begin", false);
            String word = o.optString("word", "");
            JSONArray choices = o.optJSONArray("choices");
            if (!begin) {
                String key = "judge|" + word;
                if (!key.equals(lastSflepKey)) {
                    lastSflepKey = key;
                    evalJs(wv, CLICK_JUDGE_JS);
                    XposedLog.msg("sflep: judge click word=" + word);
                }
                return;
            }
            if (choices == null || choices.length() == 0) return;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < choices.length(); i++) { if (i > 0) sb.append('|'); sb.append(choices.optString(i, "")); }
            final String key = "choice|" + word + "|" + sb;
            if (key.equals(lastSflepKey)) return;
            if (llmBusy) return;
            final String base = sp.getString("base", "");
            final String model = sp.getString("model", "");
            final String keyApi = sp.getString("key", "");
            if (base.length() == 0 || model.length() == 0 || keyApi.length() == 0) {
                XposedLog.msg("sflep: no model config (base/model/key)");
                return;
            }
            lastSflepKey = key;
            llmBusy = true;
            final String fWord = word;
            final JSONArray fChoices = choices;
            final Object fwv = wv;
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        String prompt = buildPrompt(fWord, fChoices);
                        String ans = httpPost(base, keyApi, model, prompt);
                        int idx = parseIndex(ans, fChoices.length());
                        XposedLog.msg("sflep: llm " + fWord + " -> " + clip(ans, 80) + " idx=" + idx);
                        if (idx >= 0) {
                            String js = "(function(){var bs=document.querySelectorAll('.choice-list .button');if(bs[" + idx + "]){bs[" + idx + "].click();return 'clicked " + idx + "';}return 'no-button';})()";
                            evalJs(fwv, js);
                        }
                    } catch (Throwable t) {
                        XposedLog.msg("sflep: llm err " + t);
                        lastSflepKey = "";
                    } finally {
                        llmBusy = false;
                    }
                }
            }).start();
        } catch (Throwable t) { XposedLog.msg("sflep handler err " + t); }
    }

    private static void handleVocab(JSONObject o, final Object wv) {
        try {
            String tf = o.optString("topicFull", "");
            if (tf.length() == 0) return;
            JSONObject t;
            try { t = new JSONObject(tf); } catch (Throwable e) { XposedLog.msg("vocab: topicFull parse err"); return; }
            final String code = t.optString("topic_code", "");
            if (code.length() == 0) return;
            if (code.equals(lastVocabTopic)) return;
            stopSpellToast();
            Context c = currentApp();
            if (c == null) return;
            SharedPreferences sp = c.getSharedPreferences(PREFS_CFG, Context.MODE_PRIVATE);
            final String base = sp.getString("base", "");
            final String model = sp.getString("model", "");
            final String key = sp.getString("key", "");
            if (base.length() == 0 || model.length() == 0 || key.length() == 0) {
                XposedLog.msg("vocab: no model config");
                lastVocabTopic = code;
                return;
            }
            lastVocabTopic = code;
            final String prompt = buildVocabPrompt(t);
            final int mode = t.optInt("topic_mode", -1);
            new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        String ansRaw = httpPost(base, key, model, prompt);
                        String disp = formatAnswer(t, ansRaw);
                        XposedLog.msg("ANSWER mode=" + mode + " code=" + clip(code, 14) + " -> " + clip(disp, 400));
                        final String fd = disp;
                        if (isSpellMode(mode)) {
                            startSpellToast(disp);
                        } else {
                            MAIN.post(new Runnable() {
                                @Override public void run() {
                                    showAnswerToast(c, fd);
                                }
                            });
                        }
                    } catch (Throwable e) {
                        XposedLog.msg("vocab llm err " + e);
                        lastVocabTopic = "";
                    }
                }
            }).start();
        } catch (Throwable e) { XposedLog.msg("handleVocab err " + e); }
    }

    private static void showAnswerToast(Context c, String answer) {
        try {
            if (answerToast != null) answerToast.cancel();
            answerToast = Toast.makeText(c, "答案: " + answer, Toast.LENGTH_LONG);
            answerToast.show();
            return;
        } catch (Throwable ignored) {}
        try {
            int dp = (int) (c.getResources().getDisplayMetrics().density + 0.5f);
            Toast t = new Toast(c);
            t.setDuration(Toast.LENGTH_LONG);
            LinearLayout root = new LinearLayout(c);
            root.setOrientation(LinearLayout.HORIZONTAL);
            root.setPadding(18 * dp, 12 * dp, 18 * dp, 12 * dp);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xF2181818);
            bg.setCornerRadius(18 * dp);
            bg.setStroke(1 * dp, 0x6610B981);
            root.setBackground(bg);
            TextView label = new TextView(c);
            label.setText("答案");
            label.setTextColor(0xFF34D399);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            label.setGravity(Gravity.CENTER_VERTICAL);
            root.addView(label);
            TextView tv = new TextView(c);
            tv.setText(answer);
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setPadding(12 * dp, 0, 0, 0);
            tv.setMaxWidth((int) (c.getResources().getDisplayMetrics().widthPixels * 0.86));
            root.addView(tv);
            t.setView(root);
            try { if (answerToast != null) answerToast.cancel(); } catch (Throwable ignored) {}
            answerToast = t;
            t.show();
        } catch (Throwable e) {
            try { Toast.makeText(c, answer, Toast.LENGTH_LONG).show(); } catch (Throwable ignored) {}
        }
    }

    private static boolean isSpellMode(int mode) {
        return mode == 51 || mode == 52 || mode == 53 || mode == 54 || mode == 55 || mode == 56 || mode == 73;
    }

    private static final Runnable SPELL_TOAST_LOOP = new Runnable() {
        @Override public void run() {
            try {
                String t = spellAnswerText;
                if (t == null) { spellToastRunning = false; return; }
                Context c = currentApp();
                if (c != null) {
                    showAnswerToast(c, t);
                }
                MAIN.postDelayed(this, 3000);
            } catch (Throwable e) { spellToastRunning = false; }
        }
    };

    private static void startSpellToast(String text) {
        spellAnswerText = text;
        if (spellToastRunning) return;
        spellToastRunning = true;
        MAIN.post(SPELL_TOAST_LOOP);
    }

    private static void stopSpellToast() {
        spellAnswerText = null;
        spellToastRunning = false;
        try { if (spellToast != null) { spellToast.cancel(); spellToast = null; } } catch (Throwable ignored) {}
        try { if (answerToast != null) { answerToast.cancel(); answerToast = null; } } catch (Throwable ignored) {}
    }

    private static String buildVocabPrompt(JSONObject t) {
        int mode = t.optInt("topic_mode", -1);
        String showTip = t.optString("show_tip", "");
        String tips = t.optString("tips", "");
        JSONObject slim = new JSONObject();
        try {
            slim.put("topic_mode", mode);
            slim.put("show_tip", showTip);
            slim.put("tips", tips);
            slim.put("stem", t.opt("stem"));
            slim.put("options", t.opt("options"));
            slim.put("w_len", t.optInt("w_len", 0));
            slim.put("w_lens", t.opt("w_lens"));
            slim.put("w_tip", t.optString("w_tip", ""));
            slim.put("answer_num", t.optInt("answer_num", 1));
            slim.put("example_item", t.opt("example_item"));
        } catch (Throwable ignored) {}
        String rule;
        if (mode == 32) rule = "词序题：answer 按正确顺序给出单词数组；display 给出完整短语/句子。";
        else if (mode == 31) rule = "多选搭配题：index 给出所有正确选项下标（从0开始，数量为 answer_num）；display 列出选项文本。";
        else if (mode == 51 || mode == 52 || mode == 53 || mode == 54 || mode == 55 || mode == 56 || mode == 73)
            rule = "拼写题：answer 给出应填写的完整单词（每空一个，参考 w_lens 的字数提示）；display 给出完整答案。";
        else rule = "选择题：index 给出正确选项下标（从0开始）；display 给出选项文本。若选项有 sub_options，答案取其中的正确词形，并在 answer 里给出该词。";
        return "你是英语词汇考试答题助手。请依据下面题目数据直接给出正确答案。\n"
                + "题型提示：" + showTip + " " + tips + "\n"
                + "题目数据(JSON)：" + slim.toString() + "\n"
                + "规则：" + rule + "\n"
                + "只输出一行 JSON，不要 markdown，不要解释：\n"
                + "{\"index\":[0],\"answer\":[\"...\"],\"display\":\"...\"}";
    }

    private static String formatAnswer(JSONObject t, String raw) {
        String disp = "";
        JSONArray idx = null, ans = null;
        try {
            int a = raw.indexOf('{'), b = raw.lastIndexOf('}');
            if (a >= 0 && b > a) {
                JSONObject r = new JSONObject(raw.substring(a, b + 1));
                disp = r.optString("display", "");
                idx = r.optJSONArray("index");
                ans = r.optJSONArray("answer");
            }
        } catch (Throwable ignored) {}
        StringBuilder sb = new StringBuilder();
        JSONArray opts = t.optJSONArray("options");
        if (idx != null && opts != null && idx.length() > 0) {
            for (int k = 0; k < idx.length(); k++) {
                int i = idx.optInt(k, -1);
                if (i >= 0 && i < opts.length()) {
                    JSONObject op = opts.optJSONObject(i);
                    String txt = op == null ? "" : op.optString("content", "");
                    if (sb.length() > 0) sb.append(" | ");
                    sb.append((char) ('A' + i)).append(") ").append(txt);
                }
            }
        }
        if (sb.length() == 0 && ans != null) {
            for (int k = 0; k < ans.length(); k++) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(ans.optString(k, ""));
            }
        }
        if (sb.length() == 0) sb.append(disp);
        if (sb.length() == 0) sb.append("模型: ").append(clip(raw, 120));
        return sb.toString();
    }
}
