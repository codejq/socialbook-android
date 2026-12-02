package com.piisoft.socialbook;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** A social network (or a site the user added) that opens inside the app. */
public final class Site {
    public final String name;
    public final String url;
    public final int color;
    public final String badge;     // short label drawn in the coloured circle
    public final boolean desktop;  // load the desktop version (WhatsApp Web, Messenger)
    public final boolean custom;

    Site(String name, String url, String color, String badge, boolean desktop, boolean custom) {
        this.name = name;
        this.url = url;
        this.color = Color.parseColor(color);
        this.badge = badge;
        this.desktop = desktop;
        this.custom = custom;
    }

    /** Built-in networks. WhatsApp and Messenger need the desktop site. */
    static List<Site> defaults() {
        List<Site> l = new ArrayList<>();
        l.add(new Site("Facebook", "https://m.facebook.com/", "#1877F2", "f", false, false));
        l.add(new Site("Messenger", "https://www.facebook.com/messages/", "#0866FF", "m", true, false));
        l.add(new Site("WhatsApp", "https://web.whatsapp.com/", "#25D366", "W", true, false));
        l.add(new Site("Instagram", "https://www.instagram.com/", "#E1306C", "IG", false, false));
        l.add(new Site("X", "https://x.com/", "#111111", "X", false, false));
        l.add(new Site("TikTok", "https://www.tiktok.com/", "#FE2C55", "Tk", false, false));
        l.add(new Site("YouTube", "https://m.youtube.com/", "#FF0033", "▶", false, false));
        l.add(new Site("Snapchat", "https://www.snapchat.com/web", "#F7C600", "S", true, false));
        l.add(new Site("Telegram", "https://web.telegram.org/a/", "#26A5E4", "T", false, false));
        l.add(new Site("LinkedIn", "https://www.linkedin.com/", "#0A66C2", "in", false, false));
        l.add(new Site("Threads", "https://www.threads.net/", "#000000", "@", false, false));
        l.add(new Site("Reddit", "https://www.reddit.com/", "#FF4500", "r", false, false));
        l.add(new Site("Pinterest", "https://www.pinterest.com/", "#E60023", "P", false, false));
        l.add(new Site("Discord", "https://discord.com/app", "#5865F2", "D", true, false));
        l.add(new Site("Tumblr", "https://www.tumblr.com/", "#36465D", "t", false, false));
        l.add(new Site("VK", "https://m.vk.com/", "#0077FF", "VK", false, false));
        l.add(new Site("Quora", "https://www.quora.com/", "#B92B27", "Q", false, false));
        l.add(new Site("Twitch", "https://m.twitch.tv/", "#6441A5", "Tw", false, false));
        return l;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sites", Context.MODE_PRIVATE);
    }

    static List<Site> all(Context c) {
        List<Site> l = defaults();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("custom", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String n = o.getString("name");
                l.add(new Site(n, o.getString("url"), "#0F5E57",
                        n.substring(0, Math.min(2, n.length())).toUpperCase(), false, true));
            }
        } catch (Exception ignored) { }
        return l;
    }

    static void addCustom(Context c, String name, String url) {
        try {
            JSONArray a = new JSONArray(prefs(c).getString("custom", "[]"));
            a.put(new JSONObject().put("name", name).put("url", url));
            prefs(c).edit().putString("custom", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    static void removeCustom(Context c, String url) {
        try {
            JSONArray a = new JSONArray(prefs(c).getString("custom", "[]"));
            JSONArray out = new JSONArray();
            for (int i = 0; i < a.length(); i++) {
                if (!a.getJSONObject(i).getString("url").equals(url)) out.put(a.get(i));
            }
            prefs(c).edit().putString("custom", out.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** The user can switch any site to its desktop version; remembered per site. */
    static boolean desktopFor(Context c, Site s) {
        return prefs(c).getBoolean("desktop:" + s.url, s.desktop);
    }

    static void setDesktop(Context c, String url, boolean on) {
        prefs(c).edit().putBoolean("desktop:" + url, on).apply();
    }
}
