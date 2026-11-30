package com.example.ratelimiter.algorithm;

public record RateLimitDecision(boolean allowed, long retryAfterMillis) {

    static RateLimitDecision reject(long moment) {
        return new RateLimitDecision(false, moment);
    }

    static RateLimitDecision allow() {
        return new RateLimitDecision(true, 0);
    }
}
