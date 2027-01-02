package com.zyro.vpn;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.TrafficStats;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.SystemClock;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import libv2ray.CoreCallbackHandler;
import libv2ray.CoreController;
import libv2ray.Libv2ray;

public class ZyroVpnService extends VpnService implements CoreCallbackHandler {
    static final String ACTION_STOP = "com.zyro.vpn.STOP";
    static final int OFF = 0, CONNECTING = 1, ON = 2;

    static volatile int state = OFF;
    static volatile String activeId = "";
    static volatile String lastError = "";
    static final String EXTRA_SMART = "smart";
    /** Set when the tunnel comes up: time and traffic counters of this session. */
    static volatile long startTime, startRx, startTx;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private ParcelFileDescriptor tun;
    private CoreController core;
    private ScheduledExecutorService watcher;
    private List<Profile> group;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Store.localized(base));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            worker.execute(() -> {
                shutdownTunnel();
                stopSelf();
            });
            return START_NOT_STICKY;
        }
        state = CONNECTING;
        lastError = "";
        startForeground(1, notification(getString(R.string.connecting)));
        boolean smart = intent != null ? intent.getBooleanExtra(EXTRA_SMART, Store.smart(this)) : Store.smart(this);
        worker.execute(() -> connect(smart));
        return START_NOT_STICKY;
    }

    private void connect(boolean smart) {
        shutdownTunnel();          // switching servers
        state = CONNECTING;
        Profile p = null;
        try {
            p = Store.selected(this);
            if (p == null) throw new IllegalStateException(getString(R.string.no_config));
            Core.init(this);
            group = null;
            if (smart) {
                List<Profile> ranked = SmartConnect.rank(this, Store.profiles(this));
                p = ranked.get(0);
                if (Core.delays.get(p.id) < 0) throw new IllegalStateException(getString(R.string.no_response));
                Store.select(this, p.id);
                List<Profile> members = SmartConnect.group(ranked);
                if (members.size() > 1 && members.get(0) == p) group = members;
            }
            String config = group == null ? XrayConfig.forVpn(p) : XrayConfig.forSmart(group, XrayConfig.PROBE_URL);

            Builder builder = new Builder()
                    .setSession("ZYRO VPN")
                    .setMtu(XrayConfig.MTU)
                    .addAddress("10.10.14.1", 30)
                    .addRoute("0.0.0.0", 0);
            for (String dns : VpnOptions.dns(this)) builder.addDnsServer(dns);
            // Xray runs in this app, so keeping the app outside the VPN prevents a routing loop.
            builder.addDisallowedApplication(getPackageName());
            for (String app : VpnOptions.bypass(this)) {
                try {
                    builder.addDisallowedApplication(app);
                } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
                    // the app was uninstalled
                }
            }
            tun = builder.establish();
            if (tun == null) throw new IllegalStateException("VPN permission missing");

            core = Libv2ray.newCoreController(this);
            core.startLoop(VpnOptions.apply(this, config), tun.getFd());
            if (!core.getIsRunning()) throw new IllegalStateException("Xray did not start");

            activeId = p.id;
            startTime = SystemClock.elapsedRealtime();
            startRx = TrafficStats.getUidRxBytes(Process.myUid());
            startTx = TrafficStats.getUidTxBytes(Process.myUid());
            state = ON;
            getSystemService(NotificationManager.class).notify(1, notification(p.name));
            if (group != null) {
                watcher = Executors.newSingleThreadScheduledExecutor();
                watcher.scheduleWithFixedDelay(() -> {
                    if (!worker.isShutdown()) worker.execute(this::follow);
                }, 5, 5, TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            // Core errors can name the server, so a locked profile shows a general message.
            lastError = p != null && p.locked ? getString(R.string.connect_failed) : String.valueOf(e.getMessage());
            shutdownTunnel();
            stopSelf();
        }
    }

    /** Shows the server that carried most of the traffic since the last look. */
    private void follow() {
        if (core == null || group == null) return;
        long[] bytes = new long[group.size()];
        for (String entry : core.queryAllOutboundTrafficStats().split(";")) {
            String[] part = entry.split(",");        // tag,direction,value
            if (part.length != 3 || !part[0].startsWith("proxy-")) continue;
            bytes[Integer.parseInt(part[0].substring(6))] += Long.parseLong(part[2]);
        }
        int top = 0;
        for (int i = 1; i < bytes.length; i++) if (bytes[i] > bytes[top]) top = i;
        // The minute tests move only a few bytes; ignore them.
        if (bytes[top] < 16 * 1024 || group.get(top).id.equals(activeId)) return;
        Profile p = group.get(top);
        activeId = p.id;
        Store.select(this, p.id);
        getSystemService(NotificationManager.class).notify(1, notification(p.name));
    }

    private void shutdownTunnel() {
        if (watcher != null) watcher.shutdownNow();
        watcher = null;
        try {
            if (core != null) core.stopLoop();
        } catch (Exception ignored) {
        }
        core = null;
        try {
            if (tun != null) tun.close();
        } catch (Exception ignored) {
        }
        tun = null;
        activeId = "";
        state = OFF;
    }

    private Notification notification(String text) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                    new NotificationChannel("vpn", "VPN", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, "vpn");
        } else {
            b = new Notification.Builder(this);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, ZyroVpnService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        return b.setSmallIcon(R.drawable.ic_stat)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.drawable.logo))
                .setContentTitle("ZYRO VPN")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, getString(R.string.disconnect), stop).build())
                .build();
    }

    @Override
    public void onRevoke() {
        worker.execute(() -> {
            shutdownTunnel();
            stopSelf();
        });
    }

    @Override
    public void onDestroy() {
        worker.execute(this::shutdownTunnel);
        worker.shutdown();
        super.onDestroy();
    }

    @Override
    public long startup() {
        return 0;
    }

    @Override
    public long shutdown() {
        return 0;
    }

    @Override
    public long onEmitStatus(long code, String message) {
        return 0;
    }
}
