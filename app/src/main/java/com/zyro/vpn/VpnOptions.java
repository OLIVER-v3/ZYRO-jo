package com.zyro.vpn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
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
    private static final int PORT = 8080;
    private static final String[] NAMES = {"Cloudflare", "Google", "AdGuard", "Custom"};
    private static final String[][] SERVERS = {
            {"1.1.1.1", "1.0.0.1"}, {"8.8.8.8", "8.8.4.4"}, {"94.140.14.14", "94.140.15.15"}};

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("zyro", Context.MODE_PRIVATE);
    }

    static String[] dns(Context c) {
        int i = prefs(c).getInt("dns", 0);
        if (i < SERVERS.length) return SERVERS[i];
        return new String[]{prefs(c).getString("dns1", "8.8.8.8"), prefs(c).getString("dns2", "8.8.4.4")};
    }

    /** Adds the LAN and hotspot choices to the Xray config. */
    static String apply(Context c, String config) throws JSONException {
        JSONObject root = new JSONObject(config);
        JSONObject routing = root.optJSONObject("routing");
        if (!prefs(c).getBoolean("lan", true) && routing != null && routing.optJSONArray("rules") != null) {
            JSONArray rules = routing.getJSONArray("rules");
            for (int i = rules.length() - 1; i >= 0; i--) {
                JSONObject r = rules.getJSONObject(i);
                if ("direct".equals(r.optString("outboundTag"))
                        && String.valueOf(r.optJSONArray("ip")).contains("192.168.")) rules.remove(i);
            }
        }
        if (prefs(c).getBoolean("share", false)) {
            // A password keeps strangers on the network from using the proxy.
            JSONObject account = new JSONObject().put("user", "zyro").put("pass", password(c));
            root.getJSONArray("inbounds").put(new JSONObject()
                    .put("tag", "share").put("listen", "0.0.0.0").put("port", PORT).put("protocol", "http")
                    .put("settings", new JSONObject().put("accounts", new JSONArray().put(account))));
        }
        return root.toString();
    }

    private static String password(Context c) {
        String p = prefs(c).getString("share_pass", null);
        if (p == null) {
            p = String.valueOf(10000000 + new java.security.SecureRandom().nextInt(90000000));
            prefs(c).edit().putString("share_pass", p).apply();
        }
        return p;
    }

    /** This phone's addresses on Wi-Fi or hotspot. */
    private static String addresses() {
        List<String> found = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.getName().matches("(lo|tun|rmnet|ccmni|dummy|v4-|clat|pdp|seth).*")) continue;
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) found.add(a.getHostAddress());
                }
            }
        } catch (java.net.SocketException ignored) {
            // shown as "-"
        }
        return found.isEmpty() ? "-" : String.join(", ", found);
    }

    private static void customDns(Activity a) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        String[] now = {prefs(a).getString("dns1", "8.8.8.8"), prefs(a).getString("dns2", "8.8.4.4")};
        EditText[] input = new EditText[2];
        for (int i = 0; i < 2; i++) {
            input[i] = new EditText(a);
            input[i].setSingleLine();
            input[i].setText(now[i]);
            box.addView(input[i]);
        }
        new AlertDialog.Builder(a).setTitle("Custom DNS").setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String one = input[0].getText().toString().trim(), two = input[1].getText().toString().trim();
                    String ip = "((25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1?\\d?\\d)";
                    if (!one.matches(ip) || !two.matches(ip)) {
                        Toast.makeText(a, R.string.invalid, Toast.LENGTH_LONG).show();
                        return;
                    }
                    prefs(a).edit().putInt("dns", SERVERS.length).putString("dns1", one).putString("dns2", two).apply();
                    saved(a);
                })
                .setNegativeButton(android.R.string.cancel, null).show();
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
                    d.dismiss();
                    if (i == SERVERS.length) {
                        customDns(a);
                        return;
                    }
                    prefs(a).edit().putInt("dns", i).apply();
                    saved(a);
                }).show());
        toggle(a, R.id.opt_lan, "lan", true, "Bypass LAN\n" + a.getString(R.string.lan_help));
        boolean share = prefs(a).getBoolean("share", false);
        toggle(a, R.id.opt_share, "share", false, a.getString(R.string.share_vpn)
                + (share ? "\nIP: " + addresses() + "\nPort: " + PORT + "\nUser: zyro · Pass: " + password(a) : ""));
        apps.setOnClickListener(v -> chooseApps(a));
        system.setOnClickListener(v -> {
            try {
                a.startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
            } catch (android.content.ActivityNotFoundException e) {
                a.startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
    }

    private static void toggle(Activity a, int id, String key, boolean initial, String text) {
        Switch s = a.findViewById(id);
        s.setText(text);
        s.setOnCheckedChangeListener(null);
        s.setChecked(prefs(a).getBoolean(key, initial));
        s.setOnCheckedChangeListener((view, on) -> {
            prefs(a).edit().putBoolean(key, on).apply();
            saved(a);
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
