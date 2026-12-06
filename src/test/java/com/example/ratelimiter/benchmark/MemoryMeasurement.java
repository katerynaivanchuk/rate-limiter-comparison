package com.example.ratelimiter.benchmark;

import com.example.ratelimiter.algorithm.RateLimiter;
import org.openjdk.jol.info.GraphLayout;

public class MemoryMeasurement {

    private static final String[] ALGORITHMS = {"fixed-window", "sliding-window", "token-bucket"};
    private static final String[] VERSIONS = {"plain", "per-client-lock", "global-lock"};
    private static final int[] CLIENT_COUNTS = {1, 1000, 10000};
    private static final long BASE = 1000000000L;

    public static void main(String[] args) {
        System.out.println("Memory measurement");

        for (String algorithm : ALGORITHMS) {
            for (String version : VERSIONS) {
                for (int clientCount : CLIENT_COUNTS) {
                    RateLimiter limiter = LimiterFactory.createRateLimiter(algorithm, version);
                    fill(limiter, clientCount);

                    long bytes = GraphLayout.parseInstance(limiter).totalSize();
                    System.out.println("Algorithm: " + algorithm + "\n"
                            + "Version: " + version + "\n"
                            + "Clients: " + clientCount + "\n"
                            + "Bytes: " + bytes + "\n"
                            + "Bytes per client: " + bytes / clientCount + "\n");
                }
            }
        }

    }

    private static void fill(RateLimiter limiter, int clients) {
        for(int i = 0; i < clients; i++) {
            for(int j = 0; j < 100; j++) {
                limiter.checkRequest("client-" + i, BASE + j);
            }
        }
    }
}
