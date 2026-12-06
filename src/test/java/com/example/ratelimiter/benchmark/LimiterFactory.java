package com.example.ratelimiter.benchmark;

import com.example.ratelimiter.algorithm.FixedWindowRateLimiter;
import com.example.ratelimiter.algorithm.RateLimiter;
import com.example.ratelimiter.algorithm.SlidingWindowRateLimiter;
import com.example.ratelimiter.algorithm.TokenBucketRateLimiter;

public class LimiterFactory {
    static RateLimiter createRateLimiter(String algorithm, String version) {
        RateLimiter rateLimiter = null;

        if(!version.equals("plain")
                && !version.equals("per-client-lock")
                && !version.equals("global-lock") ) {
            throw new IllegalArgumentException("Unsupported version: " + version);
        }

        if(version.equals("per-client-lock")) {
            rateLimiter = switch (algorithm) {
                case "fixed-window" -> new FixedWindowRateLimiter(100, 60000);
                case "sliding-window" -> new SlidingWindowRateLimiter(100, 60000);
                case "token-bucket" -> new TokenBucketRateLimiter(100, 600);
                default -> throw new IllegalArgumentException("Unknown algorithm: " + algorithm);
            };
        } else {
            rateLimiter = switch (algorithm) {
                case "fixed-window" -> new NoLockFixedWindowRateLimiter(100, 60000);
                case "sliding-window" -> new NoLockSlidingWindowRateLimiter(100, 60000);
                case "token-bucket" -> new NoLockTokenBucketRateLimiter(100, 600);
                default -> throw new IllegalArgumentException("Unknown algorithm: " + algorithm);
            };

            if(version.equals("global-lock")) {
                rateLimiter = new GlobalLockRateLimiter(rateLimiter);
            }
        }

        return rateLimiter;
    }

}
