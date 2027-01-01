package com.zyro.vpn;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.TrafficStats;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.SystemClock;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
            if (smart) {
                p = SmartConnect.best(this, Store.profiles(this));
                if (p == null) throw new IllegalStateException(getString(R.string.no_response));
                Store.select(this, p.id);
            }
            String config = XrayConfig.forVpn(p);

            Builder builder = new Builder()
                    .setSession("ZYRO VPN")
                    .setMtu(XrayConfig.MTU)
                    .addAddress("10.10.14.1", 30)
                    .addRoute("0.0.0.0", 0)
                    .addAddress("fd00:10:14::1", 126)
                    .addRoute("::", 0)
                    .addDnsServer("1.1.1.1")
                    .addDnsServer("8.8.8.8");
            // Xray runs in this app, so keeping the app outside the VPN prevents a routing loop.
            builder.addDisallowedApplication(getPackageName());
            tun = builder.establish();
            if (tun == null) throw new IllegalStateException("VPN permission missing");

            core = Libv2ray.newCoreController(this);
            core.startLoop(config, tun.getFd());
            if (!core.getIsRunning()) throw new IllegalStateException("Xray did not start");

            activeId = p.id;
            startTime = SystemClock.elapsedRealtime();
            startRx = TrafficStats.getUidRxBytes(Process.myUid());
            startTx = TrafficStats.getUidTxBytes(Process.myUid());
            state = ON;
            getSystemService(NotificationManager.class).notify(1, notification(p.name));
        } catch (Exception e) {
            // Core errors can name the server, so a locked profile shows a general message.
            lastError = p != null && p.locked ? getString(R.string.connect_failed) : String.valueOf(e.getMessage());
            shutdownTunnel();
            stopSelf();
        }
    }

    private void shutdownTunnel() {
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
        return b.setSmallIcon(R.drawable.ic_power)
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
