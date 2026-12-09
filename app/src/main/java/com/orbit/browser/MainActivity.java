package com.orbit.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ProfileStore;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.webkit.URLUtil;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

public class MainActivity extends Activity {
    static final int BG = 0xFF0F1117, PANEL = 0xFF161923, FIELD = 0xFF222633, ACC = 0xFF6C8CFF;
    static final int PBG = 0xFF1A1426, PFIELD = 0xFF2B2440;
    static final String[] ENG = {"DuckDuckGo", "Google", "Brave Search"};
    static final String[] SEARCH = {"https://duckduckgo.com/?q=", "https://www.google.com/search?q=", "https://search.brave.com/search?q="};
    static final String[] HOME = {"https://duckduckgo.com", "https://www.google.com", "https://search.brave.com"};

    static class Tab {
        WebView web;
        String url = "";
        String title = "Новая вкладка";
        boolean priv;
        Bitmap thumb;
    }

    ArrayList<Tab> tabs = new ArrayList<>();
    Tab cur;
    FrameLayout rootFrame, content;
    LinearLayout switcher;
    GridLayout grid;
    TextView tabCount, hdrN, hdrP, empty;
    EditText bar;
    ProgressBar pb;
    boolean swShown = false, swPriv = false, animCards = false;
    SharedPreferences sp;

    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

    GradientDrawable pill(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    TextView btn(String sym, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(sym);
        t.setTextSize(24);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(l);
        return t;
    }

    boolean profileOk() {
        return WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) && !sp.getBoolean("tor", false);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        sp = getSharedPreferences("s", MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(PANEL);
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
                ProfileStore.getInstance().deleteProfile("private");
        } catch (Exception e) { }

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(BG);

        LinearLayout browser = new LinearLayout(this);
        browser.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(this);
        top.setPadding(dp(12), dp(10), dp(12), dp(8));
        bar = new EditText(this);
        bar.setSingleLine(true);
        bar.setHint("Поиск или адрес");
        bar.setTextColor(Color.WHITE);
        bar.setHintTextColor(0xFF8A8FA3);
        bar.setTextSize(16);
        bar.setPadding(dp(18), dp(12), dp(18), dp(12));
        bar.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        bar.setSelectAllOnFocus(true);
        bar.setOnEditorActionListener((v, a, e) -> {
            go(bar.getText().toString());
            bar.clearFocus();
            return true;
        });
        bar.setOnFocusChangeListener((v, f) -> {
            if (cur == null) return;
            if (f) { bar.setText(cur.url); bar.selectAll(); }
            else bar.setText(label(cur.url));
        });
        top.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        browser.addView(top, new LinearLayout.LayoutParams(-1, -2));

        pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setVisibility(View.GONE);
        pb.getProgressDrawable().setColorFilter(ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        browser.addView(pb, new LinearLayout.LayoutParams(-1, dp(3)));

        content = new FrameLayout(this);
        browser.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(PANEL);
        nav.addView(btn("‹", v -> { if (cur.web.canGoBack()) cur.web.goBack(); }), new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(btn("›", v -> { if (cur.web.canGoForward()) cur.web.goForward(); }), new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(btn("+", v -> newTabAndShow(false)), new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout holder = new LinearLayout(this);
        holder.setGravity(Gravity.CENTER);
        holder.setOnClickListener(v -> showSwitcher(cur.priv));
        tabCount = new TextView(this);
        tabCount.setTextColor(Color.WHITE);
        tabCount.setTextSize(13);
        tabCount.setGravity(Gravity.CENTER);
        GradientDrawable box = pill(0, 7);
        box.setStroke(dp(2), Color.WHITE);
        tabCount.setBackground(box);
        holder.addView(tabCount, new LinearLayout.LayoutParams(dp(30), dp(30)));
        nav.addView(holder, new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(btn("⋮", v -> menu()), new LinearLayout.LayoutParams(0, -1, 1f));
        browser.addView(nav, new LinearLayout.LayoutParams(-1, dp(54)));

        rootFrame.addView(browser, new FrameLayout.LayoutParams(-1, -1));
        buildSwitcher();
        rootFrame.addView(switcher, new FrameLayout.LayoutParams(-1, -1));
        buildDownloads();
        rootFrame.addView(dlView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(rootFrame);

        cur = createTab(false);
        attach(cur);
        applyMode();
        if (sp.getBoolean("tor", false)) setTor(true);
        else start(cur);
    }

    void buildSwitcher() {
        switcher = new LinearLayout(this);
        switcher.setOrientation(LinearLayout.VERTICAL);
        switcher.setVisibility(View.GONE);
        switcher.setClickable(true);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setPadding(dp(12), dp(16), dp(12), dp(8));
        hdrN = new TextView(this);
        hdrN.setTextSize(18);
        hdrN.setPadding(dp(14), dp(8), dp(14), dp(8));
        hdrN.setOnClickListener(v -> { swPriv = false; animCards = true; refreshSwitcher(); });
        hdrP = new TextView(this);
        hdrP.setTextSize(18);
        hdrP.setPadding(dp(14), dp(8), dp(14), dp(8));
        hdrP.setOnClickListener(v -> { swPriv = true; animCards = true; refreshSwitcher(); });
        hdr.addView(hdrN);
        hdr.addView(hdrP);
        switcher.addView(hdr, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        FrameLayout box = new FrameLayout(this);
        grid = new GridLayout(this);
        grid.setColumnCount(2);
        grid.setPadding(dp(6), dp(0), dp(6), dp(90));
        box.addView(grid, new FrameLayout.LayoutParams(-1, -2));
        empty = new TextView(this);
        empty.setTextColor(0xFF8A8FA3);
        empty.setTextSize(16);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, dp(120), 0, 0);
        box.addView(empty, new FrameLayout.LayoutParams(-1, -2));
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        switcher.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setPadding(dp(12), dp(8), dp(12), dp(12));
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = btn("←", v -> hideSwitcher());
        TextView plus = btn("+", v -> newTabAndShow(swPriv));
        plus.setTextSize(30);
        plus.setBackground(pill(ACC, 28));
        TextView all = btn("Закрыть все", v -> closeAll(swPriv));
        all.setTextSize(14);
        bottom.addView(back, new LinearLayout.LayoutParams(0, dp(56), 1f));
        bottom.addView(plus, new LinearLayout.LayoutParams(dp(80), dp(56)));
        bottom.addView(all, new LinearLayout.LayoutParams(0, dp(56), 1f));
        switcher.addView(bottom, new LinearLayout.LayoutParams(-1, -2));
    }

    Tab createTab(boolean priv) {
        final Tab t = new Tab();
        t.priv = priv;
        t.web = new WebView(this);
        if (priv && profileOk()) {
            try {
                ProfileStore.getInstance().getOrCreateProfile("private");
                WebViewCompat.setProfile(t.web, "private");
            } catch (Exception e) { }
        }
        WebSettings s = t.web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setCacheMode(priv ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_DEFAULT);
        t.web.setBackgroundColor(priv ? PBG : BG);
        t.web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String sc = r.getUrl().getScheme();
                if ("orbit".equals(sc)) { handleOrbit(r.getUrl(), v); return true; }
                return !("http".equals(sc) || "https".equals(sc));
            }
            @Override
            public void onPageStarted(WebView v, String u, Bitmap f) {
                if (u != null && u.startsWith("https://orbit.start")) u = "";
                t.url = u;
                if (t == cur && !bar.hasFocus()) bar.setText(label(u));
            }
            @Override
            public void onPageFinished(WebView v, String u) {
                String ti = v.getTitle();
                if (ti != null && !ti.isEmpty()) t.title = ti;
            }
        });
        t.web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                if (t != cur) return;
                android.animation.ObjectAnimator.ofInt(pb, "progress", p).setDuration(200).start();
                pb.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
            }
            @Override
            public void onReceivedTitle(WebView v, String ti) {
                if (ti != null && !ti.isEmpty()) t.title = ti;
            }
        });
        t.web.setDownloadListener((u, ua, cd, mime, len) -> askDownload(u, ua, cd, mime, len, t.priv, null));
        tabs.add(t);
        return t;
    }

