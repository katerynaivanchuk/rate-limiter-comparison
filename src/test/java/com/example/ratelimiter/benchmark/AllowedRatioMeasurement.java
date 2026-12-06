package com.example.ratelimiter.benchmark;

import com.example.ratelimiter.algorithm.RateLimitDecision;
import com.example.ratelimiter.algorithm.RateLimiter;

public class AllowedRatioMeasurement {

    private static final String[] ALGORITHMS = {"fixed-window", "sliding-window", "token-bucket"};
    private static final int[] CLIENT_COUNTS = {1, 1000};
    private static final long CALLS = 1000000L;


    public static void main(String[] args) {
        System.out.println("Allowed ratio measurement");

        for (String algorithm : ALGORITHMS) {
            for (int clientCount : CLIENT_COUNTS) {
                RateLimiter limiter = LimiterFactory.createRateLimiter(algorithm, "plain");

                String[] names = new String[clientCount];
                for(int i = 0; i < clientCount; i++) {
                    names[i] = "client-" + i;
                }

                long allowed = 0;
                long step = 0;

                for(int i = 0; i < CALLS; i++) {
                    RateLimitDecision decision = limiter.checkRequest(names[(int) (step++ % clientCount)], step);
                    if(decision.allowed()) {
                        allowed++;
                    }

                }

                System.out.println("Algorithm: " + algorithm + "\n"
                        + "Version: plain" + "\n"
                        + "Clients: " + clientCount + "\n"
                        + "Allowed ratio: " + String.format("%.2f%%", ((double) allowed / CALLS) * 100));
            }
            }
        }

}

