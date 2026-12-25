package com.pdms.auth.security;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.function.LongSupplier;

// Fixed windows start on the first attempt. Insertion order is also expiry order.
final class MinuteLimiter {
    private static final long WINDOW = Duration.ofMinutes(1).toNanos();
    private final LinkedHashMap<String,Window> windows = new LinkedHashMap<>();
    private final int capacity;
    private final LongSupplier clock;

    private record Window(long start,int count) {}

    MinuteLimiter(int capacity, LongSupplier clock) {
        this.capacity = capacity;
        this.clock = clock;
    }

    synchronized long retryAfter(String key, int limit) {
        long now = clock.getAsLong();
        while (!windows.isEmpty() && now-windows.firstEntry().getValue().start()>=WINDOW)
            windows.pollFirstEntry();
        var current = windows.get(key);
        if (current==null && windows.size()>=capacity) return 60;
        if (current==null) current = new Window(now,0);
        if (current.count()>=limit) return Math.ceilDiv(WINDOW-(now-current.start()),1_000_000_000L);
        windows.put(key,new Window(current.start(),current.count()+1));
        return 0;
    }
}
