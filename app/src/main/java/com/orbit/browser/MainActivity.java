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
    boolean swShown = false, swPriv = false;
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
        else cur.web.loadUrl(home());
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
        hdrN.setOnClickListener(v -> { swPriv = false; refreshSwitcher(); });
        hdrP = new TextView(this);
        hdrP.setTextSize(18);
        hdrP.setPadding(dp(14), dp(8), dp(14), dp(8));
        hdrP.setOnClickListener(v -> { swPriv = true; refreshSwitcher(); });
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
                return !("http".equals(sc) || "https".equals(sc));
            }
            @Override
            public void onPageStarted(WebView v, String u, Bitmap f) {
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
                pb.setProgress(p);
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
        t.web.loadUrl(home());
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
            if (n == null) { n = createTab(false); n.web.loadUrl(home()); }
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
        switcher.setVisibility(View.VISIBLE);
        refreshSwitcher();
    }

    void hideSwitcher() {
        swShown = false;
        switcher.setVisibility(View.GONE);
        updateSecure();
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
            grid.addView(card(t), lp);
            count++;
        }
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
        x.setOnClickListener(v -> { closeTab(t); refreshSwitcher(); });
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
            cur.web.loadUrl(home());
            return;
        }
        sp.edit().putBoolean("tor", on).apply();
        if (on) {
            ProxyConfig c = new ProxyConfig.Builder().addProxyRule("socks5://127.0.0.1:9050").build();
            ProxyController.getInstance().setProxyOverride(c, r -> r.run(), () -> cur.web.loadUrl(home()));
            Toast.makeText(this, "Tor включён. Запусти Orbot и нажми Start, иначе сайты не откроются.", Toast.LENGTH_LONG).show();
        } else {
            ProxyController.getInstance().clearProxyOverride(r -> r.run(), () -> cur.web.loadUrl(home()));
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
