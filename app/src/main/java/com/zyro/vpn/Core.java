package com.zyro.vpn;

import android.content.Context;
import android.util.Base64;

import java.security.SecureRandom;

import go.Seq;
import libv2ray.Libv2ray;

/** Entry points of the Xray library. */
public final class Core {
    private Core() {}

    /** Delay per profile id: -2 = testing, -1 = failed. */
    static final java.util.Map<String, Long> delays = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean ready;
    private static final String TEST_URL = "https://www.gstatic.com/generate_204";

    static synchronized void init(Context c) {
        if (ready) return;
        Seq.setContext(c.getApplicationContext());
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        Libv2ray.initCoreEnv(c.getFilesDir().getAbsolutePath(),
                Base64.encodeToString(key, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP));
        ready = true;
    }

    /** Real delay through the server in ms, or -1 on failure. Call off the main thread. */
    static long ping(Context c, Profile p) {
        return ping(c, p, 10);
    }

    static long ping(Context c, Profile p, int timeoutSeconds) {
        try {
            init(c);
            return Libv2ray.measureOutboundDelay(XrayConfig.forPing(p), TEST_URL, timeoutSeconds);
        } catch (Exception e) {
            // -3: Xray rejects this config, so it must stay out of the Smart Connect group.
            return String.valueOf(e.getMessage()).contains("config load error") ? -3 : -1;
        }
    }

    static String version(Context c) {
        try {
            init(c);
            return Libv2ray.checkVersionX();
        } catch (Exception e) {
            return "?";
        }
    }
}
