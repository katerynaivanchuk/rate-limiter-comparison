package com.example.ratelimiter.algorithm;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

public class SlidingWindowRateLimiter implements RateLimiter {
    private final int requestLimit;
    private final long mlsLimit;
    private final ConcurrentHashMap<String, SlidingWindowCounter> clientWindows = new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(int requestLimit,  long mlsLimit) {
        this.requestLimit = requestLimit;
        this.mlsLimit = mlsLimit;
    }

    private class SlidingWindowCounter {
        private final List<Long> windows = new ArrayList<>();
        private final ReentrantLock lock = new ReentrantLock();

        SlidingWindowCounter(long moment) {
            windows.add(moment);
        }

        boolean check(long moment) {
            lock.lock();
            try{
                if (moment - mlsLimit > 0) {
                    long edge = moment - mlsLimit;
                    windows.removeIf(w -> w < edge);
                }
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

        AtomicBoolean result = new AtomicBoolean(false);

        SlidingWindowCounter counter = clientWindows.computeIfAbsent(clientId, key -> {
            result.set(true);
            return new SlidingWindowCounter(moment);
        });

        if(result.get()) {
            return true;
        }

        return counter.check(moment);
    }
}
