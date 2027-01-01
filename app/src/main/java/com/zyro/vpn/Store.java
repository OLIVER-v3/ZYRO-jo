package com.zyro.vpn;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Saved profiles and settings. */
public final class Store {
    private Store() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("zyro", Context.MODE_PRIVATE);
    }

    public static List<Profile> profiles(Context c) {
        List<Profile> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("profiles", "[]"));
            for (int i = 0; i < a.length(); i++) list.add(Profile.fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        return list;
    }

    public static void save(Context c, List<Profile> list) {
        JSONArray a = new JSONArray();
        try {
            for (Profile p : list) a.put(p.toJson());
        } catch (Exception e) {
            return;
        }
        prefs(c).edit().putString("profiles", a.toString()).apply();
    }

    public static Profile selected(Context c) {
        String id = prefs(c).getString("selected", "");
        List<Profile> list = profiles(c);
        for (Profile p : list) if (p.id.equals(id)) return p;
        return list.isEmpty() ? null : list.get(0);
    }

    public static void select(Context c, String id) {
        prefs(c).edit().putString("selected", id).apply();
    }

    public static boolean smart(Context c) {
        return prefs(c).getBoolean("smart", false);
    }

    public static void setSmart(Context c, boolean on) {
        prefs(c).edit().putBoolean("smart", on).apply();
    }

    public static String language(Context c) {
        return prefs(c).getString("lang", "km");
    }

    public static void setLanguage(Context c, String lang) {
        prefs(c).edit().putString("lang", lang).apply();
    }

    /** Wraps a context so that resources use the chosen language. */
    public static Context localized(Context base) {
        Locale locale = new Locale(language(base));
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }
}
