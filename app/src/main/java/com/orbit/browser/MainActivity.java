package com.orbit.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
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
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewFeature;

public class MainActivity extends Activity {
    static final int BG = 0xFF0F1117, PANEL = 0xFF161923, FIELD = 0xFF222633, ACC = 0xFF6C8CFF;
    static final String[] ENG = {"DuckDuckGo", "Google", "Brave Search"};
    static final String[] SEARCH = {"https://duckduckgo.com/?q=", "https://www.google.com/search?q=", "https://search.brave.com/search?q="};
    static final String[] HOME = {"https://duckduckgo.com", "https://www.google.com", "https://search.brave.com"};

    WebView web;
    EditText bar;
    ProgressBar pb;
    boolean priv = false;
    String cur = "";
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

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        sp = getSharedPreferences("s", MODE_PRIVATE);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(PANEL);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout top = new LinearLayout(this);
        top.setPadding(dp(12), dp(10), dp(12), dp(8));
        bar = new EditText(this);
        bar.setSingleLine(true);
        bar.setHint("Поиск или адрес");
        bar.setTextColor(Color.WHITE);
        bar.setHintTextColor(0xFF8A8FA3);
        bar.setTextSize(16);
        bar.setBackground(pill(FIELD, 24));
        bar.setPadding(dp(18), dp(12), dp(18), dp(12));
        bar.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        bar.setSelectAllOnFocus(true);
        bar.setOnEditorActionListener((v, a, e) -> {
            go(bar.getText().toString());
            bar.clearFocus();
            return true;
        });
        bar.setOnFocusChangeListener((v, f) -> {
            if (f) { bar.setText(cur); bar.selectAll(); }
            else bar.setText(label(cur));
        });
        top.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setVisibility(View.GONE);
        pb.getProgressDrawable().setColorFilter(ACC, android.graphics.PorterDuff.Mode.SRC_IN);
        root.addView(pb, new LinearLayout.LayoutParams(-1, dp(3)));

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        web.setBackgroundColor(BG);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String sc = r.getUrl().getScheme();
                return !("http".equals(sc) || "https".equals(sc));
            }
            @Override
            public void onPageStarted(WebView v, String u, Bitmap f) {
                cur = u;
                if (!bar.hasFocus()) bar.setText(label(u));
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                pb.setProgress(p);
                pb.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout nav = new LinearLayout(this);
        nav.setBackgroundColor(PANEL);
        nav.addView(btn("‹", v -> { if (web.canGoBack()) web.goBack(); }), new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(btn("›", v -> { if (web.canGoForward()) web.goForward(); }), new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(btn("⟳", v -> web.reload()), new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(btn("⌂", v -> web.loadUrl(home())), new LinearLayout.LayoutParams(0, -1, 1f));
        nav.addView(btn("⋮", v -> menu()), new LinearLayout.LayoutParams(0, -1, 1f));
        root.addView(nav, new LinearLayout.LayoutParams(-1, dp(54)));

        setContentView(root);
        applyMode();
        if (sp.getBoolean("tor", false)) setTor(true);
        else web.loadUrl(home());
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
        cm.setAcceptThirdPartyCookies(web, !sp.getBoolean("third", true));
        web.getSettings().setCacheMode(priv ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_DEFAULT);
        bar.setImeOptions(EditorInfo.IME_ACTION_GO | (priv ? 0x1000000 : 0));
        if (priv) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        bar.setBackground(pill(priv ? 0xFF2B2440 : FIELD, 24));
    }

    void wipe() {
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        WebStorage.getInstance().deleteAllData();
        web.clearCache(true);
        web.clearHistory();
        web.clearFormData();
    }

    void setTor(boolean on) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            Toast.makeText(this, "Эта версия WebView не поддерживает прокси. Обнови Android System WebView.", Toast.LENGTH_LONG).show();
            sp.edit().putBoolean("tor", false).apply();
            web.loadUrl(home());
            return;
        }
        sp.edit().putBoolean("tor", on).apply();
        if (on) {
            ProxyConfig c = new ProxyConfig.Builder().addProxyRule("socks5://127.0.0.1:9050").build();
            ProxyController.getInstance().setProxyOverride(c, r -> r.run(), () -> web.loadUrl(home()));
            Toast.makeText(this, "Tor включён. Запусти Orbot и нажми Start, иначе сайты не откроются.", Toast.LENGTH_LONG).show();
        } else {
            ProxyController.getInstance().clearProxyOverride(r -> r.run(), () -> web.loadUrl(home()));
            Toast.makeText(this, "Tor выключен", Toast.LENGTH_SHORT).show();
        }
    }

    void menu() {
        boolean tor = sp.getBoolean("tor", false);
        String[] items = {
                "Приватный режим: " + (priv ? "вкл" : "выкл"),
                "Скрыть IP через Tor: " + (tor ? "вкл" : "выкл"),
                "Куки",
                "Поисковик: " + ENG[sp.getInt("eng", 0)],
                "Очистить все данные"};
        new AlertDialog.Builder(this).setItems(items, (d, i) -> {
            if (i == 0) {
                wipe();
                priv = !priv;
                applyMode();
                web.loadUrl(home());
                Toast.makeText(this, priv ? "Приватный режим включён" : "Приватный режим выключен, данные стёрты", Toast.LENGTH_SHORT).show();
            } else if (i == 1) {
                wipe();
                setTor(!tor);
            } else if (i == 2) cookieDialog();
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
        web.loadUrl(u);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (priv) wipe();
        super.onDestroy();
    }
}
