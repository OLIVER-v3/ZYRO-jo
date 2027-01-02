package com.zyro.vpn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** VPN rows on the settings page: DNS, apps that skip the VPN, system VPN settings. */
final class VpnOptions {
    private static final String[] NAMES = {"Cloudflare", "Google", "AdGuard"};
    private static final String[][] SERVERS = {
            {"1.1.1.1", "1.0.0.1"}, {"8.8.8.8", "8.8.4.4"}, {"94.140.14.14", "94.140.15.15"}};

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("zyro", Context.MODE_PRIVATE);
    }

    static String[] dns(Context c) {
        return SERVERS[prefs(c).getInt("dns", 0)];
    }

    static Set<String> bypass(Context c) {
        return new HashSet<>(prefs(c).getStringSet("bypass", new HashSet<>()));
    }

    static void bind(Activity a) {
        TextView dns = a.findViewById(R.id.opt_dns), apps = a.findViewById(R.id.opt_apps),
                system = a.findViewById(R.id.opt_system);
        dns.setText("DNS: " + NAMES[prefs(a).getInt("dns", 0)]);
        apps.setText(a.getString(R.string.bypass_apps) + " (" + bypass(a).size() + ")");
        system.setText(R.string.system_vpn);
        dns.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle("DNS")
                .setSingleChoiceItems(NAMES, prefs(a).getInt("dns", 0), (d, i) -> {
                    prefs(a).edit().putInt("dns", i).apply();
                    d.dismiss();
                    saved(a);
                }).show());
        apps.setOnClickListener(v -> chooseApps(a));
        system.setOnClickListener(v -> {
            try {
                a.startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
            } catch (android.content.ActivityNotFoundException e) {
                a.startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
    }

    private static void saved(Activity a) {
        bind(a);
        Toast.makeText(a, R.string.reconnect_to_apply, Toast.LENGTH_SHORT).show();
    }

    private static void chooseApps(Activity a) {
        PackageManager pm = a.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<String, String> sorted = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);   // label|package -> package
        for (ResolveInfo r : pm.queryIntentActivities(launcher, 0)) {
            String pkg = r.activityInfo.packageName;
            if (!pkg.equals(a.getPackageName())) sorted.put(r.loadLabel(pm) + "|" + pkg, pkg);
        }
        List<String> packages = new ArrayList<>(sorted.values());
        List<String> labels = new ArrayList<>();
        for (String key : sorted.keySet()) labels.add(key.substring(0, key.lastIndexOf('|')));
        Set<String> chosen = bypass(a);
        boolean[] checked = new boolean[packages.size()];
        for (int i = 0; i < checked.length; i++) checked[i] = chosen.contains(packages.get(i));
        new AlertDialog.Builder(a).setTitle(R.string.bypass_apps)
                .setMultiChoiceItems(labels.toArray(new String[0]), checked, (d, i, on) -> {
                    if (on) chosen.add(packages.get(i));
                    else chosen.remove(packages.get(i));
                })
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    prefs(a).edit().putStringSet("bypass", chosen).apply();
                    saved(a);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
