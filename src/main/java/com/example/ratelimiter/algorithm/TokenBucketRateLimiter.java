package com.example.ratelimiter.algorithm;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

public class TokenBucketRateLimiter implements RateLimiter {
    private final int requestLimit;
    private final long mlsLimit;
    private final ConcurrentHashMap<String, BucketState> clientWindows = new ConcurrentHashMap<>();

    private class BucketState{
        private int tokenAmount;
        private long lastMoment;
        private final ReentrantLock lock = new ReentrantLock();

        public BucketState(long lastMoment) {
            this.lastMoment = lastMoment;
            this.tokenAmount = 2;
        }

        boolean check(long moment) {
            lock.lock();
            try{
                int newTokens = (int) ((moment -lastMoment) / mlsLimit);
                tokenAmount += Math.min(newTokens, 3);
                if(tokenAmount > requestLimit) {
                    tokenAmount = requestLimit;
                    lastMoment = moment;
                } else {
                    lastMoment = lastMoment + newTokens * mlsLimit;
                }

                if(tokenAmount > 0)
                {
                    tokenAmount -= 1;
                    return true;
                } else {
                    return false;
                }
            } finally {
                lock.unlock();
            }

        }
    }

    public TokenBucketRateLimiter(int requestLimit,  long mlsLimit) {
        this.requestLimit = requestLimit;
        this.mlsLimit = mlsLimit;
    }

    @Override
    public boolean allowRequest(String clientId, long moment) {
        AtomicBoolean result = new AtomicBoolean(false);

        BucketState state = clientWindows.computeIfAbsent(clientId, key -> {
            result.set(true);
            return new BucketState(moment);
        });

        if(result.get()) {
            return true;
        }

        return state.check(moment);

    }


}
