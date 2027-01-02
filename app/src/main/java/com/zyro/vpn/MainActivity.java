package com.zyro.vpn;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.TrafficStats;
import android.net.Uri;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int REQ_VPN = 1, REQ_NOTIFY = 2, REQ_SCAN = 3;
    private static final Map<String, Long> delays = Core.delays;
    private static final ExecutorService pool = Executors.newFixedThreadPool(3);

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Profile> profiles = new ArrayList<>();
    private final BaseAdapter adapter = new ProfileAdapter();
    private long lastRx, lastTx, lastTime;
    private String downSpeed = "0.0", upSpeed = "0.0";
    private int tab;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refreshHome();
            ui.postDelayed(this, 300);
        }
    };

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) VpnOptions.bind(this);   // the hotspot may have been turned on meanwhile
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Store.localized(base));
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // Draw the background behind the status bar as well.
        getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        setContentView(R.layout.activity_main);
        android.webkit.WebView logo = findViewById(R.id.logo_anim);
        logo.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        logo.setVerticalScrollBarEnabled(false);
        logo.setHorizontalScrollBarEnabled(false);
        logo.setOnTouchListener((v, e) -> true);
        logo.loadUrl("file:///android_asset/logo.html");

        findViewById(R.id.nav_home).setOnClickListener(v -> showTab(0));
        findViewById(R.id.nav_configs).setOnClickListener(v -> showTab(1));
        findViewById(R.id.nav_settings).setOnClickListener(v -> showTab(2));
        VpnOptions.bind(this);
        findViewById(R.id.opt_bg).setOnClickListener(v -> BackgroundPicker.show(this));

        findViewById(R.id.power).setOnClickListener(v -> toggle());
        findViewById(R.id.status).setOnClickListener(v -> {
            Profile p = Store.selected(this);
            if (p == null) toast(getString(R.string.no_config));
            else ping(p);
        });

        findViewById(R.id.server_row).setOnClickListener(v -> showTab(1));
        findViewById(R.id.community).setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/zyro_vpn1")));
            } catch (ActivityNotFoundException e) {
                toast("t.me/zyro_vpn1");
            }
        });
        Switch smart = findViewById(R.id.smart);
        smart.setChecked(Store.smart(this));
        smart.setOnCheckedChangeListener((button, on) -> Store.setSmart(this, on));
        findViewById(R.id.smart_info).setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage(R.string.smart_info)
                .setPositiveButton(android.R.string.ok, null)
                .show());

        ListView list = findViewById(R.id.list);
        list.setEmptyView(findViewById(R.id.empty));
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> choose(profiles.get(position)));

        findViewById(R.id.import_clipboard).setOnClickListener(v -> importClipboard());
        findViewById(R.id.scan).setOnClickListener(v ->
                startActivityForResult(new Intent(this, ScanActivity.class), REQ_SCAN));
        findViewById(R.id.add).setOnClickListener(v -> startActivity(new Intent(this, EditActivity.class)));
        findViewById(R.id.ping_all).setOnClickListener(v -> {
            for (Profile p : profiles) ping(p);
        });

        findViewById(R.id.lang_km).setOnClickListener(v -> setLanguage("km"));
        findViewById(R.id.lang_en).setOnClickListener(v -> setLanguage("en"));
        boolean km = "km".equals(Store.language(this));
        findViewById(R.id.lang_km).setSelected(km);
        findViewById(R.id.lang_en).setSelected(!km);
        ((TextView) findViewById(R.id.about)).setText("ZYRO VPN " + BuildConfig.VERSION_NAME + "\nXray: " + Core.version(this));

        showTab(saved == null ? 0 : saved.getInt("tab"));
        if (saved == null) openLink(getIntent());

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openLink(intent);
    }

    /** A zyro:// link from another app is imported only after the user agrees. */
    private void openLink(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getData() == null) return;
        String link = intent.getData().toString();
        Profile p = LinkParser.parse(link);
        if (p == null) {
            toast(getString(R.string.import_failed));
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.import_confirm, p.name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.import_action, (d, w) -> {
                    add(link);
                    showTab(1);
                })
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ((android.webkit.WebView) findViewById(R.id.logo_anim)).onResume();
        reload();
        lastTime = 0;
        ui.post(ticker);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(ticker);
        ((android.webkit.WebView) findViewById(R.id.logo_anim)).onPause();
        super.onPause();
    }

    private void showTab(int index) {
        tab = index;
        int[] pages = {R.id.page_home, R.id.page_configs, R.id.page_settings};
        int[] navs = {R.id.nav_home, R.id.nav_configs, R.id.nav_settings};
        for (int i = 0; i < 3; i++) {
            View page = findViewById(pages[i]);
            page.setVisibility(i == index ? View.VISIBLE : View.GONE);
            if (i == index) {
                page.setAlpha(0f);
                page.setTranslationY(12 * getResources().getDisplayMetrics().density);
                page.animate().alpha(1f).translationY(0f).setDuration(220)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
            ViewGroup nav = findViewById(navs[i]);
            for (int j = 0; j < nav.getChildCount(); j++) nav.getChildAt(j).setSelected(i == index);
        }
    }

    private void reload() {
        profiles.clear();
        profiles.addAll(Store.profiles(this));
        adapter.notifyDataSetChanged();
        refreshHome();
    }

    private void refreshHome() {
        int state = ZyroVpnService.state;
        Profile p = Store.selected(this);
        ((TextView) findViewById(R.id.server)).setText(p == null ? getString(R.string.no_config) : p.name);

        String text;
        if (state == ZyroVpnService.ON) text = getString(R.string.connected);
        else if (state == ZyroVpnService.CONNECTING) {
            text = getString(Store.smart(this) ? R.string.choosing : R.string.connecting);
        } else if (!ZyroVpnService.lastError.isEmpty()) text = ZyroVpnService.lastError;
        else text = getString(R.string.disconnected);
        Long delay = p == null ? null : delays.get(p.id);
        if (delay != null) text += "  ⚡ " + delayText(delay);
        ((TextView) findViewById(R.id.status)).setText(text);

        ((PowerButton) findViewById(R.id.power)).setState(state);

        // Xray's own traffic: this app is the only one outside the tunnel.
        boolean on = state == ZyroVpnService.ON;
        long now = SystemClock.elapsedRealtime();
        long rx = TrafficStats.getUidRxBytes(Process.myUid());
        long tx = TrafficStats.getUidTxBytes(Process.myUid());
        if (lastTime == 0 || now - lastTime >= 900) {
            double seconds = lastTime == 0 ? 0 : (now - lastTime) / 1000.0;
            boolean measure = on && seconds > 0;
            downSpeed = speed(measure ? rx - lastRx : 0, seconds);
            upSpeed = speed(measure ? tx - lastTx : 0, seconds);
            lastRx = rx;
            lastTx = tx;
            lastTime = now;
        }
        String down = on ? size(rx - ZyroVpnService.startRx) + "  ·  " + downSpeed + " KB/s" : "0 KB";
        String up = on ? size(tx - ZyroVpnService.startTx) + "  ·  " + upSpeed + " KB/s" : "0 KB";
        ((TextView) findViewById(R.id.down)).setText(down);
        ((TextView) findViewById(R.id.up)).setText(up);

        long s = on ? (now - ZyroVpnService.startTime) / 1000 : 0;
        ((TextView) findViewById(R.id.duration)).setText(
                on ? String.format(Locale.US, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : "-");
    }

    private static String speed(long bytes, double seconds) {
        double kb = seconds > 0 ? Math.max(0, bytes) / 1024.0 / seconds : 0;
        return String.format(Locale.US, "%.1f", kb);
    }

    private static String size(long bytes) {
        double kb = Math.max(0, bytes) / 1024.0;
        return kb < 1024 ? String.format(Locale.US, "%.0f KB", kb) : String.format(Locale.US, "%.1f MB", kb / 1024);
    }

    private String info(Profile p) {
        return p.locked ? getString(R.string.locked) : p.summary();
    }

    private String delayText(Long delay) {
        if (delay == null) return "";
        if (delay == -2) return getString(R.string.testing);
        if (delay < 0) return getString(R.string.failed);
        return delay + " ms";
    }

    private void ping(Profile p) {
        delays.put(p.id, -2L);
        adapter.notifyDataSetChanged();
        refreshHome();
        Context app = getApplicationContext();
        pool.execute(() -> {
            delays.put(p.id, Core.ping(app, p));
            ui.post(() -> {
                adapter.notifyDataSetChanged();
                refreshHome();
            });
        });
    }

    private void toggle() {
        if (ZyroVpnService.state != ZyroVpnService.OFF) {
            startService(new Intent(this, ZyroVpnService.class).setAction(ZyroVpnService.ACTION_STOP));
            return;
        }
        if (Store.selected(this) == null) {
            showTab(1);
            toast(getString(R.string.no_config));
            return;
        }
        Intent permission = VpnService.prepare(this);
        if (permission != null) startActivityForResult(permission, REQ_VPN);
        else startVpn(Store.smart(this));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == REQ_VPN && result == RESULT_OK) startVpn(Store.smart(this));
        if (request == REQ_SCAN && result == RESULT_OK && data != null) importText(data.getStringExtra("text"));
    }

    private void startVpn(boolean smart) {
        Intent intent = new Intent(this, ZyroVpnService.class).putExtra(ZyroVpnService.EXTRA_SMART, smart);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent);
        else startService(intent);
        ZyroVpnService.state = ZyroVpnService.CONNECTING;   // show the spinning ring at once
        ZyroVpnService.lastError = "";
        refreshHome();
    }

    private void choose(Profile p) {
        Store.select(this, p.id);
        adapter.notifyDataSetChanged();
        refreshHome();
        if (ZyroVpnService.state == ZyroVpnService.ON && !p.id.equals(ZyroVpnService.activeId)) startVpn(false);
    }

    private void importClipboard() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        ClipData clip = clipboard.getPrimaryClip();
        CharSequence value = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).coerceToText(this);
        importText(value == null ? "" : value.toString());
    }

    private void importText(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            toast(getString(R.string.clipboard_empty));
        } else if (text.startsWith("https://")) {
            toast(getString(R.string.downloading));
            pool.execute(() -> {
                String body = download(text);
                ui.post(() -> add(body));
            });
        } else {
            add(text);
        }
    }

    private static String download(String address) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(10000);
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) > 0 && out.size() < 2_000_000; ) out.write(buffer, 0, n);
                return out.toString("UTF-8");
            }
        } catch (Exception e) {
            return "";
        }
    }

    private void add(String text) {
        List<Profile> found = LinkParser.parseAll(text);
        if (found.isEmpty()) {
            toast(getString(R.string.import_failed));
            return;
        }
        List<Profile> all = Store.profiles(this);
        all.addAll(found);
        Store.save(this, all);
        if (all.size() == found.size()) Store.select(this, found.get(0).id);
        reload();
        for (Profile p : found) ping(p);   // show the delay right after import
        String message = getString(R.string.imported, found.size());
        if (text.contains("allowInsecure=1")) message += "\n" + getString(R.string.insecure_warning);
        toast(message);
    }

    private void delete(Profile p) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete_confirm, p.name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    if (p.id.equals(ZyroVpnService.activeId)) toggle();
                    List<Profile> all = Store.profiles(this);
                    all.removeIf(x -> x.id.equals(p.id));
                    Store.save(this, all);
                    reload();
                })
                .show();
    }

    private void setLanguage(String lang) {
        if (lang.equals(Store.language(this))) return;
        Store.setLanguage(this, lang);
        recreate();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private class ProfileAdapter extends BaseAdapter {
        @Override public int getCount() { return profiles.size(); }
        @Override public Object getItem(int position) { return profiles.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View view, ViewGroup parent) {
            if (view == null) {
                view = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_profile, parent, false);
            }
            Profile p = profiles.get(position);
            Profile selected = Store.selected(MainActivity.this);
            view.setActivated(selected != null && selected.id.equals(p.id));
            ((TextView) view.findViewById(R.id.item_name)).setText(p.name);
            ((TextView) view.findViewById(R.id.item_info)).setText(info(p));
            ((TextView) view.findViewById(R.id.item_ping)).setText(delayText(delays.get(p.id)));
            ImageView test = view.findViewById(R.id.item_test);
            test.setOnClickListener(v -> ping(p));
            View share = view.findViewById(R.id.item_share);
            View edit = view.findViewById(R.id.item_edit);
            share.setVisibility(p.locked ? View.GONE : View.VISIBLE);
            edit.setVisibility(p.locked ? View.GONE : View.VISIBLE);
            share.setOnClickListener(v -> startActivity(
                    new Intent(MainActivity.this, ShareActivity.class).putExtra("id", p.id)));
            edit.setOnClickListener(v -> startActivity(
                    new Intent(MainActivity.this, EditActivity.class).putExtra("id", p.id)));
            view.findViewById(R.id.item_delete).setOnClickListener(v -> delete(p));
            return view;
        }
    }
}