    void capture(Tab t) {
        if (t == null || t.priv || t.web.getWidth() == 0 || t.web.getHeight() == 0) return;
        try {
            Bitmap b = Bitmap.createBitmap(t.web.getWidth() / 3, t.web.getHeight() / 3, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(1f / 3f, 1f / 3f);
            t.web.draw(c);
            t.thumb = b;
        } catch (Exception e) { }
    }

    void attach(Tab t) {
        cur = t;
        if (t.web.getParent() != null) ((ViewGroup) t.web.getParent()).removeView(t.web);
        content.removeAllViews();
        content.addView(t.web, new FrameLayout.LayoutParams(-1, -1));
        t.web.setAlpha(0f);
        t.web.animate().alpha(1f).setDuration(160).start();
        bar.clearFocus();
        bar.setText(label(t.url));
        pb.setVisibility(View.GONE);
        tabCount.setText(String.valueOf(tabs.size()));
    }

    void select(Tab t) {
        if (cur != null && cur != t) capture(cur);
        attach(t);
        applyMode();
        hideSwitcher();
    }

    void newTabAndShow(boolean priv) {
        if (priv && !profileOk())
            Toast.makeText(this, "Отдельный профиль недоступен: куки приватных вкладок общие и сотрутся при закрытии последней", Toast.LENGTH_LONG).show();
        Tab t = createTab(priv);
        select(t);
        start(t);
    }

    void closeTab(Tab t) {
        tabs.remove(t);
        content.removeView(t.web);
        t.web.destroy();
        if (cur == t) {
            Tab n = null;
            for (int i = tabs.size() - 1; i >= 0; i--) {
                if (tabs.get(i).priv == t.priv) { n = tabs.get(i); break; }
            }
            if (n == null && !tabs.isEmpty()) n = tabs.get(tabs.size() - 1);
            if (n == null) { n = createTab(false); start(n); }
            attach(n);
            applyMode();
        }
        tabCount.setText(String.valueOf(tabs.size()));
        if (t.priv) {
            boolean any = false;
            for (Tab x : tabs) if (x.priv) any = true;
            if (!any) cleanupPrivate();
        }
    }

    void closeAll(boolean priv) {
        for (Tab t : new ArrayList<>(tabs)) if (t.priv == priv) closeTab(t);
        refreshSwitcher();
    }

    void cleanupPrivate() {
        if (profileOk()) {
            try { ProfileStore.getInstance().deleteProfile("private"); } catch (Exception e) { }
        } else {
            wipe();
        }
    }

    void showSwitcher(boolean priv) {
        capture(cur);
        swPriv = priv;
        swShown = true;
        switcher.animate().cancel();
        switcher.setAlpha(0f);
        switcher.setScaleX(0.94f);
        switcher.setScaleY(0.94f);
        switcher.setVisibility(View.VISIBLE);
        animCards = true;
        refreshSwitcher();
        switcher.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
    }

    void hideSwitcher() {
        swShown = false;
        updateSecure();
        if (switcher.getVisibility() != View.VISIBLE) return;
        switcher.animate().cancel();
        switcher.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f).setDuration(180)
                .setInterpolator(new android.view.animation.AccelerateInterpolator())
                .withEndAction(() -> { if (!swShown) switcher.setVisibility(View.GONE); }).start();
    }

    void refreshSwitcher() {
        int nN = 0, nP = 0;
        for (Tab t : tabs) { if (t.priv) nP++; else nN++; }
        hdrN.setText("Вкладки " + nN);
        hdrP.setText("Приватный " + nP);
        hdrN.setTextColor(swPriv ? 0xFF8A8FA3 : Color.WHITE);
        hdrP.setTextColor(swPriv ? Color.WHITE : 0xFF8A8FA3);
        hdrN.setBackground(swPriv ? null : pill(FIELD, 20));
        hdrP.setBackground(swPriv ? pill(PFIELD, 20) : null);
        switcher.setBackgroundColor(swPriv ? PBG : BG);
        grid.removeAllViews();
        int w = (getResources().getDisplayMetrics().widthPixels - dp(36)) / 2;
        int count = 0;
        for (Tab t : new ArrayList<>(tabs)) {
            if (t.priv != swPriv) continue;
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = w;
            lp.height = -2;
            lp.setMargins(dp(6), dp(6), dp(6), dp(6));
            View cv = card(t);
            grid.addView(cv, lp);
            if (animCards) {
                cv.setAlpha(0f);
                cv.setScaleX(0.9f);
                cv.setScaleY(0.9f);
                cv.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setStartDelay(40L * Math.min(count, 8)).setDuration(240)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
            }
            count++;
        }
        animCards = false;
        empty.setText(count == 0 ? (swPriv ? "Нет приватных вкладок\nНажми +" : "Нет вкладок\nНажми +") : "");
        updateSecure();
    }

