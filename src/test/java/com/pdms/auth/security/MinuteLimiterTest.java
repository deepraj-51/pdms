package com.pdms.auth.security;

import org.junit.jupiter.api.Test;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;

class MinuteLimiterTest {
    @Test
    void concurrentAttemptsShareOneQuotaAndRecoverAfterExpiry() {
        var clock = new AtomicLong();
        var limiter = new MinuteLimiter(2,clock::get);
        long admitted = IntStream.range(0,100).parallel().filter(i -> limiter.retryAfter("a",10)==0).count();
        assertEquals(10,admitted);
        assertEquals(60,limiter.retryAfter("a",10));
        assertEquals(0,limiter.retryAfter("b",10));
        assertEquals(60,limiter.retryAfter("c",10));
        clock.set(Duration.ofSeconds(59).toNanos());
        assertEquals(1,limiter.retryAfter("a",10));
        clock.set(Duration.ofMinutes(1).toNanos());
        assertEquals(0,limiter.retryAfter("c",10));
        assertEquals(0,limiter.retryAfter("a",10));
    }
}
