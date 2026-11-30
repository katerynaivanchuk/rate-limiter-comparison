package com.example.ratelimiter;

import com.example.ratelimiter.algorithm.SlidingWindowRateLimiter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SlidingWindowRateLimiterTest {
    SlidingWindowRateLimiter limiter;

    @BeforeEach
    public void setUp() {
        limiter = new SlidingWindowRateLimiter(3, 10000);
    }

    @Test
    public void testSlidingWindowRateLimiter() {
        assertTrue(limiter.allowRequest("client-1", 1000));
        assertTrue(limiter.allowRequest("client-1", 2000));
        assertTrue(limiter.allowRequest("client-1", 3000));

        assertFalse(limiter.allowRequest("client-1", 4000));
        assertFalse(limiter.allowRequest("client-1", 5000));

        assertTrue(limiter.allowRequest("client-1", 12000));
        assertTrue(limiter.allowRequest("client-2", 12000));
    }

    @Test
    public void testSlidingWindowRateLimiterOnEdge() {
        assertTrue(limiter.allowRequest("client-1", 8000));
        assertTrue(limiter.allowRequest("client-1", 9000));
        assertTrue(limiter.allowRequest("client-1", 9500));
        assertFalse(limiter.allowRequest("client-1", 10500));
        assertFalse(limiter.allowRequest("client-1", 11000));
        assertFalse(limiter.allowRequest("client-1", 12000));
    }

    @Test
    public void testSlidingWindowRateLimiterSimple() {
        assertTrue(limiter.allowRequest("client-1", 1000));
        assertTrue(limiter.allowRequest("client-1", 2000));
        assertTrue(limiter.allowRequest("client-1", 3000));
        assertFalse(limiter.allowRequest("client-1", 4000));
        assertFalse(limiter.allowRequest("client-1", 5000));
        assertTrue(limiter.allowRequest("client-1", 12000));
    }

    @Test
    public void testFixedWindowWithRetryAfterMillis() {
        assertTrue(limiter.allowRequest("client-1", 1000));
        assertTrue(limiter.allowRequest("client-1", 2000));
        assertTrue(limiter.allowRequest("client-1", 3000));
        assertFalse(limiter.allowRequest("client-1", 4000));
        assertEquals(7001, limiter.checkRequest("client-1", 4000).retryAfterMillis());
    }
}