    View card(final Tab t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(8), dp(6), dp(8), dp(8));
        c.setBackground(pill(t == cur ? 0xFF3A4668 : (t.priv ? PFIELD : FIELD), 18));
        c.setOnClickListener(v -> select(t));

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(t.title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(13);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        TextView x = new TextView(this);
        x.setText("✕");
        x.setTextColor(Color.WHITE);
        x.setTextSize(16);
        x.setPadding(dp(10), dp(6), dp(4), dp(6));
        x.setOnClickListener(v -> {
            x.setClickable(false);
            c.setClickable(false);
            c.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(180)
                    .withEndAction(() -> { closeTab(t); refreshSwitcher(); }).start();
        });
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(x, new LinearLayout.LayoutParams(-2, -2));
        c.addView(row, new LinearLayout.LayoutParams(-1, -2));

        View thumb;
        if (t.priv || t.thumb == null) {
            TextView ph = new TextView(this);
            ph.setText(t.priv ? "🕶" : label(t.url));
            ph.setTextSize(t.priv ? 38 : 14);
            ph.setTextColor(0xFF8A8FA3);
            ph.setGravity(Gravity.CENTER);
            ph.setBackground(pill(t.priv ? PBG : BG, 12));
            thumb = ph;
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(t.thumb);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb = iv;
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, dp(190));
        tp.topMargin = dp(6);
        c.addView(thumb, tp);
        return c;
    }

    void updateSecure() {
        boolean sec = swShown ? swPriv : (cur != null && cur.priv);
        if (sec) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    String esc(String x) {
        return x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    java.util.List<String> recents() {
        java.util.ArrayList<String> l = new java.util.ArrayList<>();
        String r = sp.getString("recent", "");
        if (!r.isEmpty()) for (String x : r.split("\n")) if (!x.isEmpty()) l.add(x);
        return l;
    }

    void remember(String q) {
        if (cur == null || cur.priv) return;
        java.util.ArrayList<String> l = new java.util.ArrayList<>(recents());
        l.remove(q);
        l.add(0, q);
        while (l.size() > 8) l.remove(l.size() - 1);
        sp.edit().putString("recent", TextUtils.join("\n", l)).apply();
    }

    void handleOrbit(Uri u, WebView v) {
        String cu = v.getUrl();
        if (cu == null || !cu.startsWith("https://orbit.start")) return;
        String h = u.getHost();
        if ("s".equals(h)) {
            String q = u.getQueryParameter("q");
            if (q != null) go(q);
        } else if ("c".equals(h)) {
            sp.edit().remove("recent").apply();
            start(cur);
        } else if ("d".equals(h)) {
            try {
                int i = Integer.parseInt(u.getQueryParameter("i"));
                java.util.ArrayList<String> l = new java.util.ArrayList<>(recents());
                if (i >= 0 && i < l.size()) l.remove(i);
                sp.edit().putString("recent", TextUtils.join("\n", l)).apply();
            } catch (Exception e) { }
            start(cur);
        }
    }

    void start(Tab t) {
        t.title = "Новая вкладка";
        t.url = "";
        boolean p = t.priv;
        StringBuilder h = new StringBuilder();
        h.append("<!doctype html><html><head><meta charset=utf-8>");
        h.append("<meta name=viewport content=\"width=device-width,initial-scale=1\"><title>Новая вкладка</title><style>");
        h.append("body{margin:0;min-height:100vh;box-sizing:border-box;padding:36px 20px;color:#e8eaf0;font:16px system-ui,sans-serif;background:");
        h.append(p ? "linear-gradient(160deg,#0d0816,#241838)" : "linear-gradient(160deg,#0f1117,#1b2447)");
        h.append("}.pl{width:64px;height:64px;margin:12px auto 22px;border-radius:50%;background:linear-gradient(135deg,#8fb0ff,#b38cff);position:relative;box-shadow:0 0 40px #6c8cff88}");
        h.append(".pl:after{content:'';position:absolute;left:-18px;right:-18px;top:24px;height:16px;border:2px solid #ffffffaa;border-radius:50%;transform:rotate(-20deg)}");
        h.append("h1{text-align:center;font-size:28px;margin:0 0 24px;letter-spacing:1px}");
        h.append(".q{width:100%;box-sizing:border-box;padding:16px 22px;border-radius:30px;border:0;background:#ffffff1a;color:#fff;font-size:17px;outline:none}");
        h.append(".s{margin:28px 6px 8px;color:#8a8fa3;font-size:14px;display:flex;justify-content:space-between}.s a{color:#8fb0ff;text-decoration:none}");
        h.append(".r{display:flex;align-items:center;margin:6px 0}.t{flex:1;padding:13px 16px;background:#ffffff12;border-radius:16px;color:#e8eaf0;text-decoration:none;overflow:hidden;white-space:nowrap;text-overflow:ellipsis}");
        h.append(".x{padding:12px 14px;color:#8a8fa3;text-decoration:none}.n{color:#8a8fa3;text-align:center;margin-top:30px;line-height:1.5}");
        h.append(".g{display:grid;grid-template-columns:repeat(4,1fr);gap:10px;margin-top:8px}");
        h.append(".k{display:block;text-align:center;padding:14px 4px;background:#ffffff12;border-radius:16px;color:#e8eaf0;text-decoration:none;font-size:13px}");
        h.append("</style></head><body><div class=pl></div><h1>OrBit</h1>");
        h.append("<form action=\"orbit://s/\" method=get><input class=q name=q placeholder=\"Поиск или адрес\" autocomplete=off></form>");
        if (p) {
            h.append("<p class=n>Приватная вкладка<br>Запросы не сохраняются, куки стираются при закрытии.</p>");
        } else {
            java.util.List<String> rs = recents();
            if (rs.isEmpty()) {
                h.append("<p class=n>Здесь появятся твои последние запросы.</p>");
            } else {
                h.append("<div class=s><span>Недавние запросы</span><a href=\"orbit://c/\">очистить</a></div>");
                for (int i = 0; i < rs.size(); i++) {
                    String q = rs.get(i);
                    h.append("<div class=r><a class=t href=\"orbit://s/?q=").append(Uri.encode(q)).append("\">")
                            .append(esc(q)).append("</a><a class=x href=\"orbit://d/?i=").append(i).append("\">✕</a></div>");
                }
            }
        }
        h.append("<div class=s><span>Быстрый доступ</span></div><div class=g>");
        h.append("<a class=k href=\"https://www.google.com\">Google</a>");
        h.append("<a class=k href=\"https://www.youtube.com\">YouTube</a>");
        h.append("<a class=k href=\"https://wikipedia.org\">Wikipedia</a>");
        h.append("<a class=k href=\"https://github.com\">GitHub</a>");
        h.append("</div></body></html>");
        t.web.loadDataWithBaseURL("https://orbit.start/", h.toString(), "text/html", "utf-8", null);
    }

    
    static class Dl {
        String url, ua, cookie, mime, name, err;
        boolean priv, finalDone;
        Uri file;
        volatile long done, total;
        volatile int state;
        volatile boolean cancel;
        long lastBytes, lastTime;
        float speed;
        int nid;
        LinearLayout row;
        TextView nameV, infoV, a1, a2, a3;
        ProgressBar bar;
    }

    ArrayList<Dl> dls = new ArrayList<>();
    LinearLayout dlView, dlList;
    TextView dlEmpty, dlDir;
    boolean dlShown = false;
    Object[] pend;
    int nidCounter = 100, tick = 0;
    final Handler hnd = new Handler(Looper.getMainLooper());

    final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tick++;
            boolean again = false;
            long now = System.currentTimeMillis();
            for (Dl d : new ArrayList<>(dls)) {
                if (d.state == 0) {
                    again = true;
                    float dt = Math.max(0.1f, (now - d.lastTime) / 1000f);
                    float inst = (d.done - d.lastBytes) / dt;
                    d.speed = d.speed == 0 ? inst : d.speed * 0.7f + inst * 0.3f;
                    d.lastBytes = d.done;
                    d.lastTime = now;
                    refreshRow(d);
                    if (tick % 2 == 0) notifyDl(d);
                } else if (!d.finalDone) {
                    d.finalDone = true;
                    refreshRow(d);
                    notifyDl(d);
                    if (d.state == 1 && !d.priv) saveHist();
                }
            }
            if (again) hnd.postDelayed(this, 500);
        }
    };

