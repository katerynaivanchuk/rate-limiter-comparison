package com.example.ratelimiter.algorithm;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public class SlidingWindowRateLimiter implements RateLimiter{
    private final int requestLimit;
    private final long mlsLimit;
    private final ConcurrentHashMap<String, SlidingWindowCounter> clientWindows = new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(int requestLimit,  long mlsLimit) {
        if (requestLimit <= 0) {
            throw new IllegalArgumentException("Request limit must be greater than 0");
        }
        if(mlsLimit <= 0){
            throw new IllegalArgumentException("Milliseconds limit must be greater than 0");
        }
        this.requestLimit = requestLimit;
        this.mlsLimit = mlsLimit;
    }

    private static class SlidingWindowCounter {
        private final int requestLimit;
        private final long mlsLimit;
        private final List<Long> windows;
        private final ReentrantLock lock = new ReentrantLock();

        SlidingWindowCounter(int requestLimit, long mlsLimit) {
            windows = new ArrayList<>();
            this.requestLimit = requestLimit;
            this.mlsLimit = mlsLimit;
        }

        boolean check(long moment) {
            lock.lock();
            try{
                long edge = moment - mlsLimit;
                windows.removeIf(w -> w < edge);

                if(windows.size() < requestLimit){
                    windows.add(moment);
                    return true;
                } else {
                    return false;
                }
            } finally {
                lock.unlock();
            }

        }
    }

    @Override
    public boolean allowRequest(String clientId, long moment) {

        SlidingWindowCounter counter = clientWindows.computeIfAbsent
                (clientId, key -> new SlidingWindowCounter(requestLimit,mlsLimit));

        return counter.check(moment);
    }
}
