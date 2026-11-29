package com.example.ratelimiter.config;

import com.example.ratelimiter.algorithm.FixedWindowRateLimiter;
import com.example.ratelimiter.algorithm.RateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class DefaultConfigTest {
    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private Environment environment;

    @Test
    public void defaultRateLimiter() {
        assertInstanceOf(FixedWindowRateLimiter.class, rateLimiter);
    }

    @Test
    public void defaultParameters() {
        assertEquals(3, environment.getProperty("ratelimiter.request-limit", Integer.class));
        assertEquals(10000L, environment.getProperty("ratelimiter.window-millis", Long.class));
        assertEquals(3000L, environment.getProperty("ratelimiter.millis-per-token", Long.class));
    }
}
