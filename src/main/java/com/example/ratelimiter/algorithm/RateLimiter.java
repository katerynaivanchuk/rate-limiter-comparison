package com.example.ratelimiter.algorithm;

public interface RateLimiter {
    // moment in millis
    RateLimitDecision checkRequest(String clientId, long moment);

    // moment in millis
    default boolean allowRequest(String clientId, long moment) {
        return checkRequest(clientId, moment).allowed();
    }
}