    String fmt(long b) {
        return b < 1048576 ? String.format("%.0f КБ", b / 1024.0) : String.format("%.1f МБ", b / 1048576.0);
    }

    String eta(long sec) {
        if (sec < 0) return "…";
        if (sec >= 3600) return String.format("%d:%02d:%02d", sec / 3600, sec % 3600 / 60, sec % 60);
        return String.format("%d:%02d", sec / 60, sec % 60);
    }

    String dirLabelOld() {
        String d = sp.getString("dir", "");
        if (d.isEmpty()) return "не выбрана";
        String l = Uri.parse(d).getLastPathSegment();
        return l == null ? d : l.replace("primary:", "Память телефона/");
    }

    FrameLayout padded(View v) {
        FrameLayout f = new FrameLayout(this);
        f.setPadding(dp(20), dp(8), dp(20), 0);
        f.addView(v, new FrameLayout.LayoutParams(-1, -2));
        return f;
    }

    TextView act() {
        TextView t = new TextView(this);
        t.setTextColor(ACC);
        t.setTextSize(14);
        t.setPadding(dp(14), dp(10), dp(6), dp(10));
        return t;
    }

    void buildDownloads() {
        dlView = new LinearLayout(this);
        dlView.setOrientation(LinearLayout.VERTICAL);
        dlView.setBackgroundColor(BG);
        dlView.setVisibility(View.GONE);
        dlView.setClickable(true);
        LinearLayout hdr = new LinearLayout(this);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(8), dp(16), dp(12), dp(4));
        hdr.addView(btn("←", v -> hideDownloads()), new LinearLayout.LayoutParams(dp(56), dp(48)));
        TextView ti = new TextView(this);
        ti.setText("Загрузки");
        ti.setTextColor(Color.WHITE);
        ti.setTextSize(22);
        hdr.addView(ti, new LinearLayout.LayoutParams(0, -2, 1f));
        dlView.addView(hdr, new LinearLayout.LayoutParams(-1, -2));
        dlDir = new TextView(this);
        dlDir.setTextColor(0xFF8A8FA3);
        dlDir.setTextSize(13);
        dlDir.setPadding(dp(20), dp(4), dp(20), dp(10));
        dlDir.setOnClickListener(v -> locDialog(null));
        dlView.addView(dlDir, new LinearLayout.LayoutParams(-1, -2));
        ScrollView sv = new ScrollView(this);
        FrameLayout box = new FrameLayout(this);
        dlList = new LinearLayout(this);
        dlList.setOrientation(LinearLayout.VERTICAL);
        dlList.setPadding(0, 0, 0, dp(30));
        box.addView(dlList, new FrameLayout.LayoutParams(-1, -2));
        dlEmpty = new TextView(this);
        dlEmpty.setText("Пока нет загрузок");
        dlEmpty.setTextColor(0xFF8A8FA3);
        dlEmpty.setTextSize(16);
        dlEmpty.setGravity(Gravity.CENTER);
        dlEmpty.setPadding(0, dp(120), 0, 0);
        box.addView(dlEmpty, new FrameLayout.LayoutParams(-1, -2));
        sv.addView(box, new ViewGroup.LayoutParams(-1, -2));
        dlView.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        loadHist();
        for (Dl d : dls) { addRow(d); refreshRow(d); }
        updEmpty();
    }

    void updEmpty() { dlEmpty.setVisibility(dls.isEmpty() ? View.VISIBLE : View.GONE); }

    void showDownloads() {
        if (dlShown) return;
        dlShown = true;
        dlDir.setText("Папка: " + dirLabel() + "  ·  изменить");
        for (Dl d : dls) refreshRow(d);
        dlView.animate().cancel();
        dlView.setAlpha(0f);
        dlView.setTranslationY(dp(28));
        dlView.setVisibility(View.VISIBLE);
        dlView.animate().alpha(1f).translationY(0).setDuration(260)
                .setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    void hideDownloads() {
        dlShown = false;
        dlView.animate().cancel();
        dlView.animate().alpha(0f).translationY(dp(28)).setDuration(200)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> { if (!dlShown) dlView.setVisibility(View.GONE); }).start();
    }

    void addRow(Dl d) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(8));
        c.setBackground(pill(d.priv ? PFIELD : FIELD, 18));
        d.nameV = new TextView(this);
        d.nameV.setTextColor(Color.WHITE);
        d.nameV.setTextSize(15);
        d.nameV.setSingleLine(true);
        d.nameV.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        c.addView(d.nameV, new LinearLayout.LayoutParams(-1, -2));
        d.bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        d.bar.setMax(1000);
        d.bar.getProgressDrawable().setColorFilter(ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(6));
        bp.topMargin = dp(10);
        c.addView(d.bar, bp);
        d.infoV = new TextView(this);
        d.infoV.setTextColor(0xFF8A8FA3);
        d.infoV.setTextSize(13);
        d.infoV.setPadding(0, dp(8), 0, 0);
        c.addView(d.infoV, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout acts = new LinearLayout(this);
        acts.setGravity(Gravity.END);
        d.a1 = act(); d.a2 = act(); d.a3 = act();
        acts.addView(d.a1); acts.addView(d.a2); acts.addView(d.a3);
        c.addView(acts, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(12), dp(6), dp(12), dp(6));
        dlList.addView(c, 0, lp);
        c.setAlpha(0f);
        c.setTranslationY(dp(16));
        c.animate().alpha(1f).translationY(0).setDuration(260)
                .setInterpolator(new DecelerateInterpolator(1.5f)).start();
        d.row = c;
        updEmpty();
    }

    void refreshRow(final Dl d) {
        if (d.row == null) return;
        d.nameV.setText(d.priv ? "🕶 " + d.name : d.name);
        String sz = d.total > 0 ? fmt(d.done) + " / " + fmt(d.total) : fmt(d.done);
        if (d.state == 0) {
            if (d.total > 0) {
                d.bar.setIndeterminate(false);
                int pr = (int) (1000L * d.done / d.total);
                android.animation.ObjectAnimator.ofInt(d.bar, "progress", pr).setDuration(450).start();
                long left = d.speed > 1 ? (long) ((d.total - d.done) / d.speed) : -1;
                d.infoV.setText(pr / 10 + "%  ·  " + sz + "\n" + fmt((long) d.speed) + "/с  ·  осталось " + eta(left));
            } else {
                d.bar.setIndeterminate(true);
                d.infoV.setText(sz + "\n" + fmt((long) d.speed) + "/с");
            }
            d.a1.setText("Отмена");
            d.a1.setOnClickListener(v -> { d.cancel = true; d.a1.setText("Отмена…"); });
            d.a1.setVisibility(View.VISIBLE);
            d.a2.setVisibility(View.GONE);
            d.a3.setVisibility(View.GONE);
        } else {
            d.bar.setIndeterminate(false);
            if (d.state == 1) d.bar.setProgress(1000);
            d.infoV.setText(d.state == 1 ? "Готово  ·  " + fmt(d.done) : d.state == 2 ? "Ошибка: " + d.err : "Отменено");
            d.a1.setVisibility(View.VISIBLE);
            if (d.state == 1) {
                d.a1.setText("Открыть");
                d.a1.setOnClickListener(v -> openDl(d));
                d.a2.setText("Имя");
                d.a2.setOnClickListener(v -> renameDl(d));
                d.a2.setVisibility(View.VISIBLE);
                d.a3.setText("Убрать");
                d.a3.setOnClickListener(v -> removeDl(d));
                d.a3.setVisibility(View.VISIBLE);
            } else {
                d.a1.setText("Убрать");
                d.a1.setOnClickListener(v -> removeDl(d));
                d.a2.setVisibility(View.GONE);
                d.a3.setVisibility(View.GONE);
            }
        }
    }

    void openDl(Dl d) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(d.file, d.mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось открыть файл", Toast.LENGTH_SHORT).show();
        }
    }

    void removeDl(final Dl d) {
        d.row.animate().alpha(0f).translationX(dp(60)).setDuration(200).withEndAction(() -> {
            dlList.removeView(d.row);
            dls.remove(d);
            updEmpty();
            saveHist();
        }).start();
    }

    void renameDl(final Dl d) {
        final EditText e = new EditText(this);
        e.setText(d.name);
        e.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("Переименовать").setView(padded(e))
                .setPositiveButton("OK", (x, i) -> {
                    try {
                        String nn = e.getText().toString().trim().replace("/", "_");
                        if (nn.isEmpty()) return;
                        Uri u = renameFile(d.file, nn);
                        if (u != null) { d.file = u; d.name = nn; refreshRow(d); saveHist(); }
                        else Toast.makeText(this, "Не удалось переименовать", Toast.LENGTH_SHORT).show();
                    } catch (Exception ex) {
                        Toast.makeText(this, "Не удалось переименовать", Toast.LENGTH_SHORT).show();
                    }
                }).setNegativeButton("Отмена", null).show();
    }

    void saveHist() {
        try {
            JSONArray a = new JSONArray();
            for (Dl d : dls) {
                if (d.state == 1 && !d.priv && d.file != null) {
                    JSONObject o = new JSONObject();
                    o.put("n", d.name);
                    o.put("u", d.file.toString());
                    o.put("s", d.done);
                    o.put("m", d.mime);
                    a.put(o);
                }
            }
            sp.edit().putString("dlh", a.toString()).apply();
        } catch (Exception e) { }
    }

    void loadHist() {
        try {
            JSONArray a = new JSONArray(sp.getString("dlh", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Dl d = new Dl();
                d.name = o.getString("n");
                d.file = Uri.parse(o.getString("u"));
                d.done = o.getLong("s");
                d.total = d.done;
                d.mime = o.optString("m", "*/*");
                d.state = 1;
                d.finalDone = true;
                dls.add(d);
            }
        } catch (Exception e) { }
    }

    void pickDir() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, 77);
    }

    @Override
    protected void onActivityResult(int rc, int res, Intent data) {
        super.onActivityResult(rc, res, data);
        if (rc != 77) return;
        if (res == RESULT_OK && data != null && data.getData() != null) {
            Uri u = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(u,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception e) { }
            sp.edit().putString("dir", u.toString()).putInt("dmode", 2).apply();
            if (locAfter != null) { Runnable ra = locAfter; locAfter = null; hnd.post(ra); }
            if (dlShown) dlDir.setText("Папка: " + dirLabel() + "  ·  изменить");
            if (pend != null) {
                Object[] p = pend;
                pend = null;
                askDownload((String) p[0], (String) p[1], (String) p[2], (String) p[3],
                        (Long) p[4], (Boolean) p[5], (String) p[6]);
            }
        } else {
            pend = null;
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.getBooleanExtra("dl", false)) showDownloads();
    }

    void askDownload(final String url, final String ua, final String cd, final String mime,
                     final long len, final boolean priv, String nm) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
            Toast.makeText(this, "Такую ссылку скачать нельзя", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!destReady()) {
            pend = new Object[]{url, ua, cd, mime, len, priv, nm};
            Toast.makeText(this, "Сначала выбери папку для загрузок", Toast.LENGTH_SHORT).show();
            pickDir();
            return;
        }
        if (nm == null) nm = URLUtil.guessFileName(url, cd, mime);
        if (nm.toLowerCase().endsWith(".bin") && (mime == null || mime.isEmpty() || mime.contains("octet-stream")))
            nm = nm.substring(0, nm.length() - 4);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
        final EditText e = new EditText(this);
        e.setText(nm);
        e.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("Скачать файл")
                .setMessage("Папка: " + dirLabel() + (len > 0 ? "\nРазмер: " + fmt(len) : ""))
                .setView(padded(e))
                .setPositiveButton("Скачать", (x, i) -> startDl(url, ua, mime, priv, e.getText().toString(), len))
                .setNeutralButton("Папка", (x, i) -> {
                    final String cur2 = e.getText().toString();
                    locDialog(() -> askDownload(url, ua, cd, mime, len, priv, cur2));
                })
                .setNegativeButton("Отмена", null).show();
    }

    void startDl(String url, String ua, String mime, boolean priv, String name, long len) {
        name = name.trim().replace("/", "_");
        if (name.isEmpty()) name = "file";
        Dl d = new Dl();
        d.url = url;
        d.ua = ua;
        d.priv = priv;
        d.name = name;
        d.mime = (mime == null || mime.isEmpty()) ? "application/octet-stream" : mime;
        d.total = len > 0 ? len : 0;
        d.cookie = CookieManager.getInstance().getCookie(url);
        d.nid = nidCounter++;
        d.lastTime = System.currentTimeMillis();
        dls.add(d);
        addRow(d);
        refreshRow(d);
        runDl(d);
        hnd.removeCallbacks(ticker);
        hnd.post(ticker);
        Toast.makeText(this, "Загрузка началась. Меню → Загрузки", Toast.LENGTH_SHORT).show();
    }

    void runDl(final Dl d) {
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(d.url).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(20000);
                c.setRequestProperty("User-Agent", d.ua);
                if (d.cookie != null) c.setRequestProperty("Cookie", d.cookie);
                int code = c.getResponseCode();
                if (code / 100 != 2) throw new IOException("HTTP " + code);
                if (d.total <= 0) d.total = c.getContentLength();
                java.io.BufferedInputStream in0 = new java.io.BufferedInputStream(c.getInputStream(), 65536);
                in0.mark(65536);
                byte[] head = new byte[65536];
                int hn = 0, rr;
                while (hn < head.length && (rr = in0.read(head, hn, head.length - hn)) > 0) hn += rr;
                in0.reset();
                final InputStream inS = in0;
                fixName(d, head, hn);
                runOnUiThread(() -> refreshRow(d));
                Uri doc = createDest(d);
                doc = fixCreated(doc, d);
                
                
                if (doc == null) throw new IOException("не удалось создать файл");
                d.file = doc;
                InputStream in = inS;
                OutputStream out = getContentResolver().openOutputStream(doc);
                byte[] buf = new byte[65536];
                int n;
                try {
                    while (!d.cancel && (n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        d.done += n;
                    }
                } finally {
                    try { out.close(); } catch (Exception e1) { }
                    try { in.close(); } catch (Exception e2) { }
                }
                if (d.cancel) {
                    delFile(doc);
                    d.state = 3;
                } else {
                    d.total = d.done;
                    d.state = 1;
                }
            } catch (Exception e) {
                d.err = e.getMessage() == null ? e.toString() : e.getMessage();
                if (d.file != null) {
                    delFile(d.file);
                }
                d.state = d.cancel ? 3 : 2;
            } finally {
                if (c != null) c.disconnect();
            }
        }).start();
    }

    void notifyDl(Dl d) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (d.state == 3) { nm.cancel(d.nid); return; }
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("dl") == null)
                nm.createNotificationChannel(new NotificationChannel("dl", "Загрузки", NotificationManager.IMPORTANCE_LOW));
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "dl") : new Notification.Builder(this);
            PendingIntent pi = PendingIntent.getActivity(this, 0,
                    new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("dl", true),
                    PendingIntent.FLAG_IMMUTABLE);
            b.setContentTitle(d.priv ? "Приватная загрузка" : d.name).setContentIntent(pi).setOnlyAlertOnce(true);
            if (d.state == 0) {
                b.setSmallIcon(android.R.drawable.stat_sys_download).setOngoing(true);
                b.setContentText(fmt(d.done) + (d.total > 0 ? " / " + fmt(d.total) : "") + "  ·  " + fmt((long) d.speed) + "/с");
                b.setProgress(1000, d.total > 0 ? (int) (1000L * d.done / d.total) : 0, d.total <= 0);
            } else {
                b.setSmallIcon(android.R.drawable.stat_sys_download_done).setAutoCancel(true);
                b.setContentText(d.state == 1 ? "Загрузка завершена" : "Ошибка загрузки");
            }
            nm.notify(d.nid, b.build());
        } catch (Exception e) { }
    }

    
    Runnable locAfter;

    boolean destReady() {
        if (Build.VERSION.SDK_INT >= 29 && sp.getInt("dmode", 0) < 2) return true;
        return !sp.getString("dir", "").isEmpty();
    }

    String customLabel() {
        String d = sp.getString("dir", "");
        if (d.isEmpty()) return "не выбрана";
        String l = Uri.parse(d).getLastPathSegment();
        return l == null ? d : l.replace("primary:", "Память телефона/");
    }

    String dirLabel() {
        int m = sp.getInt("dmode", 0);
        String sfx = sp.getBoolean("sort", false) ? "/по типам" : "";
        if (Build.VERSION.SDK_INT >= 29 && m < 2) return (m == 1 ? "Загрузки/OrBit" : "Загрузки") + sfx;
        return customLabel() + sfx;
    }

    String sortName(String name, String mime) {
        String n = name.toLowerCase();
        String m = mime == null ? "" : mime;
        if (m.startsWith("video/")) return "Видео";
        if (m.startsWith("audio/")) return "Музыка";
        if (m.startsWith("image/")) return "Картинки";
        if (n.endsWith(".apk") || n.endsWith(".xapk") || n.endsWith(".apks")) return "Приложения";
        String[] arc = {".zip", ".rar", ".7z", ".tar", ".gz"};
        for (String x : arc) if (n.endsWith(x)) return "Архивы";
        String[] doc = {".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".txt", ".epub", ".fb2"};
        for (String x : doc) if (n.endsWith(x)) return "Документы";
        return "Другое";
    }

    Uri subDir(Uri tree, Uri parent, String nm) throws IOException {
        Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent));
        android.database.Cursor c = getContentResolver().query(kids, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
        if (c != null) {
            try {
                while (c.moveToNext()) {
                    if (nm.equals(c.getString(1)) && DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2)))
                        return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0));
                }
            } finally { c.close(); }
        }
        Uri n = DocumentsContract.createDocument(getContentResolver(), parent, DocumentsContract.Document.MIME_TYPE_DIR, nm);
        if (n == null) throw new IOException("не удалось создать папку");
        return n;
    }

    Uri createDest(Dl d) throws IOException {
        String sub = sp.getBoolean("sort", false) ? sortName(d.name, d.mime) : null;
        int m = sp.getInt("dmode", 0);
        if (Build.VERSION.SDK_INT >= 29 && m < 2) {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, d.name);
            v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, d.mime);
            v.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    (m == 1 ? "Download/OrBit" : "Download") + (sub == null ? "" : "/" + sub));
            Uri u = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IOException("не удалось создать файл");
            return u;
        }
        Uri tree = Uri.parse(sp.getString("dir", ""));
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        if (sub != null) parent = subDir(tree, parent, sub);
        Uri doc = DocumentsContract.createDocument(getContentResolver(), parent, d.mime, d.name);
        if (doc == null) throw new IOException("не удалось создать файл");
        return doc;
    }

    void delFile(Uri u) {
        try {
            if ("media".equals(u.getAuthority())) getContentResolver().delete(u, null, null);
            else DocumentsContract.deleteDocument(getContentResolver(), u);
        } catch (Exception e) { }
    }

    Uri renameFile(Uri u, String nn) throws Exception {
        if ("media".equals(u.getAuthority())) {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, nn);
            return getContentResolver().update(u, v, null, null) > 0 ? u : null;
        }
        return DocumentsContract.renameDocument(getContentResolver(), u, nn);
    }

    void locDialog(final Runnable after) {
        final boolean modern = Build.VERSION.SDK_INT >= 29;
        int cm = modern ? Math.min(sp.getInt("dmode", 0), 2) : 2;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final android.widget.RadioGroup g = new android.widget.RadioGroup(this);
        String[] t = {"Загрузки\nстандартная папка Download",
                "Загрузки / OrBit\nотдельная папка внутри Download",
                "Своя папка\n" + customLabel()};
        for (int k = 0; k < 3; k++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(100 + k);
            rb.setText(t[k]);
            rb.setTextColor(Color.WHITE);
            rb.setTextSize(15);
            rb.setPadding(dp(6), dp(8), 0, dp(8));
            if (!modern && k < 2) rb.setEnabled(false);
            g.addView(rb);
        }
        g.check(100 + cm);
        box.addView(g);
        final android.widget.CheckBox cb = new android.widget.CheckBox(this);
        cb.setText("Раскладывать по папкам: Видео, Музыка, Картинки, Документы, Архивы, Приложения");
        cb.setTextColor(Color.WHITE);
        cb.setTextSize(14);
        cb.setChecked(sp.getBoolean("sort", false));
        cb.setPadding(dp(6), dp(12), 0, dp(4));
        box.addView(cb);
        new AlertDialog.Builder(this).setTitle("Куда скачивать").setView(padded(box))
                .setPositiveButton("Готово", (x, i) -> {
                    int m = g.getCheckedRadioButtonId() - 100;
                    sp.edit().putInt("dmode", m).putBoolean("sort", cb.isChecked()).apply();
                    if (m == 2 && sp.getString("dir", "").isEmpty()) { locAfter = after; pickDir(); return; }
                    dlDir.setText("Папка: " + dirLabel() + "  ·  изменить");
                    if (after != null) after.run();
                })
                .setNeutralButton("Выбрать папку…", (x, i) -> {
                    sp.edit().putBoolean("sort", cb.isChecked()).apply();
                    locAfter = after;
                    pickDir();
                })
                .setNegativeButton("Отмена", (x, i) -> { if (after != null) after.run(); })
                .show();
    }

    
    boolean sig(byte[] h, int n, int off, String t) {
        if (n < off + t.length()) return false;
        for (int i = 0; i < t.length(); i++) if ((h[off + i] & 0xFF) != t.charAt(i)) return false;
        return true;
    }

    void fixName(Dl d, byte[] h, int n) {
        String nm = d.name;
        int dot = nm.lastIndexOf('.');
        String ext = dot >= 0 ? nm.substring(dot + 1).toLowerCase() : "";
        if (ext.equals("bin")) { nm = nm.substring(0, dot); ext = ""; }
        boolean unknown = ext.isEmpty() || ext.length() > 5 || !ext.matches("[a-z0-9]+") || ext.matches("\\d+");
        if (!unknown) {
            String mm = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mm != null) d.mime = mm;
            d.name = nm;
            return;
        }
        String e = null, m = null;
        if (sig(h, n, 0, "PK\u0003\u0004")) {
            String t = new String(h, 0, n, java.nio.charset.StandardCharsets.ISO_8859_1);
            if (t.contains("AndroidManifest.xml")) { e = "apk"; m = "application/vnd.android.package-archive"; }
            else if (t.contains("word/")) { e = "docx"; m = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"; }
            else if (t.contains("xl/")) { e = "xlsx"; m = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"; }
            else if (t.contains("ppt/")) { e = "pptx"; m = "application/vnd.openxmlformats-officedocument.presentationml.presentation"; }
            else { e = "zip"; m = "application/zip"; }
        }
        else if (sig(h, n, 0, "%PDF")) { e = "pdf"; m = "application/pdf"; }
        else if (sig(h, n, 1, "PNG")) { e = "png"; m = "image/png"; }
        else if (sig(h, n, 0, "GIF8")) { e = "gif"; m = "image/gif"; }
        else if (n > 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) { e = "jpg"; m = "image/jpeg"; }
        else if (sig(h, n, 0, "Rar!")) { e = "rar"; m = "application/vnd.rar"; }
        else if (n > 4 && (h[0] & 0xFF) == 0x37 && (h[1] & 0xFF) == 0x7A && (h[2] & 0xFF) == 0xBC && (h[3] & 0xFF) == 0xAF) { e = "7z"; m = "application/x-7z-compressed"; }
        else if (n > 2 && (h[0] & 0xFF) == 0x1F && (h[1] & 0xFF) == 0x8B) { e = "gz"; m = "application/gzip"; }
        else if (sig(h, n, 0, "ID3")) { e = "mp3"; m = "audio/mpeg"; }
        else if (sig(h, n, 4, "ftyp")) { e = "mp4"; m = "video/mp4"; }
        else if (sig(h, n, 0, "OggS")) { e = "ogg"; m = "audio/ogg"; }
        else if (sig(h, n, 0, "fLaC")) { e = "flac"; m = "audio/flac"; }
        if (e != null) { nm = nm + "." + e; d.mime = m; }
        else d.mime = "application/octet-stream";
        d.name = nm;
    }

    Uri fixCreated(Uri u, Dl d) {
        try {
            String real = dispName(u);
            if (real != null && !real.equals(d.name) && real.equals(d.name + ".bin")) {
                try {
                    Uri nu = renameFile(u, d.name);
                    if (nu != null) u = nu;
                } catch (Exception e) { }
                real = dispName(u);
            }
            if (real != null) d.name = real;
        } catch (Exception e) { }
        return u;
    }

    String dispName(Uri u) {
        android.database.Cursor c = null;
        try {
            c = getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception e) { }
        finally { if (c != null) c.close(); }
        return null;
    }

    String home() { return HOME[sp.getInt("eng", 0)]; }

    String label(String u) {
        if (u == null || u.isEmpty()) return "";
        Uri p = Uri.parse(u);
        if ("https".equals(p.getScheme()) && p.getHost() != null) return p.getHost();
        return u;
    }

    void applyMode() {
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(!sp.getBoolean("all", false));
        for (Tab t : tabs) cm.setAcceptThirdPartyCookies(t.web, !sp.getBoolean("third", true));
        bar.setImeOptions(EditorInfo.IME_ACTION_GO | (cur.priv ? 0x1000000 : 0));
        bar.setBackground(pill(cur.priv ? PFIELD : FIELD, 24));
        updateSecure();
    }

    void wipe() {
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        WebStorage.getInstance().deleteAllData();
        for (Tab t : tabs) {
            t.web.clearCache(true);
            t.web.clearFormData();
        }
    }

    void setTor(boolean on) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            Toast.makeText(this, "Эта версия WebView не поддерживает прокси. Обнови Android System WebView.", Toast.LENGTH_LONG).show();
            sp.edit().putBoolean("tor", false).apply();
            start(cur);
            return;
        }
        sp.edit().putBoolean("tor", on).apply();
        if (on) {
            ProxyConfig c = new ProxyConfig.Builder().addProxyRule("socks5://127.0.0.1:9050").build();
            ProxyController.getInstance().setProxyOverride(c, r -> r.run(), () -> start(cur));
            Toast.makeText(this, "Tor включён. Запусти Orbot и нажми Start, иначе сайты не откроются.", Toast.LENGTH_LONG).show();
        } else {
            ProxyController.getInstance().clearProxyOverride(r -> r.run(), () -> start(cur));
            Toast.makeText(this, "Tor выключен", Toast.LENGTH_SHORT).show();
        }
    }

    void menu() {
        final boolean tor = sp.getBoolean("tor", false);
        String[] items = {
                "Новая приватная вкладка",
                "Скрыть IP через Tor: " + (tor ? "вкл" : "выкл"),
                "Куки",
                "Поисковик: " + ENG[sp.getInt("eng", 0)],
                "Очистить все данные",
                "Загрузки"};
        new AlertDialog.Builder(this).setItems(items, (d, i) -> {
            if (i == 0) newTabAndShow(true);
            else if (i == 1) { wipe(); setTor(!tor); }
            else if (i == 2) cookieDialog();
            else if (i == 3) engineDialog();
            else if (i == 5) showDownloads();
            else {
                wipe();
                sp.edit().remove("recent").apply();
                Toast.makeText(this, "Очищено", Toast.LENGTH_SHORT).show();
            }
        }).show();
    }

    void engineDialog() {
        new AlertDialog.Builder(this).setTitle("Поисковик")
                .setSingleChoiceItems(ENG, sp.getInt("eng", 0), (d, i) -> {
                    sp.edit().putInt("eng", i).apply();
                    d.dismiss();
                }).show();
    }

    void cookieDialog() {
        final boolean[] c = {sp.getBoolean("all", false), sp.getBoolean("third", true)};
        new AlertDialog.Builder(this).setTitle("Куки")
                .setMultiChoiceItems(new String[]{"Блокировать все куки", "Блокировать сторонние куки"}, c, (d, i, on) -> c[i] = on)
                .setPositiveButton("Сохранить", (d, i) -> {
                    sp.edit().putBoolean("all", c[0]).putBoolean("third", c[1]).apply();
                    applyMode();
                })
                .setNeutralButton("Очистить всё", (d, i) -> {
                    wipe();
                    Toast.makeText(this, "Очищено", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Отмена", null).show();
    }

    void go(String t) {
        t = t.trim();
        if (t.isEmpty()) return;
        remember(t);
        String u;
        if (t.startsWith("https://")) u = t;
        else if (t.startsWith("http://")) u = "https://" + t.substring(7);
        else if (!t.contains(" ") && t.contains(".")) u = "https://" + t;
        else u = SEARCH[sp.getInt("eng", 0)] + Uri.encode(t);
        cur.web.loadUrl(u);
    }

    @Override
    public void onBackPressed() {
        if (dlShown) hideDownloads();
        else if (swShown) hideSwitcher();
        else if (cur.web.canGoBack()) cur.web.goBack();
        else if (tabs.size() > 1) closeTab(cur);
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        boolean anyPriv = false;
        for (Tab t : tabs) if (t.priv) anyPriv = true;
        for (Tab t : new ArrayList<>(tabs)) t.web.destroy();
        if (anyPriv) cleanupPrivate();
        super.onDestroy();
    }
}
