package com.zyro.vpn;

import android.content.Context;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Tests every server and orders them by delay. */
final class SmartConnect {
    private SmartConnect() {}

    static final int GROUP_LIMIT = 30;

    /** All servers, the fastest first and the silent ones last. Call off the main thread. */
    static List<Profile> rank(Context c, List<Profile> profiles) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(6);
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
            long stopAt = Long.MAX_VALUE;
            while (System.currentTimeMillis() < stopAt) {
                boolean done = true, answered = false;
                for (Future<Long> result : results) {
                    if (!result.isDone()) done = false;
                    else if (result.get() >= 0) answered = true;
                }
                if (done) break;
                if (answered && stopAt == Long.MAX_VALUE) stopAt = System.currentTimeMillis() + 800;
                Thread.sleep(50);
            }
            // Late answers keep arriving, so sort a fixed copy.
            java.util.Map<String, Long> seen = new java.util.HashMap<>(Core.delays);
            List<Profile> ranked = new ArrayList<>(profiles);
            ranked.sort(Comparator.comparingLong(p -> {
                long delay = seen.get(p.id);
                return delay >= 0 ? delay : Long.MAX_VALUE;
            }));
            return ranked;
        } finally {
            pool.shutdown();   // queued tests still finish
        }
    }

    /** Servers that can run side by side: full custom configs and rejected ones are left out. */
    static List<Profile> group(List<Profile> ranked) {
        List<Profile> group = new ArrayList<>();
        for (Profile p : ranked) {
            Long delay = Core.delays.get(p.id);
            if (!"custom".equals(p.protocol) && delay != null && delay != -3 && group.size() < GROUP_LIMIT) {
                group.add(p);
            }
        }
        return group;
    }
}
