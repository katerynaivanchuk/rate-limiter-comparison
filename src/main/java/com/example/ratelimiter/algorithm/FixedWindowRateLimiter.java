package com.example.ratelimiter.algorithm;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;

public class FixedWindowRateLimiter implements RateLimiter {

    private final int requestLimit;
    private final long mlsLimit;
    private final ConcurrentHashMap<String, WindowCounter> clientWindows = new ConcurrentHashMap<>();


    private  class WindowCounter {
        private long startWindow;
        private int requestCounter;
        private final ReentrantLock lock = new ReentrantLock();

        public WindowCounter(long startWindow) {
            this.startWindow = startWindow;
            this.requestCounter = 1;
        }

        boolean check(long moment) {
            lock.lock();
            try {
                if((startWindow / mlsLimit) == (moment / mlsLimit)) {
                    if(requestCounter < requestLimit) {
                        requestCounter++;
                        return true;
                    }
                    else {
                        return false;
                    }
                }
                else {
                    startWindow = moment;
                    requestCounter = 1;
                    return true;
                }
            } finally {
                lock.unlock();
            }
        }
    }

    public FixedWindowRateLimiter(int requestLimit, long mlsLimit) {
        this.requestLimit = requestLimit;
        this.mlsLimit = mlsLimit;
    }

    @Override
    public boolean allowRequest(String clientId, long moment) {

        AtomicBoolean result = new AtomicBoolean(false);

        WindowCounter counter = clientWindows.computeIfAbsent(clientId, key -> {
            result.set(true);
            return new WindowCounter(moment);
        });

        if(result.get()) {
            return true;
        }

        return counter.check(moment);
    }

}
