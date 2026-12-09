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
                "Очистить все данные"};
        new AlertDialog.Builder(this).setItems(items, (d, i) -> {
            if (i == 0) newTabAndShow(true);
            else if (i == 1) { wipe(); setTor(!tor); }
            else if (i == 2) cookieDialog();
            else if (i == 3) engineDialog();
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
        if (swShown) hideSwitcher();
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
