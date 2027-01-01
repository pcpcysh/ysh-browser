package com.ysh.browser;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class HomeShortcutStore {
    public static class Item {
        public String title;
        public String url;
        public Item(String title, String url) {
            this.title = title;
            this.url = url;
        }
    }

    private static final String PREF = "home_shortcuts";
    private static final String KEY = "items";

    public static List<Item> get(Context ctx) {
        List<Item> list = new ArrayList<>();
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            String raw = sp.getString(KEY, null);
            if (raw == null) return defaults();
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String title = o.optString("title", "");
                String url = o.optString("url", "");
                if (url != null && !url.isEmpty()) {
                    if (url.contains("baidu.com")) continue;
                    if (title == null || title.isEmpty()) title = url;
                    list.add(new Item(title, url));
                }
            }
            if (list.isEmpty()) return defaults();
        } catch (Exception e) {
            return defaults();
        }
        return list;
    }

    public static void save(Context ctx, List<Item> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : list) {
                JSONObject o = new JSONObject();
                o.put("title", it.title == null ? "" : it.title);
                o.put("url", it.url == null ? "" : it.url);
                arr.put(o);
            }
            SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            sp.edit().putString(KEY, arr.toString()).apply();
        } catch (Exception e) {
        }
    }

    public static List<Item> defaults() {
        List<Item> list = new ArrayList<>();
        list.add(new Item("哔哩哔哩", "https://www.bilibili.com"));
        list.add(new Item("知乎", "https://www.zhihu.com"));
        list.add(new Item("GitHub", "https://github.com"));
        return list;
    }
}
