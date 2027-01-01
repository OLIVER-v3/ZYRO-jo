package com.zyro.vpn;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Tests every server and returns the one with the lowest delay. */
final class SmartConnect {
    private SmartConnect() {}

    /** Returns null when no server answers. Call off the main thread. */
    static Profile best(Context c, List<Profile> profiles) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<Long>> results = new ArrayList<>();
            for (Profile p : profiles) {
                Core.delays.put(p.id, -2L);
                results.add(pool.submit(() -> {
                    long delay = Core.ping(c, p, 6);
                    Core.delays.put(p.id, delay);
                    return delay;
                }));
            }
            Profile best = null;
            long lowest = Long.MAX_VALUE;
            for (int i = 0; i < profiles.size(); i++) {
                long delay = results.get(i).get();
                if (delay >= 0 && delay < lowest) {
                    lowest = delay;
                    best = profiles.get(i);
                }
            }
            return best;
        } finally {
            pool.shutdownNow();
        }
    }
}
