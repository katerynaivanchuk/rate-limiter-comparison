package com.example.ratelimiter;

import com.example.ratelimiter.algorithm.RateLimiter;
import com.example.ratelimiter.algorithm.TokenBucketRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@SpringBootTest(properties = {
        "ratelimiter.algorithm=token-bucket",
        "ratelimiter.request-limit=2",
        "ratelimiter.millis-per-token=300000"})
@AutoConfigureMockMvc
public class TokenBucketIntegrationTest extends RateLimiterIntegrationTest {

    @Autowired
    private RateLimiter limiter;

    @Test
    void createsExpectedLimiter() {
        assertInstanceOf(TokenBucketRateLimiter.class, limiter);
    }
}


