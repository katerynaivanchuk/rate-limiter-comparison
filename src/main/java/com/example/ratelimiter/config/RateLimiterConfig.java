package com.example.ratelimiter.config;

import com.example.ratelimiter.algorithm.FixedWindowRateLimiter;
import com.example.ratelimiter.algorithm.RateLimiter;
import com.example.ratelimiter.algorithm.SlidingWindowRateLimiter;
import com.example.ratelimiter.algorithm.TokenBucketRateLimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Objects;

@Configuration
public class RateLimiterConfig {

    @Bean
    public RateLimiter rateLimiter(@Value("${ratelimiter.algorithm}") String limiterType,
                                   @Value("${ratelimiter.request-limit}") int requestLimit,
                                   @Value("${ratelimiter.window-millis}") long windowMillis,
                                   @Value("${ratelimiter.millis-per-token}") long millisPerToken ){
        return switch (limiterType) {
            case "fixed-window" -> new FixedWindowRateLimiter(requestLimit, windowMillis);
            case "sliding-window" -> new SlidingWindowRateLimiter(requestLimit, windowMillis);
            case "token-bucket" -> new TokenBucketRateLimiter(requestLimit, millisPerToken);
            default -> throw new IllegalArgumentException("Unknown limiterType: " + limiterType);
        };

    }
}
