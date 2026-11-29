package com.example.ratelimiter.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class RateLimiterConfigTest {

    @Test
    void invalidLimiterType() {
        RateLimiterConfig config = new RateLimiterConfig();
        Exception e = assertThrows(IllegalArgumentException.class,
                () -> config.rateLimiter("limiter", 3, 10000, 3000));
        assertTrue(e.getMessage().contains("Unknown limiterType: limiter"));
    }

    @Test
    void invalidRequestLimit() {
        RateLimiterConfig config = new RateLimiterConfig();
        Exception e = assertThrows(IllegalArgumentException.class,
                () -> config.rateLimiter("fixed-window", -6, 10000, 3000));
        assertTrue(e.getMessage().contains("Request limit must be > 0"));
    }

    @Test
    void invalidWindowMillis() {
        RateLimiterConfig config = new RateLimiterConfig();
        Exception e = assertThrows(IllegalArgumentException.class,
                () -> config.rateLimiter("fixed-window", 3, -1000, 3000));
        assertTrue(e.getMessage().contains("Milliseconds limit must be > 0"));
    }

    @Test
    void invalidMillisPerToken() {
        RateLimiterConfig config = new RateLimiterConfig();
        Exception e = assertThrows(IllegalArgumentException.class,
                () -> config.rateLimiter("token-bucket", 3, 10000, 0L));
        assertTrue(e.getMessage().contains("Milliseconds per token must be > 0"));
    }
}
