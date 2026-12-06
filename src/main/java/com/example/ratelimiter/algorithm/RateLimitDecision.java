package com.example.ratelimiter.algorithm;

public record RateLimitDecision(boolean allowed, long retryAfterMillis) {

    public static RateLimitDecision reject(long moment) {
        return new RateLimitDecision(false, moment);
    }

    public static RateLimitDecision allow() {
        return new RateLimitDecision(true, 0);
    }
}
