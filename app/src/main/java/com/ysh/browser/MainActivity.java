package com.ysh.browser;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

public class MainActivity extends Activity {

    private FrameLayout webViewContainer;
    private EditText urlEditText;
    private Button tabButton;
    private android.widget.ProgressBar progressBar;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences("browser_prefs", MODE_PRIVATE);

        webViewContainer = findViewById(R.id.webViewContainer);
        urlEditText = findViewById(R.id.urlEditText);
        Button goButton = findViewById(R.id.goButton);
        Button menuButton = findViewById(R.id.menuButton);
        tabButton = findViewById(R.id.tabButton);
        progressBar = findViewById(R.id.progressBar);

        applyCookieMode();

        // 恢复已有标签
        if (TabManager.tabs.isEmpty()) {
            // 没有标签：加载空白页
            String loadUrl = getIntent().getStringExtra("load_url");
            if (loadUrl == null || loadUrl.isEmpty() || loadUrl.equals("about:blank")) {
                createNewTabWithHome();
            } else {
                createNewTab(loadUrl, true);
            }
        } else {
            for (TabManager.Tab t : TabManager.tabs) {
                if (t.webView.getParent() != null) {
                    ((android.view.ViewGroup) t.webView.getParent()).removeView(t.webView);
                }
                webViewContainer.addView(t.webView);
                t.webView.setVisibility(View.GONE);
            }
            if (TabManager.currentIndex >= TabManager.tabs.size()) {
                TabManager.currentIndex = TabManager.tabs.size() - 1;
            }
            if (TabManager.currentIndex < 0) TabManager.currentIndex = 0;
            switchToTab(TabManager.currentIndex);
        }

        goButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadUrlOrSearch();
                hideKeyboard();
            }
        });

        urlEditText.setOnEditorActionListener(new android.widget.TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(android.widget.TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO) {
                    loadUrlOrSearch();
                    hideKeyboard();
                    return true;
                }
                return false;
            }
        });

        menuButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu();
            }
        });

        tabButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (TabManager.currentIndex >= 0) updateThumbnail(TabManager.currentIndex);
                Intent intent = new Intent(MainActivity.this, TabsActivity.class);
                startActivityForResult(intent, 1001);
            }
        });
    }

    private void createNewTab(String url, boolean switchTo) {
        final WebView wv = new WebView(this);
        wv.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);

        wv.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (progressBar == null) return;
                if (TabManager.currentIndex >= 0 && TabManager.currentIndex < TabManager.tabs.size()
                        && TabManager.tabs.get(TabManager.currentIndex).webView == view) {
                    progressBar.setVisibility(newProgress < 100 ? View.VISIBLE : View.GONE);
                    progressBar.setProgress(newProgress);
                }
            }
        });
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String u) {
                try {
                    if (u != null && u.startsWith("ysh://edit-home")) {
                        showAddHomeShortcutDialog();
                        return true;
                    }
                    if (u != null && u.startsWith("ysh://edit-shortcut/")) {
                        String idxStr = u.substring("ysh://edit-shortcut/".length());
                        try { showEditHomeShortcutDialog(Integer.parseInt(idxStr)); } catch (Exception ignored) {}
                        return true;
                    }
                    if (u.startsWith("http://") || u.startsWith("https://")) {
                        view.loadUrl(u);
                        return true;
                    }
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                    startActivity(intent);
                } catch (Exception e) {}
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String u, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, u, favicon);
                if (progressBar != null && TabManager.currentIndex >= 0 && TabManager.currentIndex < TabManager.tabs.size()
                        && TabManager.tabs.get(TabManager.currentIndex).webView == view) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(5);
                }
            }

            @Override
            public void onPageFinished(WebView view, String u) {
                super.onPageFinished(view, u);
                try {
                    if (u != null && !u.contains("ysh.browser") && !u.equals("about:blank")) {
                        saveHistory(view.getTitle(), u);
                    }
                    // 更新 TabManager 里的 url/title
                    for (int i = 0; i < TabManager.tabs.size(); i++) {
                        if (TabManager.tabs.get(i).webView == view) {
                            TabManager.tabs.get(i).url = u;
                            TabManager.tabs.get(i).title = view.getTitle();
                            break;
                        }
                    }
                    if (TabManager.currentIndex < TabManager.tabs.size()
                            && TabManager.tabs.get(TabManager.currentIndex).webView == view) {
                        if (u == null || u.equals("about:blank")) {
                            urlEditText.setText("");
                        } else {
                            urlEditText.setText(u);
                        }
                    }
                    updateTabButton();
                } catch (Exception e) {}
            }
        });

        wv.loadUrl(url);
        webViewContainer.addView(wv);
        wv.setVisibility(View.GONE);

        TabManager.Tab tab = new TabManager.Tab(wv, url, "新标签");
        TabManager.tabs.add(tab);

        if (switchTo) {
            switchToTab(TabManager.tabs.size() - 1);
        }
        updateTabButton();
    }


    private void createNewTabWithHome() {
        final WebView wv = new WebView(this);
        wv.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);

        wv.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (progressBar == null) return;
                if (TabManager.currentIndex >= 0 && TabManager.currentIndex < TabManager.tabs.size()
                        && TabManager.tabs.get(TabManager.currentIndex).webView == view) {
                    progressBar.setVisibility(newProgress < 100 ? View.VISIBLE : View.GONE);
                    progressBar.setProgress(newProgress);
                }
            }
        });
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String u) {
                try {
                    if (u != null && u.startsWith("ysh://edit-home")) {
                        showAddHomeShortcutDialog();
                        return true;
                    }
                    if (u != null && u.startsWith("ysh://edit-shortcut/")) {
                        String idxStr = u.substring("ysh://edit-shortcut/".length());
                        try { showEditHomeShortcutDialog(Integer.parseInt(idxStr)); } catch (Exception ignored) {}
                        return true;
                    }
                    if (u.startsWith("http://") || u.startsWith("https://")) {
                        view.loadUrl(u);
                        return true;
                    }
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                    startActivity(intent);
                } catch (Exception e) {}
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String u, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, u, favicon);
                if (progressBar != null && TabManager.currentIndex >= 0 && TabManager.currentIndex < TabManager.tabs.size()
                        && TabManager.tabs.get(TabManager.currentIndex).webView == view) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(5);
                }
            }

            @Override
            public void onPageFinished(WebView view, String u) {
                super.onPageFinished(view, u);
                try {
                    if (u != null && !u.contains("ysh.browser") && !u.equals("about:blank")) {
                        saveHistory(view.getTitle(), u);
                    }
                    for (int i = 0; i < TabManager.tabs.size(); i++) {
                        if (TabManager.tabs.get(i).webView == view) {
                            TabManager.tabs.get(i).url = u;
                            TabManager.tabs.get(i).title = view.getTitle();
                            break;
                        }
                    }
                    if (TabManager.currentIndex < TabManager.tabs.size()
                            && TabManager.tabs.get(TabManager.currentIndex).webView == view) {
                        if (u == null || u.equals("about:blank") || u.contains("ysh.browser")) {
                            urlEditText.setText("");
                        } else {
                            urlEditText.setText(u);
                        }
                    }
                    updateTabButton();
                } catch (Exception e) {}
            }
        });

        wv.addJavascriptInterface(new HomeJsBridge(), "YshHome");
        wv.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                String u = wv.getUrl();
                return (u == null || u.equals("about:blank"));
            }
        });
        wv.loadDataWithBaseURL("about:blank", getHomeHtml(), "text/html", "UTF-8", null);

        webViewContainer.addView(wv);
        wv.setVisibility(View.GONE);

        TabManager.Tab tab = new TabManager.Tab(wv, "", "新标签");
        TabManager.tabs.add(tab);
        switchToTab(TabManager.tabs.size() - 1);
        updateTabButton();
    }

    private String getHomeHtml() {
        StringBuilder cards = new StringBuilder();
        try {
            java.util.List<HomeShortcutStore.Item> shortcuts = HomeShortcutStore.get(this);
            int count = Math.min(shortcuts.size(), 20);
            for (int i = 0; i < count; i++) {
                HomeShortcutStore.Item item = shortcuts.get(i);
                String title = item.title != null && !item.title.isEmpty() ? item.title : item.url;
                String host = "";
                try {
                    java.net.URL u2 = new java.net.URL(item.url);
                    host = u2.getHost();
                } catch (Exception e) {}
                String favicon = "https://favicon.im/" + host;
                cards.append("<a class='card' data-index='").append(i).append("' href='").append(escapeHtml(item.url)).append("'>");
                cards.append("<img class='favicon' src='").append(favicon).append("'/>");
                cards.append("<span class='name'>").append(escapeHtml(title)).append("</span>");
                cards.append("</a>");
            }
        } catch (Exception e) {
            cards.append(homeCard("https://www.bilibili.com", "哔哩哔哩", 0));
            cards.append(homeCard("https://github.com", "GitHub", 1));
        }

        return "<!DOCTYPE html>"
            + "<html><head>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>"
            + "* { box-sizing: border-box; margin: 0; padding: 0; -webkit-user-select:none; user-select:none; }"
            + "body {"
            + "  font-family: 'Roboto','Noto Sans',sans-serif;"
            + "  background: #141218;"
            + "  color: #E6E1E5; min-height: 100vh;"
            + "  display: flex; flex-direction: column; align-items: center;"
            + "  padding: 52px 20px 24px; overflow-x:hidden; position:relative;"
            + "}"
            + ".bg{position:fixed;inset:0;z-index:0;pointer-events:none;overflow:hidden;}"
            + ".blob{position:absolute;border-radius:999px;filter:blur(10px);opacity:.55;animation:float 8s ease-in-out infinite;}"
            + ".b1{width:220px;height:220px;left:-40px;top:40px;background:radial-gradient(circle at 30% 30%,#7C5CFF,#4F378B);}"
            + ".b2{width:180px;height:180px;right:-30px;top:120px;background:radial-gradient(circle at 30% 30%,#A8C8FF,#3B5A9A);animation-delay:-2s;}"
            + ".b3{width:160px;height:160px;left:35%;bottom:90px;background:radial-gradient(circle at 30% 30%,#E8DEF8,#6750A4);animation-delay:-4s;opacity:.35;}"
            + "@keyframes float{0%,100%{transform:translateY(0) scale(1)}50%{transform:translateY(-14px) scale(1.04)}}"
            + ".content{position:relative;z-index:1;width:100%;display:flex;flex-direction:column;align-items:center;}"
            + ".logo {"
            + "  width: 88px; height: 88px; border-radius: 30px;"
            + "  background: linear-gradient(145deg,#D0BCFF 0%,#7E6BB3 45%,#A8C8FF 100%);"
            + "  display: flex; align-items: center; justify-content: center;"
            + "  font-size: 42px; font-weight: 600; color: #1C1132;"
            + "  box-shadow: 0 10px 30px rgba(208,188,255,0.35), 0 2px 6px rgba(0,0,0,0.3);"
            + "  margin-bottom: 20px; animation:pop .5s cubic-bezier(.2,1.2,.4,1) both;"
            + "}"
            + "@keyframes pop{from{transform:scale(.8);opacity:0}to{transform:scale(1);opacity:1}}"
            + "h1 { font-size: 36px; font-weight: 500; color:#F5EFF7; margin-bottom: 8px; letter-spacing:0.2px; }"
            + ".subtitle { color: #CAC4D0; font-size: 14px; margin-bottom: 8px; }"
            + ".hint { color: #A69DB2; font-size: 12px; margin-bottom: 26px; padding:8px 14px; background:rgba(79,55,139,.28); border:1px solid rgba(208,188,255,.2); border-radius:999px; }"
            + ".shortcuts { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; width: 100%; max-width: 480px; }"
            + ".card {"
            + "  background: linear-gradient(180deg, rgba(54,52,59,.96), rgba(43,41,48,.96)); border-radius: 24px;"
            + "  padding: 14px 8px; text-decoration: none; color: #E6E1E5;"
            + "  transition: transform 0.15s, background 0.15s, box-shadow .15s; border: 1px solid rgba(208,188,255,0.12);"
            + "  display: flex; flex-direction: column; align-items: center; gap: 8px;"
            + "  min-height: 92px; -webkit-tap-highlight-color: transparent; position:relative;"
            + "  box-shadow: 0 2px 10px rgba(0,0,0,.18);"
            + "}"
            + ".card.dragging { opacity:0.35; transform: scale(0.94); }"
            + ".card.over { border-color:#D0BCFF; background: linear-gradient(180deg,#4A4458,#3E384B); box-shadow:0 0 0 2px rgba(208,188,255,.25); }"
            + ".card:active { transform:scale(.96); background:#3A3642; }"
            + ".favicon { width: 34px; height: 34px; border-radius: 12px; object-fit: contain; pointer-events:none; background:#49454F; padding:4px; box-shadow:0 1px 4px rgba(0,0,0,.2); }"
            + ".name { font-size: 12px; text-align: center; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 100%; padding: 0 2px; pointer-events:none; color:#E6E1E5; }"
            + ".add-card { border:1px dashed rgba(208,188,255,.55); color:#D0BCFF; justify-content:center; font-size:26px; background:rgba(79,55,139,.18); }"
            + ".add-card span { font-size:12px; margin-top:4px; color:#D0BCFF; }"
            + ".footer { margin-top: auto; padding-top: 40px; font-size: 12px; color: #938F99; }"
            + "</style></head><body>"
            + "<div class='bg'><div class='blob b1'></div><div class='blob b2'></div><div class='blob b3'></div></div>"
            + "<div class='content'>"
            + "<div class='logo'>Y</div>"
            + "<h1>YSH 浏览器</h1>"
            + "<p class='subtitle'>极致轻量 · Material 风格</p>"
            + "<p class='hint'>长按编辑，按住拖动可排序</p>"
            + "<div class='shortcuts' id='grid'>" + cards.toString()
            + "<a class='card add-card' id='addCard' href='javascript:void(0)'>+<span>添加</span></a>"
            + "</div>"
            + "<p class='footer'>© YSH Browser</p>"
            + "</div>"
            + "<script>"
            + "(function(){"
            + "var grid=document.getElementById('grid');"
            + "var add=document.getElementById('addCard');"
            + "var pressTimer=null, dragging=false, pressMoved=false, startX=0,startY=0, dragEl=null, longPressed=false, suppressClick=false;"
            + "function cards(){return Array.prototype.slice.call(grid.querySelectorAll('.card[data-index]'));}"
            + "function clearTimer(){ if(pressTimer){clearTimeout(pressTimer);pressTimer=null;} }"
            + "function onPressStart(el,e){ longPressed=false; pressMoved=false; dragging=false; suppressClick=false; dragEl=el; var t=e.touches?e.touches[0]:e; startX=t.clientX; startY=t.clientY;"
            + "  clearTimer();"
            + "  pressTimer=setTimeout(function(){ if(pressMoved||dragging) return; longPressed=true; suppressClick=true; var idx=parseInt(dragEl.getAttribute('data-index'),10); if(window.YshHome){window.YshHome.edit(idx);} },500);"
            + "}"
            + "function onPressMove(e){ if(!dragEl) return; var t=e.touches?e.touches[0]:e; var dx=Math.abs(t.clientX-startX), dy=Math.abs(t.clientY-startY);"
            + "  if(dx>8||dy>8){ pressMoved=true; if(!dragging){ clearTimer(); dragging=true; suppressClick=true; dragEl.classList.add('dragging'); } }"
            + "  if(dragging){ e.preventDefault(); var el=document.elementFromPoint(t.clientX,t.clientY); var card=el?el.closest('.card[data-index]'):null; cards().forEach(function(c){c.classList.remove('over');}); if(card && card!==dragEl){ card.classList.add('over'); var rect=card.getBoundingClientRect(); var after=(t.clientY-rect.top) > rect.height/2; if(after){ grid.insertBefore(dragEl, card.nextSibling); } else { grid.insertBefore(dragEl, card); } } }"
            + "}"
            + "function finishDrag(){ if(dragging && dragEl){ dragEl.classList.remove('dragging'); cards().forEach(function(c){c.classList.remove('over');}); var order=cards().map(function(c){return parseInt(c.getAttribute('data-index'),10);}); if(window.YshHome){window.YshHome.saveOrder(JSON.stringify(order));} } clearTimer(); dragging=false; dragEl=null; longPressed=false; pressMoved=false; setTimeout(function(){suppressClick=false;},300); }"
            + "cards().forEach(function(el){"
            + "  el.addEventListener('touchstart',function(e){ onPressStart(el,e); },{passive:true});"
            + "  el.addEventListener('touchmove',onPressMove,{passive:false});"
            + "  el.addEventListener('touchend',function(e){ if(dragging){ e.preventDefault(); finishDrag(); } else { clearTimer(); if(longPressed){ e.preventDefault(); } setTimeout(function(){suppressClick=false;},300); } },{passive:false});"
            + "  el.addEventListener('touchcancel',function(){ clearTimer(); if(dragEl) dragEl.classList.remove('dragging'); cards().forEach(function(c){c.classList.remove('over');}); dragging=false; dragEl=null; longPressed=false; pressMoved=false; },{passive:true});"
            + "  el.addEventListener('click',function(e){ if(suppressClick||longPressed||dragging){ e.preventDefault(); e.stopPropagation(); } },true);"
            + "  el.addEventListener('contextmenu',function(e){ e.preventDefault(); });"
            + "});"
            + "if(add){ add.addEventListener('click',function(e){ e.preventDefault(); if(window.YshHome){window.YshHome.addShortcut();} }); }"
            + "})();"
            + "</script>"
            + "</body></html>";
    }

    private String homeCard(String url, String title, int index) {
        String host = "";
        try {
            host = new java.net.URL(url).getHost();
        } catch (Exception e) {}
        String favicon = "https://favicon.im/" + host;
        return "<a class='card' data-index='" + index + "' href='" + escapeHtml(url) + "'>"
             + "<img class='favicon' src='" + favicon + "'/>"
             + "<span class='name'>" + escapeHtml(title) + "</span>"
             + "</a>";
    }

    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private void showEditHomeShortcutsDialog() {
        showAddHomeShortcutDialog();
    }

    private android.widget.EditText makeM3Input(String hint, String value) {
        android.widget.EditText et = new android.widget.EditText(this);
        et.setHint(hint);
        et.setText(value == null ? "" : value);
        et.setTextColor(0xFFE6E1E5);
        et.setHintTextColor(0xFF938F99);
        et.setBackgroundResource(R.drawable.input_bg_m3);
        int p = dp(14);
        et.setPadding(p, p, p, p);
        et.setTextSize(15f);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        et.setLayoutParams(lp);
        return et;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void styleM3Dialog(android.app.AlertDialog dialog) {
        try {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_bg_m3);
            }
            int accent = 0xFFD0BCFF;
            int danger = 0xFFF2B8B5;
            if (dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE) != null)
                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setTextColor(accent);
            if (dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE) != null)
                dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).setTextColor(0xFFCAC4D0);
            if (dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL) != null)
                dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setTextColor(danger);
        } catch (Exception ignored) {}
    }

    private void showAddHomeShortcutDialog() {
        try {
            android.widget.LinearLayout box = new android.widget.LinearLayout(this);
            box.setOrientation(android.widget.LinearLayout.VERTICAL);
            int pad = dp(20);
            box.setPadding(pad, dp(12), pad, dp(4));

            android.widget.TextView sub = new android.widget.TextView(this);
            sub.setText("添加到主页的快捷入口");
            sub.setTextColor(0xFFCAC4D0);
            sub.setTextSize(13f);
            box.addView(sub);

            final android.widget.EditText titleInput = makeM3Input("名称", "");
            final android.widget.EditText urlInput = makeM3Input("网址 (https://...)", "");
            box.addView(titleInput);
            box.addView(urlInput);

            android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
            b.setTitle("添加快捷方式");
            b.setView(box);
            b.setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface dialog, int which) {
                    String title = titleInput.getText().toString().trim();
                    String url = urlInput.getText().toString().trim();
                    if (url.isEmpty()) return;
                    if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
                    if (title.isEmpty()) title = url;
                    java.util.List<HomeShortcutStore.Item> list = HomeShortcutStore.get(MainActivity.this);
                    list.add(new HomeShortcutStore.Item(title, url));
                    HomeShortcutStore.save(MainActivity.this, list);
                    reloadHomeIfVisible();
                }
            });
            b.setNegativeButton("取消", null);
            final android.app.AlertDialog dialog = b.create();
            dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
                @Override public void onShow(android.content.DialogInterface d) { styleM3Dialog(dialog); }
            });
            dialog.show();
        } catch (Exception e) {}
    }

    private void showEditHomeShortcutDialog(final int index) {
        try {
            final java.util.List<HomeShortcutStore.Item> list = HomeShortcutStore.get(this);
            if (index < 0 || index >= list.size()) return;
            final HomeShortcutStore.Item current = list.get(index);

            android.widget.LinearLayout box = new android.widget.LinearLayout(this);
            box.setOrientation(android.widget.LinearLayout.VERTICAL);
            int pad = dp(20);
            box.setPadding(pad, dp(12), pad, dp(4));

            android.widget.TextView sub = new android.widget.TextView(this);
            sub.setText("长按主页图标也可拖动排序");
            sub.setTextColor(0xFFCAC4D0);
            sub.setTextSize(13f);
            box.addView(sub);

            final android.widget.EditText titleInput = makeM3Input("名称", current.title);
            final android.widget.EditText urlInput = makeM3Input("网址 (https://...)", current.url);
            box.addView(titleInput);
            box.addView(urlInput);

            android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
            b.setTitle("编辑快捷方式");
            b.setView(box);
            b.setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface dialog, int which) {
                    String title = titleInput.getText().toString().trim();
                    String url = urlInput.getText().toString().trim();
                    if (url.isEmpty()) return;
                    if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
                    if (title.isEmpty()) title = url;
                    java.util.List<HomeShortcutStore.Item> l = HomeShortcutStore.get(MainActivity.this);
                    if (index >= 0 && index < l.size()) {
                        l.get(index).title = title;
                        l.get(index).url = url;
                        HomeShortcutStore.save(MainActivity.this, l);
                        reloadHomeIfVisible();
                    }
                }
            });
            b.setNeutralButton("删除", new android.content.DialogInterface.OnClickListener() {
                @Override public void onClick(android.content.DialogInterface dialog, int which) {
                    java.util.List<HomeShortcutStore.Item> l = HomeShortcutStore.get(MainActivity.this);
                    if (index >= 0 && index < l.size()) {
                        l.remove(index);
                        HomeShortcutStore.save(MainActivity.this, l);
                        reloadHomeIfVisible();
                    }
                }
            });
            b.setNegativeButton("取消", null);
            final android.app.AlertDialog dialog = b.create();
            dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
                @Override public void onShow(android.content.DialogInterface d) { styleM3Dialog(dialog); }
            });
            dialog.show();
        } catch (Exception e) {}
    }

    private void reloadHomeIfVisible() {
        try {
            WebView wv = getCurrentWebView();
            if (wv == null) return;
            String u = wv.getUrl();
            if (u == null || u.equals("about:blank")) {
                wv.loadDataWithBaseURL("about:blank", getHomeHtml(), "text/html", "UTF-8", null);
            }
        } catch (Exception e) {}
    }

    private class HomeJsBridge {
        @android.webkit.JavascriptInterface
        public void edit(final int index) {
            runOnUiThread(new Runnable() {
                @Override public void run() { showEditHomeShortcutDialog(index); }
            });
        }

        @android.webkit.JavascriptInterface
        public void addShortcut() {
            runOnUiThread(new Runnable() {
                @Override public void run() { showAddHomeShortcutDialog(); }
            });
        }

        @android.webkit.JavascriptInterface
        public void saveOrder(final String json) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    try {
                        org.json.JSONArray arr = new org.json.JSONArray(json);
                        java.util.List<HomeShortcutStore.Item> old = HomeShortcutStore.get(MainActivity.this);
                        java.util.List<HomeShortcutStore.Item> reordered = new java.util.ArrayList<>();
                        boolean[] used = new boolean[old.size()];
                        for (int i = 0; i < arr.length(); i++) {
                            int idx = arr.getInt(i);
                            if (idx >= 0 && idx < old.size() && !used[idx]) {
                                reordered.add(old.get(idx));
                                used[idx] = true;
                            }
                        }
                        for (int i = 0; i < old.size(); i++) {
                            if (!used[i]) reordered.add(old.get(i));
                        }
                        if (!reordered.isEmpty()) {
                            HomeShortcutStore.save(MainActivity.this, reordered);
                            reloadHomeIfVisible();
                        }
                    } catch (Exception e) {}
                }
            });
        }
    }


    private android.graphics.Bitmap captureThumbnail(android.webkit.WebView wv) {
        try {
            if (wv == null) return null;
            int w = wv.getWidth();
            int h = wv.getHeight();
            if (w <= 0 || h <= 0) return null;
            int thumbW = 240;
            int thumbH = (int) ((float) h / w * thumbW);
            if (thumbH <= 0) thumbH = 160;
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(thumbW, thumbH, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(bmp);
            canvas.drawColor(0xFF141218);
            float scale = (float) thumbW / w;
            canvas.scale(scale, scale);
            wv.draw(canvas);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private void updateThumbnail(int index) {
        try {
            if (index < 0 || index >= TabManager.tabs.size()) return;
            TabManager.Tab tab = TabManager.tabs.get(index);
            tab.thumbnail = captureThumbnail(tab.webView);
        } catch (Exception e) {}
    }

    private void switchToTab(int index) {
        if (index < 0 || index >= TabManager.tabs.size()) return;

        // 保存当前标签的缩略图
        if (TabManager.currentIndex >= 0 && TabManager.currentIndex < TabManager.tabs.size()) {
            updateThumbnail(TabManager.currentIndex);
        }

        for (int i = 0; i < TabManager.tabs.size(); i++) {
            TabManager.tabs.get(i).webView.setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        TabManager.currentIndex = index;

        WebView cur = TabManager.tabs.get(index).webView;
        cur.setAlpha(0f);
        cur.animate().alpha(1f).setDuration(180).start();
        String u = cur.getUrl();
        if (u == null || u.equals("about:blank")) {
            urlEditText.setText("");
        } else {
            urlEditText.setText(u);
        }
        updateTabButton();
    }

    private void closeTabAt(int index) {
        if (index < 0 || index >= TabManager.tabs.size()) return;

        TabManager.Tab tab = TabManager.tabs.get(index);
        webViewContainer.removeView(tab.webView);
        tab.webView.destroy();
        TabManager.tabs.remove(index);

        if (TabManager.tabs.isEmpty()) {
            // 0 个标签：允许
            TabManager.currentIndex = -1;
            urlEditText.setText("");
            // 可以显示一个空状态
        } else {
            if (TabManager.currentIndex >= TabManager.tabs.size()) {
                TabManager.currentIndex = TabManager.tabs.size() - 1;
            }
            if (TabManager.currentIndex < 0) TabManager.currentIndex = 0;
            switchToTab(TabManager.currentIndex);
        }
        updateTabButton();
    }

    private void updateTabButton() {
        try {
            tabButton.setText(String.valueOf(TabManager.tabs.size()));
            tabButton.animate().cancel();
            tabButton.setScaleX(1.12f);
            tabButton.setScaleY(1.12f);
            tabButton.animate().scaleX(1f).scaleY(1f).setDuration(180).start();
        } catch (Exception e) {}
    }

    private void applyCookieMode() {
        try {
            CookieManager cm = CookieManager.getInstance();
            boolean incognito = prefs.getBoolean("incognito", false);
            boolean cookie = prefs.getBoolean("cookie_enabled", true);
            cm.setAcceptCookie(!incognito && cookie);
        } catch (Exception e) {}
    }

    private void saveHistory(String title, String url) {
        try {
            boolean incognito = prefs.getBoolean("incognito", false);
            boolean historyOn = prefs.getBoolean("history_enabled", true);
            if (incognito || !historyOn) return;
            if (url == null || url.equals("about:blank")) return;

            HistoryHelper helper = new HistoryHelper(this);
            if (title == null || title.isEmpty()) title = url;
            helper.addHistory(title, url);
            helper.close();
        } catch (Exception e) {}
    }

    private WebView getCurrentWebView() {
        if (TabManager.currentIndex < 0 || TabManager.currentIndex >= TabManager.tabs.size()) return null;
        return TabManager.tabs.get(TabManager.currentIndex).webView;
    }

    private void loadUrlOrSearch() {
        WebView wv = getCurrentWebView();
        String input = urlEditText.getText().toString().trim();
        if (input.isEmpty()) return;

        boolean isUrl = (input.contains(".") && !input.contains(" ")) || input.startsWith("http");
        String finalUrl;
        if (isUrl) {
            if (!input.startsWith("http")) input = "https://" + input;
            finalUrl = input;
        } else {
            String engine = prefs.getString("search_engine", "https://www.google.com/search?q=");
            try {
                finalUrl = engine + URLEncoder.encode(input, "UTF-8");
            } catch (UnsupportedEncodingException e) {
                finalUrl = engine + input;
            }
        }

        if (wv != null) {
            wv.loadUrl(finalUrl);
        } else {
            // 没有标签：新建一个
            createNewTab(finalUrl, true);
        }
    }

    private void showMenu() {
        final android.app.Dialog dialog = new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_menu);

        final android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            android.view.WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = android.view.WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(lp);
            window.setGravity(android.view.Gravity.BOTTOM);
            try { window.setWindowAnimations(R.style.MenuDialogAnimation); } catch (Exception e) {}
            
        }

        final boolean incognito = prefs.getBoolean("incognito", false);

        // 绑定卡片：每个卡片是一个 LinearLayout，里面包含 icon + label
        View cardBookmark = dialog.findViewById(R.id.card_bookmark);
        View cardAddBookmark = dialog.findViewById(R.id.card_add_bookmark);
        View cardHistory = dialog.findViewById(R.id.card_history);
        View cardAbout = dialog.findViewById(R.id.card_about);
        View cardSettings = dialog.findViewById(R.id.card_settings);
        View cardShare = dialog.findViewById(R.id.card_share);
        View cardIncognito = dialog.findViewById(R.id.card_incognito);
        View cardShortcut = dialog.findViewById(R.id.card_shortcut);
        View menuExit = dialog.findViewById(R.id.menu_exit);

        // 设置图标和文字（因为 include 复用同一个布局，运行时动态设）
        setupCard(dialog, R.id.card_bookmark, R.drawable.ic_bookmark, "书签");
        setupCard(dialog, R.id.card_add_bookmark, R.drawable.ic_add_bookmark, "添加书签");
        setupCard(dialog, R.id.card_history, R.drawable.ic_history, "历史");
        setupCard(dialog, R.id.card_about, R.drawable.ic_info, "关于");
        setupCard(dialog, R.id.card_settings, R.drawable.ic_settings, "设置");
        setupCard(dialog, R.id.card_share, R.drawable.ic_share, "分享网页");
        setupCard(dialog, R.id.card_incognito, R.drawable.ic_incognito, incognito ? "关闭无痕" : "无痕模式");
        setupCard(dialog, R.id.card_shortcut, R.drawable.ic_add_home, "添加桌面");

        // 点击事件
        if (cardBookmark != null) cardBookmark.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    startActivity(new Intent(MainActivity.this, BookmarkActivity.class));
                }}, 400);
            }
        });
        if (cardAddBookmark != null) cardAddBookmark.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    addBookmark();
                }}, 400);
            }
        });
        if (cardHistory != null) cardHistory.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    startActivity(new Intent(MainActivity.this, HistoryActivity.class));
                }}, 400);
            }
        });
        if (cardAbout != null) cardAbout.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    startActivity(new Intent(MainActivity.this, AboutActivity.class));
                }}, 400);
            }
        });
        if (cardSettings != null) cardSettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                }}, 400);
            }
        });
        if (cardShare != null) cardShare.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    sharePage();
                }}, 400);
            }
        });
        if (cardIncognito != null) cardIncognito.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    toggleIncognito();
                }}, 400);
            }
        });
        if (cardShortcut != null) cardShortcut.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    addShortcut();
                }}, 400);
            }
        });
        if (menuExit != null) menuExit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.postDelayed(new Runnable() { @Override public void run() {
                    dialog.dismiss();
                    finish();
                }}, 400);
            }
        });

        dialog.show();
        try {
            View root = ((android.view.ViewGroup) dialog.findViewById(android.R.id.content)).getChildAt(0);
            if (root != null) {
                root.setTranslationY(180f);
                root.setAlpha(0.9f);
                root.animate().translationY(0f).alpha(1f).setDuration(240).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            }
            int[] ids = new int[]{R.id.card_bookmark,R.id.card_add_bookmark,R.id.card_history,R.id.card_about,R.id.card_share,R.id.card_incognito,R.id.card_shortcut,R.id.card_settings};
            int delay = 40;
            for (int i = 0; i < ids.length; i++) {
                final View c = dialog.findViewById(ids[i]);
                if (c == null) continue;
                c.setAlpha(0f);
                c.setTranslationY(30f);
                c.animate().alpha(1f).translationY(0f).setStartDelay(delay * i).setDuration(220).start();
            }
        } catch (Exception ignored) {}
    }

    private void setupCard(android.app.Dialog dialog, int rootId, int iconRes, String label) {
        try {
            View card = dialog.findViewById(rootId);
            if (card == null) return;
            android.widget.ImageView icon = card.findViewById(R.id.menuIcon);
            android.widget.TextView text = card.findViewById(R.id.menuLabel);
            if (icon != null) icon.setImageResource(iconRes);
            if (text != null) text.setText(label);
        } catch (Exception e) {}
    }

    private void addBookmark() {
        WebView wv = getCurrentWebView();
        if (wv == null) {
            Toast.makeText(this, "没有活动标签", Toast.LENGTH_SHORT).show();
            return;
        }
        String url = wv.getUrl();
        String title = wv.getTitle();
        if (url == null || url.equals("about:blank")) {
            Toast.makeText(this, "当前页面无法添加书签", Toast.LENGTH_SHORT).show();
            return;
        }
        if (title == null || title.isEmpty()) title = url;
        try {
            BookmarkHelper h = new BookmarkHelper(this);
            h.addBookmark(title, url);
            h.close();
            Toast.makeText(this, "已添加书签", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "添加失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void sharePage() {
        WebView wv = getCurrentWebView();
        String url = wv == null ? "" : wv.getUrl();
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, url);
        startActivity(Intent.createChooser(intent, "分享网页"));
    }

    private void addShortcut() {
        WebView wv = getCurrentWebView();
        if (wv == null) return;
        String url = wv.getUrl();
        String title = wv.getTitle();
        if (url == null || url.isEmpty() || url.equals("about:blank")) {
            Toast.makeText(this, "当前页面无法创建快捷方式", Toast.LENGTH_SHORT).show();
            return;
        }
        if (title == null || title.isEmpty()) title = url;
        try {
            Intent shortcutIntent = new Intent(this, MainActivity.class);
            shortcutIntent.setAction(Intent.ACTION_MAIN);
            shortcutIntent.putExtra("load_url", url);

            Intent addIntent = new Intent();
            addIntent.putExtra(Intent.EXTRA_SHORTCUT_INTENT, shortcutIntent);
            addIntent.putExtra(Intent.EXTRA_SHORTCUT_NAME, title);
            addIntent.putExtra(Intent.EXTRA_SHORTCUT_ICON_RESOURCE,
                    Intent.ShortcutIconResource.fromContext(this, R.drawable.ic_launcher));
            addIntent.setAction("com.android.launcher.action.INSTALL_SHORTCUT");
            sendBroadcast(addIntent);
            Toast.makeText(this, "已创建快捷方式", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "创建失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void toggleIncognito() {
        boolean cur = prefs.getBoolean("incognito", false);
        prefs.edit().putBoolean("incognito", !cur).apply();
        applyCookieMode();
        Toast.makeText(this, !cur ? "无痕模式已开启" : "无痕模式已关闭", Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(urlEditText.getWindowToken(), 0);
        } catch (Exception e) {}
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            String action = data.getStringExtra("action");
            int index = data.getIntExtra("index", -1);
            if ("switch".equals(action)) {
                switchToTab(index);
            } else if ("close".equals(action)) {
                closeTabAt(index);
            } else if ("new".equals(action)) {
                createNewTabWithHome();
            } else if ("closeAll".equals(action)) {
                for (int i = TabManager.tabs.size() - 1; i >= 0; i--) {
                    TabManager.Tab t = TabManager.tabs.get(i);
                    webViewContainer.removeView(t.webView);
                    t.webView.destroy();
                    TabManager.tabs.remove(i);
                }
                TabManager.currentIndex = -1;
                urlEditText.setText("");
                updateTabButton();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateTabButton();
        try {
            WebView wv = getCurrentWebView();
            if (wv != null) {
                String u = wv.getUrl();
                if (u == null || u.equals("about:blank")) {
                    urlEditText.setText("");
                    wv.loadDataWithBaseURL("about:blank", getHomeHtml(), "text/html", "UTF-8", null);
                } else {
                    urlEditText.setText(u);
                }
            }
        } catch (Exception e) {}
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String loadUrl = intent.getStringExtra("load_url");
        if (loadUrl != null && !loadUrl.isEmpty()) {
            WebView wv = getCurrentWebView();
            if (wv != null) wv.loadUrl(loadUrl);
            else createNewTab(loadUrl, true);
        }
    }

    @Override
    public void onBackPressed() {
        WebView wv = getCurrentWebView();
        if (wv != null && wv.canGoBack()) {
            wv.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public void onPointerCaptureChanged(boolean hasCapture) {
    }
}
