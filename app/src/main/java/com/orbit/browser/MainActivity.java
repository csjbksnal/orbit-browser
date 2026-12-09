package com.orbit.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

public class MainActivity extends Activity {
    WebView web;
    EditText bar;
    Button bPriv;
    boolean priv = false;
    SharedPreferences sp;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        sp = getSharedPreferences("s", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0f1117"));

        bar = new EditText(this);
        bar.setSingleLine(true);
        bar.setHint("Поиск или адрес");
        bar.setTextColor(Color.WHITE);
        bar.setHintTextColor(Color.GRAY);
        bar.setBackgroundColor(Color.parseColor("#1a1d27"));
        bar.setPadding(30, 30, 30, 30);
        bar.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        bar.setOnEditorActionListener((v, a, e) -> {
            go(bar.getText().toString());
            return true;
        });
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String sc = r.getUrl().getScheme();
                return !("http".equals(sc) || "https".equals(sc));
            }

            @Override
            public void onPageStarted(WebView v, String u, Bitmap f) {
                bar.setText(u);
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1f));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button back = new Button(this);
        back.setText("◀");
        back.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); });
        Button fwd = new Button(this);
        fwd.setText("▶");
        fwd.setOnClickListener(v -> { if (web.canGoForward()) web.goForward(); });
        bPriv = new Button(this);
        bPriv.setOnClickListener(v -> togglePriv());
        Button ck = new Button(this);
        ck.setText("Куки");
        ck.setOnClickListener(v -> cookieDialog());
        row.addView(back, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(fwd, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(bPriv, new LinearLayout.LayoutParams(0, -2, 1.4f));
        row.addView(ck, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(row, new LinearLayout.LayoutParams(-1, -2));

        setContentView(root);
        applyMode();
        web.loadUrl("https://duckduckgo.com");
    }

    void applyMode() {
        boolean blockAll = sp.getBoolean("all", false);
        boolean blockThird = sp.getBoolean("third", true);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(!blockAll);
        cm.setAcceptThirdPartyCookies(web, !blockThird);
        web.getSettings().setCacheMode(priv ? WebSettings.LOAD_NO_CACHE : WebSettings.LOAD_DEFAULT);
        bar.setImeOptions(EditorInfo.IME_ACTION_GO | (priv ? 0x1000000 : 0));
        if (priv) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        bPriv.setText(priv ? "Приват: ВКЛ" : "Приват");
    }

    void wipe() {
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        WebStorage.getInstance().deleteAllData();
        web.clearCache(true);
        web.clearHistory();
        web.clearFormData();
    }

    void togglePriv() {
        wipe();
        priv = !priv;
        applyMode();
        bar.setText("");
        web.loadUrl("https://duckduckgo.com");
        Toast.makeText(this, priv ? "Приватный режим включён" : "Приватный режим выключен, данные стёрты",
                Toast.LENGTH_SHORT).show();
    }

    void cookieDialog() {
        final boolean[] c = {sp.getBoolean("all", false), sp.getBoolean("third", true)};
        new AlertDialog.Builder(this)
                .setTitle("Куки")
                .setMultiChoiceItems(new String[]{"Блокировать все куки", "Блокировать сторонние куки"},
                        c, (d, i, on) -> c[i] = on)
                .setPositiveButton("Сохранить", (d, i) -> {
                    sp.edit().putBoolean("all", c[0]).putBoolean("third", c[1]).apply();
                    applyMode();
                })
                .setNeutralButton("Очистить всё", (d, i) -> {
                    wipe();
                    Toast.makeText(this, "Очищено", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    void go(String t) {
        t = t.trim();
        if (t.isEmpty()) return;
        String u;
        if (t.startsWith("https://")) u = t;
        else if (t.startsWith("http://")) u = "https://" + t.substring(7);
        else if (!t.contains(" ") && t.contains(".")) u = "https://" + t;
        else u = "https://duckduckgo.com/?q=" + Uri.encode(t);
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
