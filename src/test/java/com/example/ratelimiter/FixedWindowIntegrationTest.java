package com.example.ratelimiter;

import com.example.ratelimiter.algorithm.FixedWindowRateLimiter;
import com.example.ratelimiter.algorithm.RateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@SpringBootTest(properties = {
        "ratelimiter.algorithm=fixed-window",
        "ratelimiter.request-limit=2",
        "ratelimiter.window-millis=300000"})
@AutoConfigureMockMvc
public class FixedWindowIntegrationTest extends RateLimiterIntegrationTest{

    @Autowired
    private RateLimiter limiter;

    @Test
    void createsExpectedLimiter() {
        assertInstanceOf(FixedWindowRateLimiter.class, limiter);
    }
}
