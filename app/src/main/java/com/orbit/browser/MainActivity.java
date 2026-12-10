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
        boolean desktop;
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
        boostRefresh();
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
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(bar, new LinearLayout.LayoutParams(0, -2, 1f));
        pageDots = icoBtn("dots", v -> pageMenu());
        pageDots.setVisibility(View.GONE);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(44), dp(44));
        dlp.leftMargin = dp(6);
        top.addView(pageDots, dlp);
        topBar = top;
        browser.addView(top, new LinearLayout.LayoutParams(-1, -2));

        pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setVisibility(View.GONE);
        pb.getProgressDrawable().setColorFilter(ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        browser.addView(pb, new LinearLayout.LayoutParams(-1, dp(3)));

        content = new FrameLayout(this);
        browser.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));

        buildFind();
        browser.addView(findBar, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(PANEL);
        nav.addView(icoBtn("back", v -> { if (cur.web.canGoBack()) cur.web.goBack(); }), new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(icoBtn("fwd", v -> { if (cur.web.canGoForward()) cur.web.goForward(); }), new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(navCenter(), new LinearLayout.LayoutParams(0, -1, 1f));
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
        tabCount.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int b, int c) { }
            public void onTextChanged(CharSequence x, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable x) {
                tabCount.animate().cancel();
                tabCount.setScaleX(1.4f);
                tabCount.setScaleY(1.4f);
                tabCount.animate().scaleX(1f).scaleY(1f).setDuration(300)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2.5f)).start();
            }
        });
        holder.addView(tabCount, new LinearLayout.LayoutParams(dp(30), dp(30)));
        nav.addView(holder, new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(icoBtn("menu", v -> menu()), new LinearLayout.LayoutParams(0, -1, 1f));
        navBar = nav;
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
        View back = icoBtn("back", v -> hideSwitcher());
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
                Uri ou = r.getUrl();
                if ("orbit.start".equals(ou.getHost()) && ou.getPath() != null && ou.getPath().length() > 1) {
                    String eq = ou.getEncodedQuery();
                    handleOrbit(Uri.parse("orbit://" + ou.getPath().substring(1) + "/" + (eq == null ? "" : "?" + eq)), v);
                    return true;
                }
                return !("http".equals(sc) || "https".equals(sc));
            }
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri ru = r.getUrl();
                String hh = ru.getHost();
                if ("orbit.start".equals(hh)) {
                    String pth = ru.getPath();
                    if (r.isForMainFrame() && (pth == null || pth.isEmpty() || pth.equals("/"))) {
                        try {
                            java.util.HashMap<String, String> hd = new java.util.HashMap<>();
                            hd.put("Cache-Control", "no-store");
                            return new android.webkit.WebResourceResponse("text/html", "utf-8", 200, "OK", hd,
                                    new java.io.ByteArrayInputStream(startHtml(t.priv).getBytes("UTF-8")));
                        } catch (Exception e) { }
                    }
                    return new android.webkit.WebResourceResponse("text/plain", "utf-8", new java.io.ByteArrayInputStream(new byte[0]));
                }
                if (sp.getBoolean("ads", true) && isAd(hh))
                    return new android.webkit.WebResourceResponse("text/plain", "utf-8", new java.io.ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override
            public void onPageStarted(WebView v, String u, Bitmap f) {
                if (u != null && u.startsWith("https://orbit.start")) u = "";
                t.url = u;
                if (t == cur && !bar.hasFocus()) bar.setText(label(u));
                if (t == cur) updTop();
            }
            @Override
            public void onPageFinished(WebView v, String u) {
                bhAdd(t, u, v.getTitle());
                if (sp.getBoolean("night", false) && t.url != null && !t.url.isEmpty()) v.evaluateJavascript(nightJs(true), null);
                String ti = v.getTitle();
                if (ti != null && !ti.isEmpty()) t.title = ti;
            }
        });
        t.web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                if (p > 15 && t.url != null && !t.url.isEmpty() && sp.getBoolean("night", false)) v.evaluateJavascript(nightJs(true), null);
                if (t != cur) return;
                android.animation.ObjectAnimator.ofInt(pb, "progress", p).setDuration(200).start();
                if (p < 100) {
                    pb.animate().cancel();
                    pb.setAlpha(1f);
                    pb.setVisibility(View.VISIBLE);
                } else {
                    pb.animate().alpha(0f).setDuration(350).withEndAction(() -> { pb.setVisibility(View.GONE); pb.setAlpha(1f); }).start();
                }
            }
            @Override
            public void onReceivedTitle(WebView v, String ti) {
                if (ti != null && !ti.isEmpty()) t.title = ti;
            }
        });
        t.web.addJavascriptInterface(new Bridge(t), "Orbit");
        t.web.setOnLongClickListener(v -> longPress(t));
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
        hideFind();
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
        c.setOnTouchListener((v, ev) -> {
            int a = ev.getAction();
            if (a == android.view.MotionEvent.ACTION_DOWN) v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
            else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL)
                v.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
            return false;
        });

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(t.title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(13);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        TextView x = new TextView(this);
        x.setText("×");
        x.setTextColor(Color.WHITE);
        x.setTextSize(22);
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
            ph.setText(t.priv ? "Приватная вкладка" : label(t.url));
            ph.setTextSize(14);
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
        if (cur == null || cur.url == null || !cur.url.isEmpty()) return;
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

    void startOld(Tab t) {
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
        h.append("</style></head><body><div class=pl></div><h1>OrBit Lite</h1>");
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
        String url, ua, cookie, mime, name, err, cat = "Другое";
        boolean priv, finalDone;
        Uri file;
        volatile long done, total;
        volatile int state;
        volatile boolean cancel;
        long lastBytes, lastTime, time;
        float speed;
        int nid;
        LinearLayout row;
        TextView nameV, infoV, a1, a2, a3, badge;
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
        hdr.setPadding(dp(6), dp(16), dp(6), dp(2));
        hdr.addView(icoBtn("back", v -> hideDownloads()), new LinearLayout.LayoutParams(dp(52), dp(48)));
        TextView ti = new TextView(this);
        ti.setText("Загрузки");
        ti.setTextColor(Color.WHITE);
        ti.setTextSize(22);
        hdr.addView(ti, new LinearLayout.LayoutParams(0, -2, 1f));
        hdr.addView(icoBtn("folder", v -> locDialog(null)), new LinearLayout.LayoutParams(dp(52), dp(48)));
        dlView.addView(hdr, new LinearLayout.LayoutParams(-1, -2));
        dlDir = new TextView(this);
        dlDir.setTextColor(0xFF8A8FA3);
        dlDir.setTextSize(13);
        dlDir.setPadding(dp(20), dp(2), dp(20), dp(10));
        dlDir.setText("Папка: " + dirLabel());
        dlDir.setOnClickListener(v -> locDialog(null));
        dlView.addView(dlDir, new LinearLayout.LayoutParams(-1, -2));
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(this);
        chips.setPadding(dp(16), dp(2), dp(16), dp(10));
        hs.addView(chips);
        dlView.addView(hs, new LinearLayout.LayoutParams(-1, -2));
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

        void updEmpty() {
        buildChips();
        applyFilter();
    }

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
        d.cat = sortName(d.name, d.mime);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(6));
        c.setBackground(pill(d.priv ? PFIELD : FIELD, 20));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        d.badge = new TextView(this);
        d.badge.setGravity(Gravity.CENTER);
        d.badge.setTextColor(Color.WHITE);
        d.badge.setTextSize(11);
        d.badge.setTypeface(null, android.graphics.Typeface.BOLD);
        top.addView(d.badge, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        d.nameV = new TextView(this);
        d.nameV.setTextColor(Color.WHITE);
        d.nameV.setTextSize(15);
        d.nameV.setSingleLine(true);
        d.nameV.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        tx.addView(d.nameV, new LinearLayout.LayoutParams(-1, -2));
        d.infoV = new TextView(this);
        d.infoV.setTextColor(0xFF8A8FA3);
        d.infoV.setTextSize(13);
        d.infoV.setPadding(0, dp(3), 0, 0);
        tx.addView(d.infoV, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = dp(12);
        top.addView(tx, tl);
        c.addView(top, new LinearLayout.LayoutParams(-1, -2));
        d.bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        d.bar.setMax(1000);
        d.bar.getProgressDrawable().setColorFilter(ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(5));
        bp.topMargin = dp(12);
        c.addView(d.bar, bp);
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
        if (d.state != 0 && d.time == 0) {
            d.time = System.currentTimeMillis();
            d.cat = sortName(d.name, d.mime);
            updEmpty();
        }
        d.nameV.setText(d.name);
        d.badge.setText(extOf(d.name));
        d.badge.setBackground(pill(catColor(d.cat), 14));
        String pre = d.priv ? "Приватная  ·  " : "";
        String sz = d.total > 0 ? fmt(d.done) + " / " + fmt(d.total) : fmt(d.done);
        if (d.state == 0) {
            d.bar.setVisibility(View.VISIBLE);
            if (d.total > 0) {
                d.bar.setIndeterminate(false);
                int pr = (int) (1000L * d.done / d.total);
                android.animation.ObjectAnimator.ofInt(d.bar, "progress", pr).setDuration(450).start();
                long left = d.speed > 1 ? (long) ((d.total - d.done) / d.speed) : -1;
                d.infoV.setText(pre + pr / 10 + "%  ·  " + sz + "\n" + fmt((long) d.speed) + "/с  ·  осталось " + eta(left));
            } else {
                d.bar.setIndeterminate(true);
                d.infoV.setText(pre + sz + "\n" + fmt((long) d.speed) + "/с");
            }
            d.a1.setText("Отмена");
            d.a1.setOnClickListener(v -> { d.cancel = true; d.a1.setText("Отмена…"); });
            d.a1.setVisibility(View.VISIBLE);
            d.a2.setVisibility(View.GONE);
            d.a3.setVisibility(View.GONE);
        } else {
            d.bar.setVisibility(View.GONE);
            d.infoV.setText(pre + (d.state == 1 ? fmt(d.done) + "  ·  " + fmtTime(d.time) : d.state == 2 ? "Ошибка: " + d.err : "Отменено"));
            d.a1.setVisibility(View.VISIBLE);
            if (d.state == 1) {
                d.a1.setText("Открыть");
                d.a1.setOnClickListener(v -> openDl(d));
                d.a2.setText("Переименовать");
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
        d.row.animate().alpha(0f).translationX(dp(60)).setDuration(180).withEndAction(() -> {
            final View row = d.row;
            final int h0 = row.getHeight();
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(h0, 0);
            va.setDuration(200);
            va.addUpdateListener(a -> {
                ViewGroup.LayoutParams lp = row.getLayoutParams();
                lp.height = (int) a.getAnimatedValue();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    float f = 1f - a.getAnimatedFraction();
                    ((ViewGroup.MarginLayoutParams) lp).topMargin = (int) (dp(6) * f);
                    ((ViewGroup.MarginLayoutParams) lp).bottomMargin = (int) (dp(6) * f);
                }
                row.setLayoutParams(lp);
            });
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator an) {
                    dlList.removeView(row);
                    dls.remove(d);
                    updEmpty();
                    saveHist();
                }
            });
            va.start();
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
                    o.put("t", d.time);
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
                d.time = o.optLong("t", 0);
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
            toast("Такую ссылку скачать нельзя");
            return;
        }
        if (!destReady()) {
            pend = new Object[]{url, ua, cd, mime, len, priv, nm};
            toast("Сначала выбери папку для загрузок");
            pickDir();
            return;
        }
        if (nm == null) nm = URLUtil.guessFileName(url, cd, mime);
        if (nm.toLowerCase().endsWith(".bin") && (mime == null || mime.isEmpty() || mime.contains("octet-stream")))
            nm = nm.substring(0, nm.length() - 4);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 5);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog d = sheet(box);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        TextView ti = new TextView(this);
        ti.setText("Скачать файл");
        ti.setTextColor(Color.WHITE);
        ti.setTextSize(20);
        ti.setPadding(dp(4), 0, 0, dp(14));
        box.addView(ti);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView bg = new TextView(this);
        bg.setText(extOf(nm));
        bg.setGravity(Gravity.CENTER);
        bg.setTextColor(Color.WHITE);
        bg.setTextSize(11);
        bg.setTypeface(null, android.graphics.Typeface.BOLD);
        bg.setBackground(pill(catColor(sortName(nm, mime)), 14));
        row.addView(bg, new LinearLayout.LayoutParams(dp(46), dp(46)));
        final EditText e = new EditText(this);
        e.setText(nm);
        e.setSingleLine(true);
        e.setTextColor(Color.WHITE);
        e.setTextSize(15);
        e.setBackground(pill(FIELD, 16));
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(0, -2, 1f);
        el.leftMargin = dp(12);
        row.addView(e, el);
        box.addView(row);
        TextView hint = gray("Если сайт не указал тип, расширение подставится само");
        hint.setTextSize(12);
        hint.setPadding(dp(4), dp(8), 0, 0);
        box.addView(hint);
        TextView sz = gray("Размер: " + (len > 0 ? fmt(len) : "неизвестно"));
        sz.setPadding(dp(4), dp(14), 0, 0);
        box.addView(sz);
        TextView fo = new TextView(this);
        fo.setText("Папка: " + dirLabel() + "  ·  изменить");
        fo.setTextColor(ACC);
        fo.setTextSize(14);
        fo.setPadding(dp(4), dp(8), 0, dp(4));
        final String cur2 = nm;
        fo.setOnClickListener(v -> {
            final String typed = e.getText().toString();
            d.dismiss();
            locDialog(() -> askDownload(url, ua, cd, mime, len, priv, typed.isEmpty() ? cur2 : typed));
        });
        box.addView(fo);
        LinearLayout btns = new LinearLayout(this);
        TextView no = new TextView(this);
        no.setText("Отмена");
        no.setGravity(Gravity.CENTER);
        no.setTextColor(Color.WHITE);
        no.setTextSize(16);
        no.setBackground(pill(FIELD, 26));
        no.setOnClickListener(v -> d.dismiss());
        TextView ok = new TextView(this);
        ok.setText("Скачать");
        ok.setGravity(Gravity.CENTER);
        ok.setTextColor(Color.WHITE);
        ok.setTextSize(16);
        ok.setBackground(pill(ACC, 26));
        ok.setOnClickListener(v -> {
            d.dismiss();
            startDl(url, ua, mime, priv, e.getText().toString(), len);
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, dp(50), 1f);
        b1.setMargins(dp(4), dp(14), dp(6), dp(4));
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, dp(50), 1f);
        b2.setMargins(dp(6), dp(14), dp(4), dp(4));
        btns.addView(no, b1);
        btns.addView(ok, b2);
        box.addView(btns);
        d.show();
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

    
    static final String DESK_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    static final String[] ADH = {"doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
            "adnxs.com", "taboola.com", "outbrain.com", "criteo.com", "criteo.net", "adsrvr.org", "pubmatic.com",
            "rubiconproject.com", "openx.net", "amazon-adsystem.com", "popads.net", "propellerads.com", "exoclick.com",
            "mgid.com", "adform.net", "moatads.com", "scorecardresearch.com", "yandexadexchange.net", "an.yandex.ru",
            "adfox.ru", "ad.mail.ru", "smartadserver.com", "teads.tv", "casalemedia.com", "3lift.com", "revcontent.com", "adcolony.com"};

    boolean full = false;
    View topBar, navBar;
    LinearLayout findBar;
    EditText findIn;
    TextView findCnt;

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    static final java.util.HashSet<String> AD_SET = new java.util.HashSet<>(java.util.Arrays.asList(ADH));

    boolean isAd(String host) {
        if (host == null) return false;
        String h = host;
        while (true) {
            if (AD_SET.contains(h)) return true;
            int i = h.indexOf('.');
            if (i < 0) return false;
            h = h.substring(i + 1);
        }
    }

    String nightJs(boolean on) {
        String css = "html{filter:invert(1) hue-rotate(180deg)!important;background:#fff}img,video,picture,canvas,iframe{filter:invert(1) hue-rotate(180deg)!important}";
        return "(function(){try{var e=document.getElementById('orbit-night');"
                + (on ? "if(!e){e=document.createElement('style');e.id='orbit-night';e.textContent='" + css + "';document.documentElement.appendChild(e);}" : "if(e)e.remove();")
                + "}catch(x){}})()";
    }

    void applyTab(Tab t) {
        WebSettings st = t.web.getSettings();
        boolean eco = sp.getBoolean("eco", false);
        st.setBlockNetworkImage(eco);
        st.setLoadsImagesAutomatically(!eco);
        st.setTextZoom(sp.getInt("zoom", 100));
        uaInit();
        st.setUserAgentString(t.desktop ? deskUa : mobUa);
        st.setUseWideViewPort(true);
        st.setSupportZoom(true);
        st.setBuiltInZoomControls(true);
        st.setDisplayZoomControls(false);
        st.setLayoutAlgorithm(WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING);
        st.setLoadWithOverviewMode(true);
    }

        void focusBar() {
        if (cur != null) cur.web.clearFocus();
        bar.requestFocus();
        bar.selectAll();
        bar.postDelayed(() -> {
            android.view.inputmethod.InputMethodManager m = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            m.showSoftInput(bar, 0);
        }, 150);
    }

    void toggleFull() {
        full = !full;
        topBar.setVisibility(full ? View.GONE : View.VISIBLE);
        navBar.setVisibility(full ? View.GONE : View.VISIBLE);
        if (full) hideFind();
        getWindow().getDecorView().setSystemUiVisibility(full
                ? (View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
                : View.SYSTEM_UI_FLAG_VISIBLE);
        if (full) toast("Нажми «Назад», чтобы выйти из полного экрана");
    }

        void buildFind() {
        findBar = new LinearLayout(this);
        findBar.setGravity(Gravity.CENTER_VERTICAL);
        findBar.setBackgroundColor(PANEL);
        findBar.setPadding(dp(12), dp(6), dp(6), dp(6));
        findBar.setVisibility(View.GONE);
        findIn = new EditText(this);
        findIn.setSingleLine(true);
        findIn.setHint("Найти на странице");
        findIn.setTextColor(Color.WHITE);
        findIn.setHintTextColor(0xFF8A8FA3);
        findIn.setTextSize(15);
        findIn.setBackground(pill(FIELD, 20));
        findIn.setPadding(dp(14), dp(8), dp(14), dp(8));
        findIn.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int b, int c) { }
            public void onTextChanged(CharSequence x, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable x) {
                if (cur == null) return;
                if (x.length() == 0) { cur.web.clearMatches(); findCnt.setText(""); }
                else cur.web.findAllAsync(x.toString());
            }
        });
        findCnt = new TextView(this);
        findCnt.setTextColor(0xFF8A8FA3);
        findCnt.setTextSize(13);
        findCnt.setPadding(dp(8), 0, dp(4), 0);
        findBar.addView(findIn, new LinearLayout.LayoutParams(0, -2, 1f));
        findBar.addView(findCnt);
        findBar.addView(icoBtn("up", v -> { if (cur != null) cur.web.findNext(false); }), new LinearLayout.LayoutParams(dp(42), dp(42)));
        findBar.addView(icoBtn("down", v -> { if (cur != null) cur.web.findNext(true); }), new LinearLayout.LayoutParams(dp(42), dp(42)));
        findBar.addView(icoBtn("close", v -> hideFind()), new LinearLayout.LayoutParams(dp(42), dp(42)));
    }

    void showFind() {
        if (cur.url == null || cur.url.isEmpty()) { toast("Сначала открой страницу"); return; }
        findBar.setVisibility(View.VISIBLE);
        findBar.setAlpha(0f);
        findBar.animate().alpha(1f).setDuration(180).start();
        cur.web.setFindListener((i, n, d) -> findCnt.setText(n == 0 ? "0" : (i + 1) + "/" + n));
        findIn.setText("");
        findIn.requestFocus();
        findIn.post(() -> ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(findIn, 0));
    }

    void hideFind() {
        if (findBar == null || findBar.getVisibility() != View.VISIBLE) return;
        findBar.setVisibility(View.GONE);
        if (cur != null) cur.web.clearMatches();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(findIn.getWindowToken(), 0);
    }

    java.util.ArrayList<String[]> bms() {
        java.util.ArrayList<String[]> l = new java.util.ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("bm", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new String[]{o.getString("t"), o.getString("u")});
            }
        } catch (Exception e) { }
        return l;
    }

    void saveBms(java.util.ArrayList<String[]> l) {
        try {
            JSONArray a = new JSONArray();
            for (String[] b : l) {
                JSONObject o = new JSONObject();
                o.put("t", b[0]);
                o.put("u", b[1]);
                a.put(o);
            }
            sp.edit().putString("bm", a.toString()).apply();
        } catch (Exception e) { }
    }

    void addBookmark() {
        if (cur.priv) { toast("В приватной вкладке закладки не сохраняются"); return; }
        if (cur.url == null || cur.url.isEmpty()) { toast("Сначала открой страницу"); return; }
        java.util.ArrayList<String[]> l = bms();
        for (String[] b : l) if (b[1].equals(cur.url)) { toast("Уже в закладках"); return; }
        l.add(0, new String[]{cur.title, cur.url});
        saveBms(l);
        toast("Добавлено в закладки");
    }

    void shareUrl() {
        if (cur.url == null || cur.url.isEmpty()) { toast("Сначала открой страницу"); return; }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, cur.url);
        startActivity(Intent.createChooser(i, "Поделиться"));
    }

    void savePdf() {
        if (cur.url == null || cur.url.isEmpty()) { toast("Сначала открой страницу"); return; }
        try {
            android.print.PrintManager pm = (android.print.PrintManager) getSystemService(PRINT_SERVICE);
            String nm = cur.title.isEmpty() ? "page" : cur.title;
            pm.print(nm, cur.web.createPrintDocumentAdapter(nm), new android.print.PrintAttributes.Builder().build());
            toast("Выбери «Сохранить как PDF»");
        } catch (Exception e) { toast("Не удалось создать PDF"); }
    }

    void shot() {
        if (cur.priv) { toast("В приватной вкладке снимки запрещены"); return; }
        if (Build.VERSION.SDK_INT < 29) { toast("Снимки работают на Android 10+"); return; }
        try {
            int w = cur.web.getWidth(), h = cur.web.getHeight();
            if (w == 0 || h == 0) return;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            cur.web.draw(new Canvas(b));
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "OrBit_" + System.currentTimeMillis() + ".png");
            cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/png");
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/OrBit");
            Uri u = getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            OutputStream o = getContentResolver().openOutputStream(u);
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
            o.close();
            toast("Снимок сохранён: Pictures/OrBit");
        } catch (Exception e) { toast("Не удалось сделать снимок"); }
    }

    android.app.Dialog sheet(final View content) {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content, new ViewGroup.LayoutParams(-1, -2));
        GradientDrawable g = new GradientDrawable();
        g.setColor(cur != null && cur.priv ? PBG : PANEL);
        g.setCornerRadii(new float[]{dp(26), dp(26), dp(26), dp(26), 0, 0, 0, 0});
        sv.setBackground(g);
        sv.setPadding(dp(14), dp(18), dp(14), dp(14));
        d.setContentView(sv);
        android.view.Window w = d.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        w.setLayout(-1, -2);
        w.setGravity(Gravity.BOTTOM);
        w.setWindowAnimations(android.R.style.Animation_InputMethod);
        if (cur != null && cur.priv) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.setOnShowListener(x -> { if (content instanceof ViewGroup) cascade((ViewGroup) content, 14); });
        return d;
    }

    TextView gray(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(0xFF8A8FA3);
        t.setTextSize(14);
        return t;
    }

        LinearLayout mrow(String ic, String text, View right, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(10), dp(12), dp(10), dp(12));
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        r.setBackgroundResource(tv.resourceId);
        if (!ic.isEmpty()) r.addView(mini(ic, 0xFFB8BDD0, 24), new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = dp(ic.isEmpty() ? 0 : 16);
        r.addView(t, tl);
        if (right != null) r.addView(right, new LinearLayout.LayoutParams(-2, -2));
        r.setOnClickListener(l);
        return r;
    }

    TextView pillBtn(String t, View.OnClickListener l) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setTextSize(15);
        v.setGravity(Gravity.CENTER);
        v.setBackground(pill(FIELD, 26));
        v.setOnClickListener(l);
        return v;
    }

    void toggle(String key, boolean def) {
        boolean now = !sp.getBoolean(key, def);
        if (key.equals("tor")) { wipe(); setTor(now); return; }
        sp.edit().putBoolean(key, now).apply();
        applyMode();
        if (key.equals("night")) {
            for (Tab t : tabs) if (t.url != null && !t.url.isEmpty()) t.web.evaluateJavascript(nightJs(now), null);
        } else if (cur.url != null && !cur.url.isEmpty()) {
            cur.web.reload();
        }
    }

        View tile(String ic, String label, final String key, final boolean def) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        final Ico b = new Ico(this, ic);
        b.fill = 0.42f;
        final TextView st = new TextView(this);
        st.setTextSize(11);
        st.setGravity(Gravity.CENTER);
        TextView lb = new TextView(this);
        lb.setText(label);
        lb.setTextSize(12);
        lb.setTextColor(Color.WHITE);
        lb.setGravity(Gravity.CENTER);
        lb.setSingleLine(true);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(64), dp(54));
        bp.topMargin = dp(4);
        c.addView(b, bp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(6);
        c.addView(lb, lp);
        c.addView(st, new LinearLayout.LayoutParams(-2, -2));
        final Runnable upd = () -> {
            boolean on = sp.getBoolean(key, def);
            b.setBackground(pill(on ? ACC : FIELD, 18));
            b.color = on ? Color.WHITE : 0xFFB8BDD0;
            b.invalidate();
            st.setText(on ? "Вкл." : "Выкл.");
            st.setTextColor(on ? ACC : 0xFF8A8FA3);
        };
        upd.run();
        c.setOnClickListener(v -> {
            toggle(key, def);
            upd.run();
            v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()).start();
        });
        return c;
    }

        void menu() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog dlg = sheet(box);
        LinearLayout tiles = new LinearLayout(this);
        tiles.addView(tile("tor", "Tor", "tor", false), new LinearLayout.LayoutParams(0, -2, 1f));
        tiles.addView(tile("eco", "Экономия", "eco", false), new LinearLayout.LayoutParams(0, -2, 1f));
        tiles.addView(tile("shield", "Реклама", "ads", true), new LinearLayout.LayoutParams(0, -2, 1f));
        tiles.addView(tile("moon", "Ночной", "night", false), new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(tiles);
        LinearLayout two = new LinearLayout(this);
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, dp(52), 1f);
        a1.setMargins(dp(4), dp(18), dp(4), dp(8));
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, dp(52), 1f);
        a2.setMargins(dp(4), dp(18), dp(4), dp(8));
        two.addView(chipBtn("bookmark", "Закладки", v -> { dlg.dismiss(); bookmarksDialog(); }), a1);
        two.addView(chipBtn("download", "Загрузки", v -> { dlg.dismiss(); showDownloads(); }), a2);
        box.addView(two);
        box.addView(mrow("history", "История", null, v -> { dlg.dismiss(); historyDialog(); }));
        box.addView(mrow("private", "Новая приватная вкладка", null, v -> { dlg.dismiss(); newTabAndShow(true); }));
        box.addView(mrow("cookie", "Куки", null, v -> { dlg.dismiss(); cookieDialog(); }));
        box.addView(mrow("globe", "Поисковик", gray(ENG[sp.getInt("eng", 0)]), v -> { dlg.dismiss(); engineDialog(); }));
        box.addView(mrow("trash", "Очистить все данные", null, v -> {
            dlg.dismiss();
            wipe();
            bhClear();
            sp.edit().remove("recent").apply();
            toast("Очищено");
        }));
        TextView vt = gray("OrBit Lite " + ver());
        vt.setTextSize(12);
        vt.setGravity(Gravity.CENTER);
        vt.setPadding(0, dp(10), 0, dp(2));
        box.addView(vt);
        dlg.show();
    }

        void zoomDialog() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog d = sheet(box);
        TextView ti = new TextView(this);
        ti.setText("Масштаб");
        ti.setTextColor(Color.WHITE);
        ti.setTextSize(20);
        ti.setPadding(dp(8), 0, 0, dp(8));
        box.addView(ti);
        int[] zs = {75, 90, 100, 110, 125, 150, 175, 200};
        int curz = sp.getInt("zoom", 100);
        for (final int z : zs) {
            View mark = new View(this);
            if (z == curz) mark = mini("check", ACC, 28);
            else { mark.setMinimumWidth(dp(28)); mark.setMinimumHeight(dp(28)); }
            box.addView(mrow("", z + "%", mark, v -> {
                sp.edit().putInt("zoom", z).apply();
                applyMode();
                d.dismiss();
            }));
        }
        d.show();
    }

        void bookmarksDialog() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog d = sheet(box);
        TextView ti = new TextView(this);
        ti.setText("Закладки");
        ti.setTextColor(Color.WHITE);
        ti.setTextSize(20);
        ti.setPadding(dp(8), 0, 0, dp(8));
        box.addView(ti);
        java.util.ArrayList<String[]> l = bms();
        if (l.isEmpty()) {
            TextView e = gray("Пока пусто.\nМеню сайта → Добавить в закладки");
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(30), 0, dp(30));
            box.addView(e);
        }
        for (final String[] b : l) {
            Ico x = mini("close", 0xFF8A8FA3, 40);
            x.fill = 0.45f;
            x.setOnClickListener(v -> {
                java.util.ArrayList<String[]> n = bms();
                for (int i = n.size() - 1; i >= 0; i--) if (n.get(i)[1].equals(b[1])) n.remove(i);
                saveBms(n);
                d.dismiss();
                bookmarksDialog();
            });
            box.addView(mrow("bookmark", b[0].isEmpty() ? label(b[1]) : b[0], x, v -> { d.dismiss(); cur.web.loadUrl(b[1]); }));
        }
        d.show();
    }

    String dial(String title, String url, int i) {
        String l = title.isEmpty() ? "?" : new String(Character.toChars(title.codePointAt(0))).toUpperCase();
        int hue = Math.abs(title.hashCode() % 360);
        return "<a class=\"k a\" style=\"animation-delay:" + (120 + i * 35) + "ms\" href=\"" + esc(url)
                + "\"><i style=\"background:hsl(" + hue + ",50%,42%)\">" + esc(l) + "</i><b>" + esc(title) + "</b></a>";
    }

        void start(Tab t) {
        t.title = "Новая вкладка";
        t.url = "";
        t.web.loadUrl("https://orbit.start/");
        if (t == cur) updTop();
    }

    
    static final String[] CATS = {"Все", "Видео", "Музыка", "Картинки", "Документы", "Архивы", "Приложения", "Другое"};
    String dlFilter = "Все";
    LinearLayout chips;
    Ico pageDots;

    static class Ico extends View {
        final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        final String kind;
        int color = Color.WHITE;
        float fill = 0.5f;

        Ico(android.content.Context ctx, String k) {
            super(ctx);
            kind = k;
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(resolveSize(getSuggestedMinimumWidth(), w), resolveSize(getSuggestedMinimumHeight(), h));
        }

        void ln(Canvas c, float k, float a, float b, float x, float y) {
            c.drawLine(a * k, b * k, x * k, y * k, p);
        }

        void poly(Canvas c, float k, float... v) {
            android.graphics.Path q = new android.graphics.Path();
            q.moveTo(v[0] * k, v[1] * k);
            for (int i = 2; i + 1 < v.length; i += 2) q.lineTo(v[i] * k, v[i + 1] * k);
            c.drawPath(q, p);
        }

        void head(Canvas c, float k, float x, float y, float dx, float dy) {
            double a = Math.atan2(dy, dx);
            for (int s = -1; s <= 1; s += 2) {
                double b = a + Math.PI + s * 0.6;
                c.drawLine(x * k, y * k, (float) ((x + 4 * Math.cos(b)) * k), (float) ((y + 4 * Math.sin(b)) * k), p);
            }
        }

        void dot(Canvas c, float k, float x, float y, float r) {
            p.setStyle(android.graphics.Paint.Style.FILL);
            c.drawCircle(x * k, y * k, r * k, p);
            p.setStyle(android.graphics.Paint.Style.STROKE);
        }

        @Override
        protected void onDraw(Canvas c) {
            float sz = Math.min(getWidth(), getHeight()) * fill;
            float k = sz / 24f;
            c.save();
            c.translate((getWidth() - sz) / 2f, (getHeight() - sz) / 2f);
            p.setColor(color);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(2f * k);
            switch (kind) {
                case "back": poly(c, k, 15, 5, 8, 12, 15, 19); break;
                case "fwd": poly(c, k, 9, 5, 16, 12, 9, 19); break;
                case "search":
                    c.drawCircle(10.5f * k, 10.5f * k, 6.5f * k, p);
                    ln(c, k, 15.3f, 15.3f, 20, 20);
                    break;
                case "zoom":
                    c.drawCircle(10.5f * k, 10.5f * k, 6.5f * k, p);
                    ln(c, k, 15.3f, 15.3f, 20, 20);
                    ln(c, k, 8, 10.5f, 13, 10.5f);
                    ln(c, k, 10.5f, 8, 10.5f, 13);
                    break;
                case "menu":
                    ln(c, k, 4, 7, 20, 7);
                    ln(c, k, 4, 12, 20, 12);
                    ln(c, k, 4, 17, 20, 17);
                    break;
                case "dots":
                    dot(c, k, 12, 5, 1.9f);
                    dot(c, k, 12, 12, 1.9f);
                    dot(c, k, 12, 19, 1.9f);
                    break;
                case "refresh":
                    c.drawArc(new android.graphics.RectF(5 * k, 5 * k, 19 * k, 19 * k), -60, 290, false, p);
                    head(c, k, 7.5f, 6.64f, 0.766f, -0.643f);
                    break;
                case "share":
                    c.drawCircle(18 * k, 5 * k, 2.5f * k, p);
                    c.drawCircle(6 * k, 12 * k, 2.5f * k, p);
                    c.drawCircle(18 * k, 19 * k, 2.5f * k, p);
                    ln(c, k, 8.2f, 10.8f, 15.8f, 6.2f);
                    ln(c, k, 8.2f, 13.2f, 15.8f, 17.8f);
                    break;
                case "bookmark": poly(c, k, 7, 4, 17, 4, 17, 20, 12, 16, 7, 20, 7, 4); break;
                case "desktop":
                    c.drawRoundRect(new android.graphics.RectF(3 * k, 5 * k, 21 * k, 16 * k), 2 * k, 2 * k, p);
                    ln(c, k, 9, 20, 15, 20);
                    ln(c, k, 12, 16, 12, 20);
                    break;
                case "download":
                    ln(c, k, 12, 4, 12, 15);
                    poly(c, k, 7.5f, 10.5f, 12, 15, 16.5f, 10.5f);
                    ln(c, k, 5, 20, 19, 20);
                    break;
                case "camera":
                    c.drawRoundRect(new android.graphics.RectF(3 * k, 7 * k, 21 * k, 19 * k), 3 * k, 3 * k, p);
                    c.drawCircle(12 * k, 13 * k, 3.3f * k, p);
                    poly(c, k, 8, 7, 9.5f, 4.5f, 14.5f, 4.5f, 16, 7);
                    break;
                case "full":
                    poly(c, k, 4, 9, 4, 4, 9, 4);
                    poly(c, k, 15, 4, 20, 4, 20, 9);
                    poly(c, k, 20, 15, 20, 20, 15, 20);
                    poly(c, k, 9, 20, 4, 20, 4, 15);
                    break;
                case "private":
                    poly(c, k, 5, 10, 8, 4, 16, 4, 19, 10);
                    ln(c, k, 3, 10, 21, 10);
                    c.drawCircle(8 * k, 16 * k, 2.6f * k, p);
                    c.drawCircle(16 * k, 16 * k, 2.6f * k, p);
                    ln(c, k, 10.6f, 16, 13.4f, 16);
                    break;
                case "cookie":
                    c.drawCircle(12 * k, 12 * k, 8 * k, p);
                    dot(c, k, 9, 10, 1.1f);
                    dot(c, k, 14, 9, 1.1f);
                    dot(c, k, 11, 15, 1.1f);
                    dot(c, k, 15, 14.5f, 1.1f);
                    break;
                case "globe":
                    c.drawCircle(12 * k, 12 * k, 8 * k, p);
                    c.drawOval(new android.graphics.RectF(8 * k, 4 * k, 16 * k, 20 * k), p);
                    ln(c, k, 4, 12, 20, 12);
                    break;
                case "trash":
                    ln(c, k, 5, 7, 19, 7);
                    poly(c, k, 9, 7, 9, 4, 15, 4, 15, 7);
                    poly(c, k, 7, 7, 8, 20, 16, 20, 17, 7);
                    break;
                case "tor":
                    c.drawCircle(12 * k, 12 * k, 8 * k, p);
                    c.drawCircle(12 * k, 12 * k, 4.5f * k, p);
                    dot(c, k, 12, 12, 1.4f);
                    break;
                case "eco": {
                    android.graphics.Path q = new android.graphics.Path();
                    q.moveTo(6 * k, 18 * k);
                    q.cubicTo(6 * k, 9 * k, 11 * k, 5 * k, 19 * k, 5 * k);
                    q.cubicTo(19 * k, 13 * k, 15 * k, 18 * k, 6 * k, 18 * k);
                    c.drawPath(q, p);
                    ln(c, k, 6, 18, 12, 12);
                    break;
                }
                case "shield": {
                    android.graphics.Path q = new android.graphics.Path();
                    q.moveTo(12 * k, 3 * k);
                    q.lineTo(19 * k, 6 * k);
                    q.lineTo(19 * k, 12 * k);
                    q.cubicTo(19 * k, 16.5f * k, 16 * k, 19.5f * k, 12 * k, 21 * k);
                    q.cubicTo(8 * k, 19.5f * k, 5 * k, 16.5f * k, 5 * k, 12 * k);
                    q.lineTo(5 * k, 6 * k);
                    q.close();
                    c.drawPath(q, p);
                    break;
                }
                case "moon": {
                    android.graphics.Path a = new android.graphics.Path();
                    a.addCircle(12 * k, 12 * k, 8.5f * k, android.graphics.Path.Direction.CW);
                    android.graphics.Path b = new android.graphics.Path();
                    b.addCircle(16.5f * k, 8.5f * k, 7.5f * k, android.graphics.Path.Direction.CW);
                    a.op(b, android.graphics.Path.Op.DIFFERENCE);
                    c.drawPath(a, p);
                    break;
                }
                case "plus":
                    ln(c, k, 12, 5, 12, 19);
                    ln(c, k, 5, 12, 19, 12);
                    break;
                case "close":
                    ln(c, k, 6, 6, 18, 18);
                    ln(c, k, 18, 6, 6, 18);
                    break;
                case "check": poly(c, k, 5, 12.5f, 10, 17.5f, 19, 7); break;
                case "up": poly(c, k, 6, 15, 12, 9, 18, 15); break;
                case "down": poly(c, k, 6, 9, 12, 15, 18, 9); break;
                case "folder": poly(c, k, 3, 6, 9, 6, 11, 9, 21, 9, 21, 19, 3, 19, 3, 6); break;
                case "history":
                    c.drawCircle(12 * k, 12 * k, 8 * k, p);
                    poly(c, k, 12, 7, 12, 12, 15.5f, 14);
                    break;
                case "copy":
                    c.drawRoundRect(new android.graphics.RectF(8 * k, 8 * k, 19 * k, 19 * k), 2 * k, 2 * k, p);
                    poly(c, k, 5, 15, 5, 5, 15, 5, 15, 8);
                    break;
                case "home":
                    poly(c, k, 3.5f, 11, 12, 4, 20.5f, 11);
                    poly(c, k, 6, 9.5f, 6, 20, 10, 20, 10, 14.5f, 14, 14.5f, 14, 20, 18, 20, 18, 9.5f);
                    break;
                default: break;
            }
            c.restore();
        }
    }

    Ico icoBtn(String k, View.OnClickListener l) {
        Ico i = new Ico(this, k);
        i.setOnClickListener(l);
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        i.setBackgroundResource(tv.resourceId);
        i.setOnTouchListener((v, ev) -> {
            int a = ev.getAction();
            if (a == android.view.MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.82f).scaleY(0.82f).setDuration(80).start();
                v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            } else if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(260)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start();
            }
            return false;
        });
        return i;
    }

    Ico mini(String kind, int color, int sizeDp) {
        Ico i = new Ico(this, kind);
        i.color = color;
        i.fill = 0.9f;
        i.setMinimumWidth(dp(sizeDp));
        i.setMinimumHeight(dp(sizeDp));
        return i;
    }

    void updTop() {
        if (cur == null) return;
        boolean on = cur.url != null && !cur.url.isEmpty();
        if (pageDots != null) pageDots.setVisibility(on ? View.VISIBLE : View.GONE);
        if (navSearch != null && navHome != null) {
            navSearch.setVisibility(on ? View.GONE : View.VISIBLE);
            navHome.setVisibility(on ? View.VISIBLE : View.GONE);
        }
    }

    String ver() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    LinearLayout chipBtn(String ic, String text, View.OnClickListener l) {
        LinearLayout v = new LinearLayout(this);
        v.setGravity(Gravity.CENTER);
        v.setBackground(pill(FIELD, 26));
        v.addView(mini(ic, 0xFFB8BDD0, 22), new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(15);
        t.setPadding(dp(10), 0, 0, 0);
        v.addView(t);
        v.setOnClickListener(l);
        return v;
    }

    android.app.Dialog popup(final View content) {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        final ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(content, new ViewGroup.LayoutParams(-1, -2));
        sv.setBackground(pill(cur != null && cur.priv ? PBG : PANEL, 24));
        sv.setPadding(dp(8), dp(10), dp(8), dp(10));
        d.setContentView(sv);
        android.view.Window w = d.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        w.setLayout(dp(300), -2);
        w.setGravity(Gravity.TOP | Gravity.END);
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.x = dp(10);
        lp.y = dp(52);
        w.setAttributes(lp);
        if (cur != null && cur.priv) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        sv.setPivotX(dp(280));
        sv.setPivotY(0);
        sv.setAlpha(0f);
        sv.setScaleX(0.86f);
        sv.setScaleY(0.86f);
        d.setOnShowListener(x -> {
            sv.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200)
                    .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            if (content instanceof ViewGroup) cascade((ViewGroup) content, 14);
        });
        return d;
    }

    void pageMenu() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog dlg = popup(box);
        box.addView(mrow("refresh", "Обновить", null, v -> { dlg.dismiss(); cur.web.reload(); }));
        box.addView(mrow("share", "Поделиться", null, v -> { dlg.dismiss(); shareUrl(); }));
        box.addView(mrow("bookmark", "Добавить в закладки", null, v -> { dlg.dismiss(); addBookmark(); }));
        box.addView(mrow("search", "Найти на странице", null, v -> { dlg.dismiss(); showFind(); }));
        final android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(cur.desktop);
        sw.setClickable(false);
        box.addView(mrow("desktop", "Версия для ПК", sw, v -> {
            cur.desktop = !cur.desktop;
            sw.setChecked(cur.desktop);
            applyTab(cur);
            if (cur.url != null && !cur.url.isEmpty()) cur.web.reload();
        }));
        box.addView(mrow("zoom", "Масштаб", gray(sp.getInt("zoom", 100) + "%"), v -> { dlg.dismiss(); zoomDialog(); }));
        box.addView(mrow("download", "Сохранить как PDF", null, v -> { dlg.dismiss(); savePdf(); }));
        box.addView(mrow("camera", "Сделать снимок", null, v -> { dlg.dismiss(); shot(); }));
        box.addView(mrow("full", "Полный экран", null, v -> { dlg.dismiss(); toggleFull(); }));
        dlg.show();
    }

    void buildChips() {
        if (chips == null) return;
        boolean any = dlFilter.equals("Все");
        for (Dl d : dls) if (d.cat.equals(dlFilter)) any = true;
        if (!any) dlFilter = "Все";
        chips.removeAllViews();
        for (final String c : CATS) {
            int n = 0;
            for (Dl d : dls) if (c.equals("Все") || d.cat.equals(c)) n++;
            if (n == 0 && !c.equals("Все")) continue;
            TextView t = new TextView(this);
            t.setText(c.equals("Все") ? c : c + "  " + n);
            t.setTextSize(14);
            t.setPadding(dp(16), dp(8), dp(16), dp(8));
            boolean sel = c.equals(dlFilter);
            t.setTextColor(sel ? Color.WHITE : 0xFFB8BDD0);
            t.setBackground(pill(sel ? ACC : FIELD, 20));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(8);
            t.setOnClickListener(v -> { dlFilter = c; buildChips(); applyFilter(); });
            chips.addView(t, lp);
        }
    }

    void applyFilter() {
        if (dlEmpty == null) return;
        int shown = 0;
        for (Dl d : dls) {
            if (d.row == null) continue;
            boolean ok = dlFilter.equals("Все") || d.cat.equals(dlFilter);
            d.row.setVisibility(ok ? View.VISIBLE : View.GONE);
            if (ok) shown++;
        }
        dlEmpty.setText(dls.isEmpty() ? "Пока нет загрузок" : "В этой категории пусто");
        dlEmpty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
    }

    int catColor(String cat) {
        switch (cat) {
            case "Видео": return 0xFF8E5BD9;
            case "Музыка": return 0xFFD9588E;
            case "Картинки": return 0xFF3FA37A;
            case "Документы": return 0xFF4C8BE0;
            case "Архивы": return 0xFFD69A3B;
            case "Приложения": return 0xFF2FA6B8;
            default: return 0xFF6B7390;
        }
    }

    String extOf(String name) {
        int i = name.lastIndexOf('.');
        if (i < 0 || i == name.length() - 1) return "FILE";
        String e = name.substring(i + 1).toUpperCase();
        return e.length() > 4 ? e.substring(0, 4) : e;
    }

    String fmtTime(long t) {
        boolean today = android.text.format.DateUtils.isToday(t);
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(today ? "HH:mm" : "d MMM, HH:mm", new java.util.Locale("ru"));
        return (today ? "сегодня, " : "") + f.format(new java.util.Date(t));
    }

    
    void hideKb() {
        try {
            android.view.inputmethod.InputMethodManager m = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            m.hideSoftInputFromWindow(bar.getWindowToken(), 0);
        } catch (Exception e) { }
    }

    class Bridge {
        final Tab t;
        Bridge(Tab t) { this.t = t; }

        boolean ok() { return t.url != null && t.url.isEmpty(); }

        @android.webkit.JavascriptInterface
        public String recents() {
            if (!ok() || t.priv) return "[]";
            return new JSONArray(MainActivity.this.recents()).toString();
        }

        @android.webkit.JavascriptInterface
        public void search(final String q) {
            if (!ok() || q == null) return;
            runOnUiThread(() -> { if (t == cur) go(q); });
        }

        @android.webkit.JavascriptInterface
        public void del(int i) {
            if (!ok() || t.priv) return;
            java.util.ArrayList<String> l = new java.util.ArrayList<>(MainActivity.this.recents());
            if (i >= 0 && i < l.size()) l.remove(i);
            sp.edit().putString("recent", TextUtils.join("\n", l)).apply();
        }

        @android.webkit.JavascriptInterface
        public void clear() {
            if (!ok() || t.priv) return;
            sp.edit().remove("recent").apply();
        }
    }

    String startHtml(boolean p) {
        StringBuilder h = new StringBuilder();
        h.append("<!doctype html><html><head><meta charset='utf-8'>");
        h.append("<meta name='viewport' content='width=device-width,initial-scale=1'><title>Новая вкладка</title><style>");
        h.append("*{-webkit-tap-highlight-color:transparent;box-sizing:border-box}");
        h.append("body{margin:0;min-height:100vh;padding:34px 20px 48px;color:#e8eaf0;font:16px system-ui,sans-serif;background:");
        h.append(p ? "radial-gradient(120% 60% at 50% 0%,#2b1a47,#0d0816 70%)" : "radial-gradient(120% 60% at 50% 0%,#1e2750,#0f1117 70%)");
        h.append(";background-attachment:fixed}");
        h.append("@keyframes f{from{opacity:0;transform:translateY(14px)}to{opacity:1;transform:none}}");
        h.append("@keyframes gl{0%,100%{filter:drop-shadow(0 0 6px #6c8cff55)}50%{filter:drop-shadow(0 0 16px #8f7cffaa)}}");
        h.append(".a{animation:f .55s cubic-bezier(.2,.7,.2,1) both}.lo{animation:gl 4s ease-in-out infinite}");
        h.append(".lg{display:flex;align-items:center;justify-content:center;gap:12px;margin:10px 0 26px}h1{font-size:26px;margin:0;font-weight:600;letter-spacing:.5px}");
        h.append(".q{width:100%;padding:16px 22px;border-radius:30px;border:1px solid #ffffff14;background:#ffffff14;color:#fff;font-size:17px;outline:none;transition:background .2s,border-color .2s}");
        h.append(".q:focus{background:#ffffff22;border-color:#6c8cff99}");
        h.append(".g{display:grid;grid-template-columns:repeat(4,1fr);gap:22px 6px;margin-top:34px}");
        h.append(".k{display:flex;flex-direction:column;align-items:center;min-width:0;text-decoration:none;color:#e8eaf0;font-size:12px}");
        h.append(".k i{width:56px;height:56px;border-radius:50%;display:flex;align-items:center;justify-content:center;font:600 24px system-ui;font-style:normal;color:#fff;box-shadow:0 6px 16px #0007;transition:transform .18s}");
        h.append(".k:active i{transform:scale(.9)}.k b{margin-top:8px;font-weight:400;max-width:100%;overflow:hidden;white-space:nowrap;text-overflow:ellipsis}");
        h.append(".s{margin:34px 6px 10px;color:#8a8fa3;font-size:14px;display:flex;justify-content:space-between}.s a{color:#8fb0ff;text-decoration:none}");
        h.append(".r{display:flex;align-items:center;margin:6px 0}.t{flex:1;min-width:0;padding:13px 16px;background:#ffffff12;border-radius:16px;color:#e8eaf0;text-decoration:none;overflow:hidden;white-space:nowrap;text-overflow:ellipsis}");
        h.append(".x{padding:12px 14px;color:#8a8fa3;text-decoration:none;font-size:20px}.n{color:#8a8fa3;text-align:center;margin-top:36px;line-height:1.55}");
        h.append("</style></head><body>");
        h.append("<div class='lg a'><svg class='lo' width='46' height='46' viewBox='0 0 64 64'><defs><radialGradient id='g' cx='35%' cy='30%' r='75%'><stop offset='0' stop-color='#d6e2ff'/><stop offset='.55' stop-color='#8fa8ff'/><stop offset='1' stop-color='#6a4fd0'/></radialGradient></defs>");
        h.append("<g transform='rotate(-22 32 32)'><path d='M5 32a27 9 0 0 1 54 0' fill='none' stroke='#b9c8ff' stroke-opacity='.5' stroke-width='2.6' stroke-linecap='round'/>");
        h.append("<circle cx='32' cy='32' r='14' fill='url(#g)'/>");
        h.append("<path d='M5 32a27 9 0 0 0 54 0' fill='none' stroke='#ffffff' stroke-width='2.8' stroke-linecap='round'/></g></svg><h1>OrBit Lite</h1></div>");
        h.append("<form id='f' class='a' style='animation-delay:60ms' action='https://orbit.start/s' method='get'><input class='q' id='q' name='q' placeholder='Поиск или адрес' autocomplete='off' enterkeyhint='search'></form>");
        h.append("<div class='g'>");
        String[][] sites = {{"Google", "https://www.google.com"}, {"YouTube", "https://www.youtube.com"},
                {"Wikipedia", "https://wikipedia.org"}, {"GitHub", "https://github.com"}};
        int n = 0;
        for (String[] d : sites) h.append(dial(d[0], d[1], n++));
        if (!p) {
            for (String[] b : bms()) {
                if (n >= 12) break;
                h.append(dial(b[0].isEmpty() ? label(b[1]) : b[0], b[1], n++));
            }
        }
        h.append("</div><div id='rc'></div>");
        h.append("<script>(function(){var P=" + p + ";");
        h.append("function $(i){return document.getElementById(i)}");
        h.append("$('f').addEventListener('submit',function(e){var v=$('q').value.trim();if(window.Orbit){e.preventDefault();if(v)Orbit.search(v);}});");
        h.append("function mk(t,c,x){var e=document.createElement(t);if(c)e.className=c;if(x)e.textContent=x;return e}");
        h.append("function render(){var b=$('rc');b.innerHTML='';");
        h.append("if(P){var n=mk('p','n a');n.innerHTML='Приватная вкладка<br>Запросы не сохраняются, куки стираются при закрытии.';b.appendChild(n);return}");
        h.append("var a=[];try{a=JSON.parse(Orbit.recents())}catch(e){}");
        h.append("if(!a.length){b.appendChild(mk('p','n a','Здесь появятся твои последние запросы.'));return}");
        h.append("var s=mk('div','s');s.appendChild(mk('span','','Недавние запросы'));var c=mk('a','','очистить');c.href='#';");
        h.append("c.onclick=function(e){e.preventDefault();Orbit.clear();render()};s.appendChild(c);b.appendChild(s);");
        h.append("a.forEach(function(q,i){var r=mk('div','r a');r.style.animationDelay=(80+i*30)+'ms';");
        h.append("var t=mk('a','t',q);t.href='#';t.onclick=function(e){e.preventDefault();Orbit.search(q)};");
        h.append("var x=mk('a','x','×');x.href='#';x.onclick=function(e){e.preventDefault();Orbit.del(i);render()};");
        h.append("r.appendChild(t);r.appendChild(x);b.appendChild(r)})}");
        h.append("render();window.addEventListener('pageshow',render)})();</script>");
        h.append("</body></html>");
        return h.toString();
    }

    
    Ico navSearch, navHome;

    View navCenter() {
        FrameLayout f = new FrameLayout(this);
        navSearch = icoBtn("search", v -> focusBar());
        navHome = icoBtn("home", v -> {
            hideFind();
            bar.clearFocus();
            hideKb();
            start(cur);
        });
        navHome.setVisibility(View.GONE);
        f.addView(navSearch, new FrameLayout.LayoutParams(-1, -1));
        f.addView(navHome, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    
    String mobUa, deskUa;

    void uaInit() {
        if (mobUa != null) return;
        String d = WebSettings.getDefaultUserAgent(this);
        mobUa = d.replace("; wv", "").replaceAll(" Version/\\d+\\.\\d+", "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Chrome/[\\d.]+").matcher(d);
        String cv = m.find() ? m.group() : "Chrome/120.0.0.0";
        deskUa = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " + cv + " Safari/537.36";
    }

    void boostRefresh() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            android.view.Display dsp = getWindowManager().getDefaultDisplay();
            android.view.Display.Mode cm = dsp.getMode();
            android.view.Display.Mode best = cm;
            for (android.view.Display.Mode m : dsp.getSupportedModes()) {
                if (m.getPhysicalWidth() == cm.getPhysicalWidth() && m.getPhysicalHeight() == cm.getPhysicalHeight()
                        && m.getRefreshRate() > best.getRefreshRate()) best = m;
            }
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredDisplayModeId = best.getModeId();
            getWindow().setAttributes(lp);
        } catch (Exception e) { }
    }

    
    ArrayList<String[]> bhList;

    void cascade(final ViewGroup g, int max) {
        for (int i = 0; i < g.getChildCount() && i < max; i++) {
            View c = g.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dp(16));
            c.animate().alpha(1f).translationY(0).setStartDelay(60L + 30L * i).setDuration(260)
                    .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
    }

    void bhLoad() {
        if (bhList != null) return;
        bhList = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("bh", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                bhList.add(new String[]{o.optString("t"), o.getString("u"), String.valueOf(o.optLong("d"))});
            }
        } catch (Exception ex) { }
    }

    void bhSave() {
        try {
            JSONArray a = new JSONArray();
            for (String[] x : bhList) {
                JSONObject o = new JSONObject();
                o.put("t", x[0]);
                o.put("u", x[1]);
                o.put("d", Long.parseLong(x[2]));
                a.put(o);
            }
            sp.edit().putString("bh", a.toString()).apply();
        } catch (Exception ex) { }
    }

    void bhClear() {
        bhLoad();
        bhList.clear();
        bhSave();
    }

    void bhAdd(Tab t, String u, String title) {
        if (t == null || t.priv || u == null) return;
        if (!(u.startsWith("http://") || u.startsWith("https://")) || u.contains("orbit.start")) return;
        bhLoad();
        String ti = title == null ? "" : title;
        String now = String.valueOf(System.currentTimeMillis());
        if (!bhList.isEmpty() && bhList.get(0)[1].equals(u)) {
            bhList.get(0)[2] = now;
            if (!ti.isEmpty()) bhList.get(0)[0] = ti;
        } else {
            bhList.add(0, new String[]{ti, u, now});
            while (bhList.size() > 300) bhList.remove(bhList.size() - 1);
        }
        bhSave();
    }

    String dayLabel(long t) {
        if (android.text.format.DateUtils.isToday(t)) return "Сегодня";
        if (android.text.format.DateUtils.isToday(t + 86400000L)) return "Вчера";
        return new java.text.SimpleDateFormat("d MMMM yyyy", new java.util.Locale("ru")).format(new java.util.Date(t));
    }

    void historyDialog() {
        bhLoad();
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog d = sheet(box);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        final LinearLayout lst = new LinearLayout(this);
        lst.setOrientation(LinearLayout.VERTICAL);
        final EditText q = new EditText(this);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(8), 0, dp(4), dp(10));
        TextView ti = new TextView(this);
        ti.setText("История");
        ti.setTextColor(Color.WHITE);
        ti.setTextSize(20);
        head.addView(ti, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView clr = new TextView(this);
        clr.setText("Очистить");
        clr.setTextColor(ACC);
        clr.setTextSize(15);
        clr.setPadding(dp(12), dp(8), dp(12), dp(8));
        clr.setOnClickListener(v -> {
            bhClear();
            bhFill(lst, q.getText().toString(), d);
            toast("История очищена");
        });
        head.addView(clr);
        box.addView(head);
        q.setSingleLine(true);
        q.setHint("Поиск по истории");
        q.setHintTextColor(0xFF8A8FA3);
        q.setTextColor(Color.WHITE);
        q.setTextSize(15);
        q.setBackground(pill(cur != null && cur.priv ? PFIELD : FIELD, 22));
        q.setPadding(dp(16), dp(10), dp(16), dp(10));
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int b, int c) { }
            public void onTextChanged(CharSequence x, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable x) { bhFill(lst, x.toString(), d); }
        });
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(-1, -2);
        ql.bottomMargin = dp(8);
        box.addView(q, ql);
        box.addView(lst);
        bhFill(lst, "", d);
        d.show();
    }

    void bhFill(LinearLayout lst, String query, android.app.Dialog d) {
        lst.removeAllViews();
        String ql = query.trim().toLowerCase();
        int shown = 0;
        String last = null;
        for (String[] e : new ArrayList<>(bhList)) {
            if (!ql.isEmpty() && !e[0].toLowerCase().contains(ql) && !e[1].toLowerCase().contains(ql)) continue;
            if (shown >= 120) break;
            long tm = 0;
            try { tm = Long.parseLong(e[2]); } catch (Exception ex) { }
            String lb = dayLabel(tm);
            if (!lb.equals(last)) {
                TextView h = gray(lb);
                h.setTextSize(13);
                h.setPadding(dp(10), dp(14), 0, dp(4));
                lst.addView(h);
                last = lb;
            }
            lst.addView(bhRow(e, tm, d));
            shown++;
        }
        if (shown == 0) {
            TextView em = gray(bhList.isEmpty() ? "История пока пуста" : "Ничего не найдено");
            em.setGravity(Gravity.CENTER);
            em.setPadding(0, dp(30), 0, dp(30));
            lst.addView(em);
        }
    }

    View bhRow(final String[] e, long tm, final android.app.Dialog d) {
        final LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(8), dp(9), dp(4), dp(9));
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        r.setBackgroundResource(tv.resourceId);
        String host = label(e[1]);
        if (host.isEmpty()) host = e[1];
        String title = e[0].isEmpty() ? host : e[0];
        TextView ic = new TextView(this);
        ic.setText(host.isEmpty() ? "?" : host.substring(0, 1).toUpperCase());
        ic.setGravity(Gravity.CENTER);
        ic.setTextColor(Color.WHITE);
        ic.setTextSize(15);
        ic.setTypeface(null, android.graphics.Typeface.BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Color.HSVToColor(new float[]{Math.abs(host.hashCode() % 360), 0.5f, 0.55f}));
        ic.setBackground(g);
        r.addView(ic, new LinearLayout.LayoutParams(dp(38), dp(38)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = new TextView(this);
        t1.setText(title);
        t1.setTextColor(Color.WHITE);
        t1.setTextSize(15);
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(t1);
        TextView t2 = gray(host + "  ·  " + new java.text.SimpleDateFormat("HH:mm", new java.util.Locale("ru")).format(new java.util.Date(tm)));
        t2.setTextSize(12);
        t2.setSingleLine(true);
        t2.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(t2);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = dp(12);
        tl.rightMargin = dp(6);
        r.addView(tx, tl);
        Ico x = mini("close", 0xFF8A8FA3, 40);
        x.fill = 0.45f;
        x.setOnClickListener(v -> {
            bhList.remove(e);
            bhSave();
            r.animate().alpha(0f).translationX(dp(40)).setDuration(170).withEndAction(() -> {
                ViewGroup pg = (ViewGroup) r.getParent();
                if (pg != null) pg.removeView(r);
            }).start();
        });
        r.addView(x, new LinearLayout.LayoutParams(-2, -2));
        r.setOnClickListener(v -> { d.dismiss(); cur.web.loadUrl(e[1]); });
        return r;
    }

    boolean longPress(final Tab t) {
        WebView.HitTestResult h = t.web.getHitTestResult();
        if (h == null) return false;
        int ty = h.getType();
        String ex = h.getExtra();
        if (ex == null || !(ex.startsWith("http://") || ex.startsWith("https://"))) return false;
        boolean link = ty == WebView.HitTestResult.SRC_ANCHOR_TYPE || ty == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE;
        boolean img = ty == WebView.HitTestResult.IMAGE_TYPE;
        if (!link && !img) return false;
        t.web.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        linkSheet(ex, t, img);
        return true;
    }

    void linkSheet(final String url, final Tab t, final boolean img) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final android.app.Dialog dlg = sheet(box);
        TextView hd = gray(url);
        hd.setSingleLine(true);
        hd.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        hd.setPadding(dp(10), 0, dp(10), dp(10));
        box.addView(hd);
        if (!img) {
            box.addView(mrow("plus", "Открыть в новой вкладке", null, v -> {
                dlg.dismiss();
                Tab n = createTab(t.priv);
                select(n);
                n.web.loadUrl(url);
            }));
            if (!t.priv) {
                box.addView(mrow("private", "Открыть в приватной вкладке", null, v -> {
                    dlg.dismiss();
                    Tab n = createTab(true);
                    select(n);
                    n.web.loadUrl(url);
                }));
            }
        }
        box.addView(mrow("copy", "Копировать ссылку", null, v -> {
            dlg.dismiss();
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("url", url));
            toast("Скопировано");
        }));
        box.addView(mrow("share", "Поделиться", null, v -> {
            dlg.dismiss();
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, url);
            startActivity(Intent.createChooser(i, "Поделиться"));
        }));
        box.addView(mrow("download", img ? "Скачать изображение" : "Скачать по ссылке", null, v -> {
            dlg.dismiss();
            askDownload(url, t.web.getSettings().getUserAgentString(), null, null, -1, t.priv, null);
        }));
        dlg.show();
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
        for (Tab tt : tabs) applyTab(tt);
        updTop();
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

    void menuOld() {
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
        hideKb();
    }

    @Override
    public void onBackPressed() {
        if (full) toggleFull();
        else if (findBar.getVisibility() == View.VISIBLE) hideFind();
        else if (dlShown) hideDownloads();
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
