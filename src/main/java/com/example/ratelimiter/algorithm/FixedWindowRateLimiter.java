package com.example.ratelimiter.algorithm;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public class FixedWindowRateLimiter implements RateLimiter {

    private final int requestLimit;
    private final long mlsLimit;
    private final ConcurrentHashMap<String, WindowCounter> clientWindows = new ConcurrentHashMap<>();

    public FixedWindowRateLimiter(int requestLimit, long mlsLimit) {
        if(requestLimit <= 0) throw new IllegalArgumentException("Request limit must be > 0");
        if(mlsLimit <= 0) throw new IllegalArgumentException("Milliseconds limit must be > 0");
        this.requestLimit = requestLimit;
        this.mlsLimit = mlsLimit;
    }

    private static class WindowCounter {
        private long windowNumber;
        private int requestCounter = 0;
        private final int requestLimit;
        private final long mlsLimit;
        private final ReentrantLock lock = new ReentrantLock();

        public WindowCounter(long requestWindow, int requestLimit, long mlsLimit) {
            this.windowNumber = requestWindow / mlsLimit;
            this.requestLimit = requestLimit;
            this.mlsLimit = mlsLimit;
        }

        RateLimitDecision check(long moment) {
            lock.lock();
            try {
                if(windowNumber == (moment / mlsLimit)) {
                    if(requestCounter < requestLimit) {
                        requestCounter++;
                        return RateLimitDecision.allow();
                    }
                    else {
                        return RateLimitDecision.reject(mlsLimit - (moment % mlsLimit));
                    }
                }
                else {
                    windowNumber = moment / mlsLimit;
                    requestCounter = 1;
                    return RateLimitDecision.allow();
                }
            } finally {
                lock.unlock();
            }
        }
    }

    @Override
    public RateLimitDecision checkRequest(String clientId, long moment) {

        WindowCounter counter = clientWindows.computeIfAbsent
                (clientId, key -> new WindowCounter(moment,  requestLimit, mlsLimit));

        return counter.check(moment);
    }
}
