package com.example.ratelimiter.benchmark;

import com.example.ratelimiter.algorithm.RateLimitDecision;
import com.example.ratelimiter.algorithm.RateLimiter;

import java.util.concurrent.locks.ReentrantLock;

public class GlobalLockRateLimiter implements RateLimiter {

    private final RateLimiter rateLimiter;
    private final ReentrantLock lock = new ReentrantLock();

    public GlobalLockRateLimiter(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    public RateLimitDecision checkRequest(String clientId, long moment) {
        lock.lock();
        try {
            return rateLimiter.checkRequest(clientId, moment);
        } finally {
            lock.unlock();
        }
    }
}
