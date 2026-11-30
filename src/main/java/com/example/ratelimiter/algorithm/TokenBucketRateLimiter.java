package com.example.ratelimiter.algorithm;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public class TokenBucketRateLimiter implements RateLimiter {
    private final int requestLimit;
    private final long millisPerToken;
    private final ConcurrentHashMap<String, BucketState> clientBuckets = new ConcurrentHashMap<>();

    public TokenBucketRateLimiter(int requestLimit,  long millisPerToken) {
        if(requestLimit <= 0) throw new IllegalArgumentException("Request limit must be > 0");
        if(millisPerToken <= 0) throw new IllegalArgumentException("Milliseconds per token must be > 0");
        this.requestLimit = requestLimit;
        this.millisPerToken = millisPerToken;
    }

    private static class BucketState{
        private int tokenAmount;
        private long lastMoment;
        private final int requestLimit;
        private final long millisPerToken;
        private final ReentrantLock lock = new ReentrantLock();

        public BucketState(long lastMoment,  int requestLimit, long millisPerToken) {
            this.lastMoment = lastMoment;
            this.requestLimit = requestLimit;
            this.millisPerToken = millisPerToken;
            this.tokenAmount = requestLimit;
        }

        RateLimitDecision check(long moment) {
            lock.lock();
            try{
                long refilled = Math.max((moment - lastMoment) / millisPerToken, 0L);
                int newTokens = (int) Math.min(refilled, requestLimit);
                tokenAmount = Math.min(tokenAmount + newTokens, requestLimit);
                if(tokenAmount >= requestLimit) {
                    lastMoment = Math.max(lastMoment, moment);
                } else {
                    lastMoment = lastMoment + newTokens * millisPerToken;
                }

                if(tokenAmount > 0)
                {
                    tokenAmount -= 1;
                    return RateLimitDecision.allow();
                } else {
                    return RateLimitDecision.reject((lastMoment + millisPerToken) - moment);
                }
            } finally {
                lock.unlock();
            }

        }
    }

    @Override
    public RateLimitDecision checkRequest(String clientId, long moment) {

        BucketState state = clientBuckets.computeIfAbsent
                (clientId, key -> new BucketState(moment, requestLimit, millisPerToken));

        return state.check(moment);
    }
}
