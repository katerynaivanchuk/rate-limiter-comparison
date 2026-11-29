package com.example.ratelimiter;

import com.example.ratelimiter.algorithm.RateLimiter;
import com.example.ratelimiter.algorithm.SlidingWindowRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@SpringBootTest(properties = {
        "ratelimiter.algorithm=sliding-window",
        "ratelimiter.request-limit=2",
        "ratelimiter.window-millis=300000"})
@AutoConfigureMockMvc
public class SlidingWindowIntegrationTest extends RateLimiterIntegrationTest {
    @Autowired
    private RateLimiter limiter;

    @Test
    void createsExpectedLimiter() {
        assertInstanceOf(SlidingWindowRateLimiter.class, limiter);
    }
}

